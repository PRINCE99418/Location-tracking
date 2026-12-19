package net.tracenet.app.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import net.tracenet.app.registry.SecretProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

data class WaEndpointResult(
    val id: String,
    val label: String,
    val status: String, // FOUND | NOT_FOUND | NO_KEY | LIMIT | BLOCKED | TIMEOUT | ERROR
    val summary: String,
    val rawSnippet: String = ""
)

data class WhatsAppOsintReport(
    val e164: String,
    val e164NoPlus: String,
    val countryName: String,
    val countryIso: String,
    val approxCarrier: String,
    val approxCircle: String,
    val waMeUrl: String,
    val waWebUrl: String,
    val apiMode: String, // LIVE_RAPIDAPI | KEYLESS_LOCAL
    val aboutText: String = "",
    val profilePhotoBase64: String = "",
    val isBusiness: Boolean? = null,
    val linkedDevicesInfo: String = "",
    val privacyInfo: String = "",
    val endpoints: List<WaEndpointResult> = emptyList(),
    val error: String? = null
) {
    fun formatReport(): String = buildString {
        appendLine("TRACENET WHATSAPP-OSINT REPORT")
        appendLine("==============================")
        appendLine("TARGET    : $e164 ($countryName / $countryIso)")
        appendLine("CARRIER   : $approxCarrier // $approxCircle")
        appendLine("MODE      : $apiMode")
        appendLine("WA.ME     : $waMeUrl")
        if (aboutText.isNotBlank()) appendLine("ABOUT     : $aboutText")
        if (isBusiness != null) appendLine("BUSINESS  : ${if (isBusiness) "YES" else "NO"}")
        if (linkedDevicesInfo.isNotBlank()) appendLine("DEVICES   : $linkedDevicesInfo")
        if (privacyInfo.isNotBlank()) appendLine("PRIVACY   : $privacyInfo")
        if (endpoints.isNotEmpty()) {
            appendLine("ENDPOINTS :")
            endpoints.forEach { ep ->
                appendLine("  [${ep.status}] ${ep.label}: ${ep.summary}")
            }
        }
    }.trim()
}

/**
 * Integrates the RapidAPI endpoint contract used by kinghacker0/WhatsApp-OSINT
 * (https://whatsapp-osint.p.rapidapi.com) with graceful zero-key local fallback.
 *
 * API Key resolution order (never hardcoded):
 * 1. Encrypted runtime key store (RAPIDAPI_WA_KEY, saved via Settings or WA OSINT tab)
 * 2. AI Studio Secrets / .env BuildConfig.RAPIDAPI_WA_KEY
 * 3. Fallback to WHATSAPP_API_KEY if configured
 */
@Singleton
class WhatsAppOsintEngine @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val secretProvider: SecretProvider
) {
    companion object {
        const val KEY_ENV_NAME = "RAPIDAPI_WA_KEY"
        const val RAPIDAPI_HOST = "whatsapp-osint.p.rapidapi.com"
        const val BASE_URL = "https://$RAPIDAPI_HOST"

        internal fun extractAboutText(rawBody: String): String {
            val trimmed = rawBody.trim()
            if (trimmed.isBlank() || trimmed == "null") return ""
            return runCatching {
                if (trimmed.startsWith("{")) {
                    val obj = JSONObject(trimmed)
                    listOf("about", "status", "text", "bio", "message", "data")
                        .firstNotNullOfOrNull { k ->
                            obj.optString(k, "").takeIf { it.isNotBlank() && it != "null" }
                        }.orEmpty()
                } else {
                    trimmed.trim('"')
                }
            }.getOrDefault(trimmed.take(180))
        }

        internal fun extractBase64Photo(rawBody: String): String {
            val trimmed = rawBody.trim()
            if (trimmed.isBlank() || trimmed == "null") return ""
            val candidate = runCatching {
                if (trimmed.startsWith("{")) {
                    val obj = JSONObject(trimmed)
                    listOf("data", "base64", "image", "photo", "pic", "url")
                        .firstNotNullOfOrNull { k ->
                            obj.optString(k, "").takeIf { it.length > 80 && it != "null" }
                        }.orEmpty()
                } else {
                    trimmed.trim('"')
                }
            }.getOrDefault("")
            if (candidate.startsWith("http://", true) || candidate.startsWith("https://", true)) return ""
            return candidate
                .removePrefix("data:image/jpeg;base64,")
                .removePrefix("data:image/png;base64,")
                .removePrefix("data:image/webp;base64,")
                .trim()
        }

        internal fun parseBusinessFlag(rawBody: String): Boolean? {
            val trimmed = rawBody.trim()
            if (trimmed.isBlank() || trimmed == "null") return null
            return runCatching {
                if (trimmed.startsWith("{")) {
                    val obj = JSONObject(trimmed)
                    when {
                        obj.has("isBusiness") -> obj.optBoolean("isBusiness")
                        obj.has("business") -> obj.optBoolean("business")
                        obj.has("is_business") -> obj.optBoolean("is_business")
                        else -> {
                            val lower = trimmed.lowercase()
                            when {
                                lower.contains("\"verified\"") || lower.contains("business profile") -> true
                                lower.contains("not a business") -> false
                                else -> null
                            }
                        }
                    }
                } else null
            }.getOrNull()
        }

        internal fun summarizeJsonValue(rawBody: String): String {
            val trimmed = rawBody.trim()
            if (trimmed.isBlank() || trimmed == "null" || trimmed == "{}" || trimmed == "[]") return "No public data"
            return runCatching {
                when {
                    trimmed.startsWith("{") -> {
                        val obj = JSONObject(trimmed)
                        val pairs = buildList {
                            val keys = obj.keys()
                            while (keys.hasNext() && size < 4) {
                                val k = keys.next()
                                val v = obj.opt(k)?.toString().orEmpty()
                                if (v.isNotBlank() && v != "null" && v.length <= 60) {
                                    add("$k: $v")
                                }
                            }
                        }
                        pairs.joinToString(" · ").ifBlank { trimmed.take(120) }
                    }
                    trimmed.startsWith("[") -> {
                        val arr = JSONArray(trimmed)
                        "${arr.length()} record(s)"
                    }
                    else -> trimmed.take(120)
                }
            }.getOrDefault(trimmed.take(120))
        }
    }

    suspend fun hasConfiguredKey(): Boolean = resolveRapidApiKey().isNotBlank()

    private suspend fun resolveRapidApiKey(): String {
        val primary = secretProvider.resolveKey(KEY_ENV_NAME)
        if (primary.isNotBlank()) return primary
        return secretProvider.resolveKey("WHATSAPP_API_KEY")
    }

    suspend fun inspect(
        rawPhone: String,
        defaultCountryCode: String = "+92"
    ): WhatsAppOsintReport = withContext(Dispatchers.IO) {
        val normalized = PhoneNormalizer.normalize(rawPhone, defaultCountryCode).getOrElse { err ->
            return@withContext WhatsAppOsintReport(
                e164 = rawPhone.trim(),
                e164NoPlus = "",
                countryName = "",
                countryIso = "",
                approxCarrier = "",
                approxCircle = "",
                waMeUrl = "",
                waWebUrl = "",
                apiMode = "KEYLESS_LOCAL",
                error = err.message ?: "Enter a valid E.164 phone number (e.g. +923001234567)"
            )
        }

        val waMe = "https://wa.me/${normalized.e164NoPlus}"
        val waWeb = "https://api.whatsapp.com/send?phone=${normalized.e164NoPlus}"
        val apiKey = resolveRapidApiKey()

        if (apiKey.isBlank()) {
            val noKeyEndpoints = listOf(
                WaEndpointResult("about", "About / Status (/about)", "NO_KEY", "Add RAPIDAPI_WA_KEY to query"),
                WaEndpointResult("pic", "Profile Photo (/wspic/b64)", "NO_KEY", "Add RAPIDAPI_WA_KEY to query"),
                WaEndpointResult("bizos", "Business Verify (/bizos)", "NO_KEY", "Add RAPIDAPI_WA_KEY to query"),
                WaEndpointResult("devices", "Linked Devices (/devices)", "NO_KEY", "Add RAPIDAPI_WA_KEY to query"),
                WaEndpointResult("privacy", "Privacy Review (/privacy)", "NO_KEY", "Add RAPIDAPI_WA_KEY to query")
            )
            return@withContext WhatsAppOsintReport(
                e164 = normalized.e164,
                e164NoPlus = normalized.e164NoPlus,
                countryName = normalized.countryName,
                countryIso = normalized.countryIso,
                approxCarrier = normalized.approxCarrier,
                approxCircle = normalized.approxCircle,
                waMeUrl = waMe,
                waWebUrl = waWeb,
                apiMode = "KEYLESS_LOCAL",
                endpoints = noKeyEndpoints
            )
        }

        val digits = URLEncoder.encode(normalized.e164NoPlus, "UTF-8")
        coroutineScope {
            val aboutDef = async { executeGet(apiKey, "/about?phone=$digits", "about", "About / Status (/about)") }
            val picDef = async { executeGet(apiKey, "/wspic/b64?phone=$digits", "pic", "Profile Photo (/wspic/b64)") }
            val bizDef = async { executePostBiz(apiKey, normalized.e164NoPlus) }
            val devDef = async { executeGet(apiKey, "/devices?phone=$digits", "devices", "Linked Devices (/devices)") }
            val privDef = async { executeGet(apiKey, "/privacy?phone=$digits", "privacy", "Privacy Review (/privacy)") }

            val aboutResp = aboutDef.await()
            val picResp = picDef.await()
            val bizResp = bizDef.await()
            val devResp = devDef.await()
            val privResp = privDef.await()

            val aboutText = if (aboutResp.first.status == "FOUND") extractAboutText(aboutResp.second) else ""
            val photoB64 = if (picResp.first.status == "FOUND") extractBase64Photo(picResp.second) else ""
            val isBiz = if (bizResp.first.status == "FOUND") parseBusinessFlag(bizResp.second) else null
            val devText = if (devResp.first.status == "FOUND") summarizeJsonValue(devResp.second) else ""
            val privText = if (privResp.first.status == "FOUND") summarizeJsonValue(privResp.second) else ""

            val endpoints = listOf(
                aboutResp.first.copy(
                    summary = if (aboutText.isNotBlank()) aboutText else aboutResp.first.summary
                ),
                picResp.first.copy(
                    summary = if (photoB64.isNotBlank()) "Photo retrieved (Base64)" else picResp.first.summary
                ),
                bizResp.first.copy(
                    summary = when (isBiz) {
                        true -> "WhatsApp Business account"
                        false -> "Standard personal account"
                        null -> bizResp.first.summary
                    }
                ),
                devResp.first.copy(
                    summary = if (devText.isNotBlank()) devText else devResp.first.summary
                ),
                privResp.first.copy(
                    summary = if (privText.isNotBlank()) privText else privResp.first.summary
                )
            )

            WhatsAppOsintReport(
                e164 = normalized.e164,
                e164NoPlus = normalized.e164NoPlus,
                countryName = normalized.countryName,
                countryIso = normalized.countryIso,
                approxCarrier = normalized.approxCarrier,
                approxCircle = normalized.approxCircle,
                waMeUrl = waMe,
                waWebUrl = waWeb,
                apiMode = "LIVE_RAPIDAPI",
                aboutText = aboutText,
                profilePhotoBase64 = photoB64,
                isBusiness = isBiz,
                linkedDevicesInfo = devText,
                privacyInfo = privText,
                endpoints = endpoints
            )
        }
    }

    private fun executeGet(
        apiKey: String,
        pathWithQuery: String,
        id: String,
        label: String
    ): Pair<WaEndpointResult, String> {
        return runCatching {
            val req = Request.Builder()
                .url("$BASE_URL$pathWithQuery")
                .header("X-RapidAPI-Key", apiKey)
                .header("X-RapidAPI-Host", RAPIDAPI_HOST)
                .header("Accept", "application/json")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                mapHttpResponse(id, label, resp.code, body) to body
            }
        }.getOrElse { err ->
            WaEndpointResult(id, label, "TIMEOUT", err.message ?: "Request failed") to ""
        }
    }

    private fun executePostBiz(
        apiKey: String,
        e164NoPlus: String
    ): Pair<WaEndpointResult, String> {
        val id = "bizos"
        val label = "Business Verify (/bizos)"
        return runCatching {
            val payload = JSONObject().put("phone", e164NoPlus).toString()
            val req = Request.Builder()
                .url("$BASE_URL/bizos")
                .header("X-RapidAPI-Key", apiKey)
                .header("X-RapidAPI-Host", RAPIDAPI_HOST)
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                mapHttpResponse(id, label, resp.code, body) to body
            }
        }.getOrElse { err ->
            WaEndpointResult(id, label, "TIMEOUT", err.message ?: "Request failed") to ""
        }
    }

    private fun mapHttpResponse(id: String, label: String, code: Int, body: String): WaEndpointResult {
        return when (code) {
            in 200..299 -> {
                val empty = body.isBlank() || body.trim() == "null" || body.trim() == "{}"
                if (empty) WaEndpointResult(id, label, "NOT_FOUND", "No public data returned")
                else WaEndpointResult(id, label, "FOUND", summarizeJsonValue(body), body.take(240))
            }
            404 -> WaEndpointResult(id, label, "NOT_FOUND", "Not found / hidden by privacy")
            401, 403 -> WaEndpointResult(id, label, "BLOCKED", "Invalid key or API subscription needed (HTTP $code)")
            429 -> WaEndpointResult(id, label, "LIMIT", "RapidAPI rate limit reached (HTTP 429)")
            else -> WaEndpointResult(id, label, "ERROR", "Endpoint returned HTTP $code")
        }
    }
}
