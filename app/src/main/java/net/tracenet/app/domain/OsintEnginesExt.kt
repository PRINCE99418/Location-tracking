package net.tracenet.app.domain

import android.content.Context
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

// ─── IMAGE EXIF & METADATA INSPECTOR (OFFLINE, ZERO-PERMISSION PHOTO PICKER) ────

data class ExifMetadataResult(
    val displayName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val md5: String,
    val sha256: String,
    val width: Int = 0,
    val height: Int = 0,
    val make: String = "",
    val model: String = "",
    val software: String = "",
    val dateTimeOriginal: String = "",
    val orientation: String = "",
    val exposureTime: String = "",
    val fNumber: String = "",
    val iso: String = "",
    val focalLength: String = "",
    val gpsLatitude: Double? = null,
    val gpsLongitude: Double? = null,
    val privacyVerdict: String = "CLEAN_STRIPPED", // GPS_EXPOSED | DEVICE_FINGERPRINT | CLEAN_STRIPPED
    val error: String? = null
) {
    val hasGps: Boolean get() = gpsLatitude != null && gpsLongitude != null

    val virusTotalUrl: String
        get() = "https://www.virustotal.com/gui/file/$sha256"

    fun formatReport(): String = buildString {
        appendLine("TRACENET EXIF & METADATA REPORT")
        appendLine("===============================")
        appendLine("FILE      : $displayName ($mimeType, $fileSizeBytes bytes)")
        appendLine("DIM       : ${if (width > 0 && height > 0) "${width}x$height" else "UNKNOWN"}")
        appendLine("VERDICT   : $privacyVerdict")
        appendLine("MD5       : $md5")
        appendLine("SHA-256   : $sha256")
        if (make.isNotBlank() || model.isNotBlank()) appendLine("DEVICE    : $make $model".trim())
        if (software.isNotBlank()) appendLine("SOFTWARE  : $software")
        if (dateTimeOriginal.isNotBlank()) appendLine("CAPTURED  : $dateTimeOriginal")
        if (exposureTime.isNotBlank() || fNumber.isNotBlank() || iso.isNotBlank() || focalLength.isNotBlank()) {
            appendLine("OPTICS    : ${listOf(exposureTime, fNumber, iso, focalLength).filter { it.isNotBlank() }.joinToString(" | ")}")
        }
        if (orientation.isNotBlank()) appendLine("ORIENT    : $orientation")
        if (hasGps) {
            appendLine(
                String.format(
                    Locale.US,
                    "GPS       : %.6f, %.6f",
                    gpsLatitude,
                    gpsLongitude
                )
            )
        } else {
            appendLine("GPS       : NOT PRESENT")
        }
    }.trim()
}

object ExifMetadataInspector {
    private const val MAX_BYTES = 25 * 1024 * 1024 // 25 MB safety cap

    suspend fun inspect(context: Context, uri: Uri): ExifMetadataResult = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri).orEmpty().ifBlank { "image/unknown" }
            var displayName = "selected_image"
            var reportedSize = -1L

            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) cursor.getString(nameIdx)?.let { displayName = it }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
                    }
                }

            val bytes = resolver.openInputStream(uri)?.use { stream ->
                readCapped(stream, MAX_BYTES)
            } ?: return@withContext errorResult(displayName, mimeType, "> ERR: UNABLE TO OPEN IMAGE STREAM")

            if (bytes.isEmpty()) {
                return@withContext errorResult(displayName, mimeType, "> ERR: EMPTY IMAGE PAYLOAD")
            }

            val actualSize = if (reportedSize > 0L) reportedSize else bytes.size.toLong()
            val md5 = digestHex(bytes, "MD5")
            val sha256 = digestHex(bytes, "SHA-256")

            val exif = runCatching { ExifInterface(ByteArrayInputStream(bytes)) }.getOrNull()
            if (exif == null) {
                return@withContext ExifMetadataResult(
                    displayName = displayName,
                    mimeType = mimeType,
                    fileSizeBytes = actualSize,
                    md5 = md5,
                    sha256 = sha256,
                    privacyVerdict = "CLEAN_STRIPPED"
                )
            }

            val make = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty().trim()
            val model = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty().trim()
            val software = exif.getAttribute(ExifInterface.TAG_SOFTWARE).orEmpty().trim()
            val dateTime = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME).orEmpty()
            val width = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
            val height = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
            val exposure = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME).orEmpty().trim().let {
                if (it.isNotBlank()) "${it}s" else ""
            }
            val fNum = exif.getAttribute(ExifInterface.TAG_F_NUMBER).orEmpty().trim().let {
                if (it.isNotBlank()) "f/$it" else ""
            }
            val isoRaw = exif.getAttribute("PhotographicSensitivity")
                ?: exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS).orEmpty()
            val iso = if (isoRaw.isNotBlank()) "ISO $isoRaw" else ""
            val focal = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH).orEmpty().trim().let {
                if (it.isNotBlank()) "${it}mm" else ""
            }
            val orientCode = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
            val orientation = when (orientCode) {
                ExifInterface.ORIENTATION_NORMAL -> "NORMAL (0°)"
                ExifInterface.ORIENTATION_ROTATE_90 -> "ROTATE 90°"
                ExifInterface.ORIENTATION_ROTATE_180 -> "ROTATE 180°"
                ExifInterface.ORIENTATION_ROTATE_270 -> "ROTATE 270°"
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> "FLIP HORIZ"
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> "FLIP VERT"
                else -> ""
            }

            val latLong = FloatArray(2)
            val hasGps = runCatching { exif.getLatLong(latLong) }.getOrDefault(false)
            val lat = if (hasGps) latLong[0].toDouble() else null
            val lon = if (hasGps) latLong[1].toDouble() else null

            val verdict = when {
                hasGps -> "GPS_EXPOSED"
                make.isNotBlank() || model.isNotBlank() || software.isNotBlank() || dateTime.isNotBlank() ->
                    "DEVICE_FINGERPRINT"
                else -> "CLEAN_STRIPPED"
            }

            ExifMetadataResult(
                displayName = displayName,
                mimeType = mimeType,
                fileSizeBytes = actualSize,
                md5 = md5,
                sha256 = sha256,
                width = width,
                height = height,
                make = make,
                model = model,
                software = software,
                dateTimeOriginal = dateTime.trim(),
                orientation = orientation,
                exposureTime = exposure,
                fNumber = fNum,
                iso = iso,
                focalLength = focal,
                gpsLatitude = lat,
                gpsLongitude = lon,
                privacyVerdict = verdict
            )
        }.getOrElse { err ->
            errorResult("selected_image", "unknown", "> ERR: ${err.message ?: "EXIF PARSE FAILED"}")
        }
    }

    private fun readCapped(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun digestHex(bytes: ByteArray, algorithm: String): String {
        val md = MessageDigest.getInstance(algorithm)
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun errorResult(name: String, mime: String, msg: String) = ExifMetadataResult(
        displayName = name,
        mimeType = mime,
        fileSizeBytes = 0L,
        md5 = "",
        sha256 = "",
        error = msg
    )
}

// ─── DOMAIN TYPOSQUAT / LOOKALIKE GENERATOR + PASSIVE DNS CHECK ────────────────

data class LookalikeVariant(
    val domain: String,
    val technique: String, // OMISSION | SWAP | HOMOGLYPH | HYPHEN | TLD_SWAP
    val dnsStatus: String = "PENDING", // PENDING | LIVE | UNRESOLVED
    val resolvedIp: String = ""
)

@Singleton
class LookalikeDomainEngine @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val hostRegex = Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)+$")
    private val tldSwaps = listOf("net", "org", "co", "xyz", "io", "info")

    fun generateVariants(rawDomain: String, limit: Int = 16): List<LookalikeVariant> {
        val clean = normalizeDomain(rawDomain)
        if (clean.isBlank() || !hostRegex.matches(clean)) return emptyList()

        val lastDot = clean.lastIndexOf('.')
        if (lastDot <= 0 || lastDot >= clean.length - 1) return emptyList()

        val label = clean.substring(0, lastDot)
        val tld = clean.substring(lastDot + 1)
        val primaryLabel = label.substringAfterLast('.')
        val prefix = if (label.contains('.')) "${label.substringBeforeLast('.')}." else ""

        val results = linkedMapOf<String, LookalikeVariant>()

        fun addCandidate(newLabel: String, newTld: String, technique: String) {
            if (newLabel.isBlank() || newLabel.startsWith('-') || newLabel.endsWith('-')) return
            val candidate = "$prefix$newLabel.$newTld"
            if (candidate != clean && hostRegex.matches(candidate) && candidate !in results) {
                results[candidate] = LookalikeVariant(candidate, technique)
            }
        }

        // 1. Homoglyphs (o->0, l->1, i->1, m->rn, 0->o, 1->l)
        if (primaryLabel.contains('o')) addCandidate(primaryLabel.replaceFirst('o', '0'), tld, "HOMOGLYPH")
        if (primaryLabel.contains('0')) addCandidate(primaryLabel.replaceFirst('0', 'o'), tld, "HOMOGLYPH")
        if (primaryLabel.contains('l')) addCandidate(primaryLabel.replaceFirst('l', '1'), tld, "HOMOGLYPH")
        if (primaryLabel.contains('i')) addCandidate(primaryLabel.replaceFirst('i', '1'), tld, "HOMOGLYPH")
        if (primaryLabel.contains('1')) addCandidate(primaryLabel.replaceFirst('1', 'l'), tld, "HOMOGLYPH")
        if (primaryLabel.contains('m')) addCandidate(primaryLabel.replaceFirst("m", "rn"), tld, "HOMOGLYPH")
        if (primaryLabel.contains("rn")) addCandidate(primaryLabel.replaceFirst("rn", "m"), tld, "HOMOGLYPH")

        // 2. Character omission
        if (primaryLabel.length >= 4) {
            val midIdx = primaryLabel.length / 2
            addCandidate(primaryLabel.removeRange(midIdx, midIdx + 1), tld, "OMISSION")
            addCandidate(primaryLabel.removeRange(1, 2), tld, "OMISSION")
        }

        // 3. Adjacent transposition (swap)
        for (i in 0 until primaryLabel.length - 1) {
            if (primaryLabel[i] != primaryLabel[i + 1]) {
                val chars = primaryLabel.toCharArray()
                val tmp = chars[i]
                chars[i] = chars[i + 1]
                chars[i + 1] = tmp
                addCandidate(String(chars), tld, "SWAP")
                if (results.size >= limit) break
            }
        }

        // 4. Hyphenation
        if (primaryLabel.length >= 4 && !primaryLabel.contains('-')) {
            val splitAt = primaryLabel.length / 2
            addCandidate("${primaryLabel.substring(0, splitAt)}-${primaryLabel.substring(splitAt)}", tld, "HYPHEN")
        }

        // 5. Common TLD swaps
        tldSwaps.filter { it != tld }.forEach { altTld ->
            addCandidate(primaryLabel, altTld, "TLD_SWAP")
        }

        return results.values.take(limit)
    }

    suspend fun checkLiveDns(variants: List<LookalikeVariant>, maxProbes: Int = 12): List<LookalikeVariant> =
        withContext(Dispatchers.IO) {
            val semaphore = Semaphore(4)
            val targets = variants.take(maxProbes)
            val remaining = variants.drop(maxProbes)

            val checked = coroutineScope {
                targets.map { variant ->
                    async {
                        semaphore.withPermit {
                            val ip = resolveARecord(variant.domain)
                            if (ip != null) {
                                variant.copy(dnsStatus = "LIVE", resolvedIp = ip)
                            } else {
                                variant.copy(dnsStatus = "UNRESOLVED", resolvedIp = "")
                            }
                        }
                    }
                }.awaitAll()
            }
            checked + remaining
        }

    fun normalizeDomain(raw: String): String {
        return raw.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore(":")
            .removePrefix("www.")
            .lowercase(Locale.US)
    }

    private fun resolveARecord(domain: String): String? {
        return runCatching {
            val enc = URLEncoder.encode(domain, "UTF-8")
            val req = Request.Builder()
                .url("https://dns.google/resolve?name=$enc&type=A")
                .header("Accept", "application/dns-json")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                val status = json.optInt("Status", -1)
                if (status != 0) return@use null
                val answers = json.optJSONArray("Answer") ?: return@use null
                for (i in 0 until answers.length()) {
                    val obj = answers.optJSONObject(i) ?: continue
                    if (obj.optInt("type", 0) == 1) {
                        val ip = obj.optString("data", "").trim()
                        if (ip.isNotBlank()) return@use ip
                    }
                }
                null
            }
        }.getOrNull()
    }
}
