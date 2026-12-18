package net.tracenet.app.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

// ─── IOC DEFANG / HASH / EXTRACT / ENCODE TOOLKIT (OFFLINE) ────────────────────

data class HashBundle(
    val md5: String,
    val sha1: String,
    val sha256: String,
    val sha512: String
)

data class ExtractedIocs(
    val ipv4s: List<String> = emptyList(),
    val emails: List<String> = emptyList(),
    val urls: List<String> = emptyList(),
    val hashes: List<String> = emptyList(),
    val cves: List<String> = emptyList(),
    val domains: List<String> = emptyList()
) {
    val totalCount: Int
        get() = ipv4s.size + emails.size + urls.size + hashes.size + cves.size + domains.size
}

object IocToolkit {
    private val ipv4Regex = Regex("\\b((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\b")
    private val emailRegex = Regex("\\b[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}\\b")
    private val urlRegex = Regex("https?://[a-zA-Z0-9.-]+(?::\\d+)?(?:/[^\\s\"'<>]*)?", RegexOption.IGNORE_CASE)
    private val cveRegex = Regex("\\bCVE-\\d{4}-\\d{4,7}\\b", RegexOption.IGNORE_CASE)
    private val sha256Regex = Regex("\\b[a-fA-F0-9]{64}\\b")
    private val sha1Regex = Regex("\\b[a-fA-F0-9]{40}\\b")
    private val md5Regex = Regex("\\b[a-fA-F0-9]{32}\\b")
    private val domainRegex = Regex("\\b(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+(?:com|net|org|io|dev|gov|edu|pk|in|uk|de|info|biz|co|me|xyz|app|ai|security|ru|cn)\\b", RegexOption.IGNORE_CASE)

    fun defang(raw: String): String {
        return raw.trim()
            .replace(Regex("https://", RegexOption.IGNORE_CASE), "hxxps[://]")
            .replace(Regex("http://", RegexOption.IGNORE_CASE), "hxxp[://]")
            .replace(".", "[.]")
            .replace("@", "[@]")
    }

    fun refang(raw: String): String {
        return raw.trim()
            .replace(Regex("hxxps\\[://\\]", RegexOption.IGNORE_CASE), "https://")
            .replace(Regex("hxxp\\[://\\]", RegexOption.IGNORE_CASE), "http://")
            .replace("[.]", ".")
            .replace("[@]", "@")
            .replace("(dot)", ".")
    }

    fun computeHashes(input: String): HashBundle {
        val bytes = input.toByteArray(Charsets.UTF_8)
        return HashBundle(
            md5 = digestHex(bytes, "MD5"),
            sha1 = digestHex(bytes, "SHA-1"),
            sha256 = digestHex(bytes, "SHA-256"),
            sha512 = digestHex(bytes, "SHA-512")
        )
    }

    private fun digestHex(bytes: ByteArray, algorithm: String): String {
        val md = MessageDigest.getInstance(algorithm)
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    fun md5Of(input: String): String = digestHex(input.toByteArray(Charsets.UTF_8), "MD5")

    fun sha256Of(input: String): String = digestHex(input.toByteArray(Charsets.UTF_8), "SHA-256")

    fun encodeBase64(input: String): String =
        Base64.getEncoder().encodeToString(input.toByteArray(Charsets.UTF_8))

    fun decodeBase64(input: String): String = runCatching {
        String(Base64.getDecoder().decode(input.trim()), Charsets.UTF_8)
    }.getOrElse { "> ERR: INVALID BASE64 INPUT" }

    fun encodeUrl(input: String): String = URLEncoder.encode(input, "UTF-8")

    fun decodeUrl(input: String): String = runCatching {
        URLDecoder.decode(input, "UTF-8")
    }.getOrElse { "> ERR: INVALID URL ENCODING" }

    fun detectIndicatorType(raw: String): String {
        val value = refang(raw)
        if (value.isBlank()) return "EMPTY"
        return when {
            value.matches(Regex("^[a-fA-F0-9]{128}$")) -> "SHA-512"
            value.matches(Regex("^[a-fA-F0-9]{64}$")) -> "SHA-256"
            value.matches(Regex("^[a-fA-F0-9]{40}$")) -> "SHA-1"
            value.matches(Regex("^[a-fA-F0-9]{32}$")) -> "MD5"
            cveRegex.matches(value) -> "CVE"
            ipv4Regex.matches(value) -> "IPV4"
            value.contains(":") && value.matches(Regex("^[0-9a-fA-F:]{3,39}$")) -> "IPV6"
            emailRegex.matches(value) -> "EMAIL"
            urlRegex.matches(value) -> "URL"
            value.matches(Regex("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$")) -> "DOMAIN"
            else -> "TEXT / RAW"
        }
    }

    fun extractIocs(rawText: String): ExtractedIocs {
        val text = refang(rawText)
        val emails = emailRegex.findAll(text).map { it.value.lowercase() }.distinct().take(30).toList()
        val urls = urlRegex.findAll(text).map { it.value }.distinct().take(30).toList()
        val ips = ipv4Regex.findAll(text).map { it.value }.distinct().take(30).toList()
        val cves = cveRegex.findAll(text).map { it.value.uppercase() }.distinct().take(20).toList()
        val sha256s = sha256Regex.findAll(text).map { it.value.lowercase() }.toSet()
        val sha1s = sha1Regex.findAll(text).map { it.value.lowercase() }.filter { h -> sha256s.none { it.contains(h) } }.toSet()
        val md5s = md5Regex.findAll(text).map { it.value.lowercase() }.filter { h ->
            sha256s.none { it.contains(h) } && sha1s.none { it.contains(h) }
        }.toSet()
        val hashes = (sha256s + sha1s + md5s).take(25)
        val domains = domainRegex.findAll(text)
            .map { it.value.lowercase() }
            .filterNot { dom -> emails.any { it.endsWith("@$dom") } }
            .distinct()
            .take(30)
            .toList()
        return ExtractedIocs(
            ipv4s = ips,
            emails = emails,
            urls = urls,
            hashes = hashes,
            cves = cves,
            domains = domains
        )
    }

    fun portalLinksFor(raw: String): List<Pair<String, String>> {
        val value = refang(raw)
        if (value.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(value, "UTF-8")
        return when (detectIndicatorType(value)) {
            "IPV4", "IPV6" -> listOf(
                "VIRUSTOTAL" to "https://www.virustotal.com/gui/ip-address/$encoded",
                "ABUSEIPDB" to "https://www.abuseipdb.com/check/$encoded",
                "SHODAN" to "https://www.shodan.io/host/$encoded",
                "BGP.TOOLS" to "https://bgp.tools/prefix/$encoded"
            )
            "DOMAIN" -> listOf(
                "VIRUSTOTAL" to "https://www.virustotal.com/gui/domain/$encoded",
                "URLSCAN" to "https://urlscan.io/search/#domain%3A$encoded",
                "CRT.SH" to "https://crt.sh/?q=%25.$encoded",
                "SHODAN" to "https://www.shodan.io/search?query=hostname%3A$encoded"
            )
            "MD5", "SHA-1", "SHA-256", "SHA-512" -> listOf(
                "VIRUSTOTAL" to "https://www.virustotal.com/gui/file/$encoded",
                "MALWAREBAZAAR" to "https://bazaar.abuse.ch/browse.php?search=$encoded"
            )
            "CVE" -> listOf(
                "NVD NIST" to "https://nvd.nist.gov/vuln/detail/${value.uppercase()}",
                "MITRE CVE" to "https://www.cve.org/CVERecord?id=${value.uppercase()}"
            )
            else -> listOf(
                "VIRUSTOTAL" to "https://www.virustotal.com/gui/search/$encoded",
                "URLSCAN" to "https://urlscan.io/search/#$encoded"
            )
        }
    }
}

// ─── EMAIL & DOMAIN AUTH OSINT ─────────────────────────────────────────────────

data class EmailOsintReport(
    val email: String,
    val localPart: String,
    val domain: String,
    val providerType: String, // FREE | DISPOSABLE | CUSTOM/CORP
    val mxRecords: List<String> = emptyList(),
    val spfRecord: String = "",
    val dmarcRecord: String = "",
    val authGrade: String = "UNKNOWN", // STRICT | MODERATE | WEAK | NO_DMARC
    val gravatarFound: Boolean = false,
    val gravatarName: String = "",
    val gravatarProfileUrl: String = "",
    val gravatarAbout: String = "",
    val error: String? = null
)

@Singleton
class EmailOsintEngine @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val emailRegex = Regex("^[a-zA-Z0-9._%+-]+@([a-zA-Z0-9.-]+\\.[a-zA-Z]{2,})$")
    private val freeProviders = setOf(
        "gmail.com", "googlemail.com", "yahoo.com", "outlook.com", "hotmail.com",
        "live.com", "icloud.com", "proton.me", "protonmail.com", "aol.com", "yandex.com", "zoho.com"
    )
    private val disposableProviders = setOf(
        "mailinator.com", "guerrillamail.com", "10minutemail.com", "tempmail.com",
        "temp-mail.org", "yopmail.com", "throwawaymail.com", "trashmail.com",
        "getnada.com", "sharklasers.com", "dispostable.com", "mohmal.com"
    )

    suspend fun inspect(rawEmail: String): EmailOsintReport = withContext(Dispatchers.IO) {
        val email = rawEmail.trim().lowercase()
        val match = emailRegex.matchEntire(email)
            ?: return@withContext EmailOsintReport(
                email = rawEmail,
                localPart = "",
                domain = "",
                providerType = "INVALID",
                error = "> ERR: MALFORMED EMAIL ADDRESS"
            )

        val localPart = email.substringBefore("@")
        val domain = match.groupValues[1]
        val providerType = when {
            domain in disposableProviders -> "DISPOSABLE / TEMP"
            domain in freeProviders -> "FREE PROVIDER"
            else -> "CUSTOM / CORPORATE"
        }

        coroutineScope {
            val mxDeferred = async { queryDnsTxtOrMx(domain, "MX") }
            val txtDeferred = async { queryDnsTxtOrMx(domain, "TXT") }
            val dmarcDeferred = async { queryDnsTxtOrMx("_dmarc.$domain", "TXT") }
            val gravatarDeferred = async { checkGravatar(email) }

            val mxRecords = mxDeferred.await()
            val txtRecords = txtDeferred.await()
            val dmarcRecords = dmarcDeferred.await()
            val gravatar = gravatarDeferred.await()

            val spf = txtRecords.firstOrNull { it.contains("v=spf1", ignoreCase = true) }.orEmpty()
            val dmarc = dmarcRecords.firstOrNull { it.contains("v=dmarc1", ignoreCase = true) }.orEmpty()

            val grade = when {
                dmarc.contains("p=reject", ignoreCase = true) && spf.isNotBlank() -> "STRICT"
                dmarc.contains("p=quarantine", ignoreCase = true) -> "MODERATE"
                dmarc.contains("p=none", ignoreCase = true) -> "WEAK"
                dmarc.isBlank() -> "NO_DMARC"
                else -> "MODERATE"
            }

            EmailOsintReport(
                email = email,
                localPart = localPart,
                domain = domain,
                providerType = providerType,
                mxRecords = mxRecords.take(8),
                spfRecord = spf,
                dmarcRecord = dmarc,
                authGrade = grade,
                gravatarFound = gravatar.first,
                gravatarName = gravatar.second,
                gravatarProfileUrl = gravatar.third.first,
                gravatarAbout = gravatar.third.second
            )
        }
    }

    private fun queryDnsTxtOrMx(name: String, type: String): List<String> {
        return runCatching {
            val encoded = URLEncoder.encode(name, "UTF-8")
            val req = Request.Builder()
                .url("https://dns.google/resolve?name=$encoded&type=$type")
                .header("Accept", "application/dns-json")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val answers = JSONObject(resp.body?.string().orEmpty()).optJSONArray("Answer") ?: return@use emptyList()
                buildList {
                    for (i in 0 until answers.length()) {
                        val data = answers.optJSONObject(i)?.optString("data", "").orEmpty().trim('"')
                        if (data.isNotBlank()) add(data)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun checkGravatar(email: String): Triple<Boolean, String, Pair<String, String>> {
        val hash = IocToolkit.md5Of(email)
        return runCatching {
            val req = Request.Builder()
                .url("https://www.gravatar.com/$hash.json")
                .header("User-Agent", "TraceNet-OSINT/1.0")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use Triple(false, "", "" to "")
                val entry = JSONObject(resp.body?.string().orEmpty())
                    .optJSONArray("entry")
                    ?.optJSONObject(0) ?: return@use Triple(false, "", "" to "")
                val name = entry.optString("displayName", entry.optString("preferredUsername", ""))
                val profileUrl = entry.optString("profileUrl", "https://gravatar.com/$hash")
                val about = entry.optString("aboutMe", "")
                Triple(true, name, profileUrl to about)
            }
        }.getOrDefault(Triple(false, "", "" to ""))
    }
}

// ─── USERNAME / PUBLIC HANDLE OSINT ────────────────────────────────────────────

data class HandleProfileResult(
    val platform: String,
    val status: String, // FOUND | NOT_FOUND | BLOCKED | TIMEOUT
    val profileUrl: String,
    val displayName: String = "",
    val summary: String = ""
)

@Singleton
class HandleOsintEngine @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val handleRegex = Regex("^[a-zA-Z0-9._-]{1,39}$")

    fun isValidHandle(raw: String): Boolean = handleRegex.matches(raw.trim().removePrefix("@"))

    suspend fun search(rawHandle: String): List<HandleProfileResult> = withContext(Dispatchers.IO) {
        val handle = rawHandle.trim().removePrefix("@")
        if (!handleRegex.matches(handle)) return@withContext emptyList()
        val enc = URLEncoder.encode(handle, "UTF-8")
        val semaphore = Semaphore(4)

        val checks: List<suspend () -> HandleProfileResult> = listOf(
            { probeGitHub(handle, enc) },
            { probeGitLab(handle, enc) },
            { probeHackerNews(handle, enc) },
            { probeDevTo(handle, enc) },
            { probeKeybase(handle, enc) },
            { probeDockerHub(handle, enc) },
            { probeReddit(handle, enc) }
        )

        coroutineScope {
            checks.map { fn ->
                async { semaphore.withPermit { fn() } }
            }.awaitAll()
        }
    }

    private fun getJson(url: String): Pair<Int, String> {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "TraceNet-OSINT/1.0")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }.getOrElse { -1 to "" }
    }

    private fun probeGitHub(handle: String, enc: String): HandleProfileResult {
        val url = "https://github.com/$enc"
        val (code, body) = getJson("https://api.github.com/users/$enc")
        if (code == 404) return HandleProfileResult("GITHUB", "NOT_FOUND", url)
        if (code == 403 || code == 429) return HandleProfileResult("GITHUB", "BLOCKED", url)
        if (code != 200) return HandleProfileResult("GITHUB", "TIMEOUT", url)
        return runCatching {
            val j = JSONObject(body)
            val name = j.optString("name", "").ifBlank { j.optString("login", handle) }
            val repos = j.optInt("public_repos", 0)
            val followers = j.optInt("followers", 0)
            val loc = j.optString("location", "")
            val info = listOfNotNull(
                "REPOS:$repos",
                "FOLLOWERS:$followers",
                loc.takeIf { it.isNotBlank() }?.let { "LOC:$it" }
            ).joinToString(" // ")
            HandleProfileResult("GITHUB", "FOUND", j.optString("html_url", url), name, info)
        }.getOrDefault(HandleProfileResult("GITHUB", "FOUND", url, handle))
    }

    private fun probeGitLab(handle: String, enc: String): HandleProfileResult {
        val url = "https://gitlab.com/$enc"
        val (code, body) = getJson("https://gitlab.com/api/v4/users?username=$enc")
        if (code != 200) return HandleProfileResult("GITLAB", if (code == 429) "BLOCKED" else "TIMEOUT", url)
        return runCatching {
            val arr = JSONArray(body)
            if (arr.length() == 0) return@runCatching HandleProfileResult("GITLAB", "NOT_FOUND", url)
            val j = arr.getJSONObject(0)
            HandleProfileResult(
                platform = "GITLAB",
                status = "FOUND",
                profileUrl = j.optString("web_url", url),
                displayName = j.optString("name", handle),
                summary = "STATE:${j.optString("state", "active").uppercase()}"
            )
        }.getOrDefault(HandleProfileResult("GITLAB", "NOT_FOUND", url))
    }

    private fun probeHackerNews(handle: String, enc: String): HandleProfileResult {
        val url = "https://news.ycombinator.com/user?id=$enc"
        val (code, body) = getJson("https://hacker-news.firebaseio.com/v0/user/$enc.json")
        if (code != 200) return HandleProfileResult("HACKERNEWS", "TIMEOUT", url)
        if (body.trim() == "null" || body.isBlank()) return HandleProfileResult("HACKERNEWS", "NOT_FOUND", url)
        return runCatching {
            val j = JSONObject(body)
            val karma = j.optInt("karma", 0)
            HandleProfileResult("HACKERNEWS", "FOUND", url, j.optString("id", handle), "KARMA:$karma")
        }.getOrDefault(HandleProfileResult("HACKERNEWS", "NOT_FOUND", url))
    }

    private fun probeDevTo(handle: String, enc: String): HandleProfileResult {
        val url = "https://dev.to/$enc"
        val (code, body) = getJson("https://dev.to/api/users/by_username?url=$enc")
        if (code == 404) return HandleProfileResult("DEV.TO", "NOT_FOUND", url)
        if (code != 200) return HandleProfileResult("DEV.TO", if (code == 429) "BLOCKED" else "TIMEOUT", url)
        return runCatching {
            val j = JSONObject(body)
            val name = j.optString("name", handle)
            val loc = j.optString("location", "")
            val gh = j.optString("github_username", "")
            val summary = listOfNotNull(
                loc.takeIf { it.isNotBlank() }?.let { "LOC:$it" },
                gh.takeIf { it.isNotBlank() }?.let { "GH:@$it" }
            ).joinToString(" // ")
            HandleProfileResult("DEV.TO", "FOUND", url, name, summary.ifBlank { "REGISTERED PROFILE" })
        }.getOrDefault(HandleProfileResult("DEV.TO", "FOUND", url, handle))
    }

    private fun probeKeybase(handle: String, enc: String): HandleProfileResult {
        val url = "https://keybase.io/$enc"
        val (code, body) = getJson("https://keybase.io/_/api/1.0/user/lookup.json?usernames=$enc")
        if (code != 200) return HandleProfileResult("KEYBASE", "TIMEOUT", url)
        return runCatching {
            val them = JSONObject(body).optJSONArray("them")
            val user = them?.optJSONObject(0)
            if (user == null || user.optString("id").isBlank()) {
                return@runCatching HandleProfileResult("KEYBASE", "NOT_FOUND", url)
            }
            val fullName = user.optJSONObject("profile")?.optString("full_name", "").orEmpty()
            val loc = user.optJSONObject("profile")?.optString("location", "").orEmpty()
            HandleProfileResult(
                platform = "KEYBASE",
                status = "FOUND",
                profileUrl = url,
                displayName = fullName.ifBlank { handle },
                summary = if (loc.isNotBlank()) "LOC:$loc" else "VERIFIED CRYPTO ID"
            )
        }.getOrDefault(HandleProfileResult("KEYBASE", "NOT_FOUND", url))
    }

    private fun probeDockerHub(handle: String, enc: String): HandleProfileResult {
        val url = "https://hub.docker.com/u/$enc"
        val (code, body) = getJson("https://hub.docker.com/v2/users/$enc/")
        if (code == 404) return HandleProfileResult("DOCKERHUB", "NOT_FOUND", url)
        if (code != 200) return HandleProfileResult("DOCKERHUB", "TIMEOUT", url)
        return runCatching {
            val j = JSONObject(body)
            HandleProfileResult(
                platform = "DOCKERHUB",
                status = "FOUND",
                profileUrl = url,
                displayName = j.optString("full_name", "").ifBlank { j.optString("username", handle) },
                summary = j.optString("company", "").ifBlank { "PUBLIC REGISTRY ACCOUNT" }
            )
        }.getOrDefault(HandleProfileResult("DOCKERHUB", "FOUND", url, handle))
    }

    private fun probeReddit(handle: String, enc: String): HandleProfileResult {
        val url = "https://www.reddit.com/user/$enc"
        val (code, body) = getJson("https://www.reddit.com/user/$enc/about.json")
        if (code == 404) return HandleProfileResult("REDDIT", "NOT_FOUND", url)
        if (code == 403 || code == 429) return HandleProfileResult("REDDIT", "BLOCKED", url)
        if (code != 200) return HandleProfileResult("REDDIT", "TIMEOUT", url)
        return runCatching {
            val data = JSONObject(body).optJSONObject("data") ?: return@runCatching HandleProfileResult("REDDIT", "NOT_FOUND", url)
            val karma = data.optInt("total_karma", data.optInt("link_karma", 0) + data.optInt("comment_karma", 0))
            val verified = data.optBoolean("verified", false)
            HandleProfileResult("REDDIT", "FOUND", url, data.optString("name", handle), "KARMA:$karma // VERIFIED:$verified")
        }.getOrDefault(HandleProfileResult("REDDIT", "NOT_FOUND", url))
    }
}

// ─── PASSIVE CT SUBDOMAINS + WAYBACK ARCHIVE + WELL-KNOWN FILES ────────────────

data class SubdomainArchiveReport(
    val domain: String,
    val subdomains: List<String> = emptyList(),
    val topIssuers: List<String> = emptyList(),
    val waybackAvailable: Boolean = false,
    val waybackUrl: String = "",
    val waybackTimestamp: String = "",
    val securityTxtSnippet: String = "",
    val robotsTxtSnippet: String = "",
    val error: String? = null
)

@Singleton
class SubdomainArchiveEngine @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val hostRegex = Regex("^[a-zA-Z0-9.-]{2,253}$")

    fun normalizeDomain(raw: String): String {
        return raw.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore(":")
            .removePrefix("www.")
            .lowercase()
    }

    suspend fun discover(rawDomain: String): SubdomainArchiveReport = withContext(Dispatchers.IO) {
        val domain = normalizeDomain(rawDomain)
        if (domain.isBlank() || !domain.contains(".") || !hostRegex.matches(domain)) {
            return@withContext SubdomainArchiveReport(
                domain = rawDomain,
                error = "> ERR: ENTER A VALID DOMAIN (E.G. example.com)"
            )
        }

        coroutineScope {
            val ctDeferred = async { queryCrtSh(domain) }
            val wbDeferred = async { queryWayback(domain) }
            val secTxtDeferred = async { fetchWellKnown("https://$domain/.well-known/security.txt") }
            val robotsDeferred = async { fetchWellKnown("https://$domain/robots.txt") }

            val (subdomains, issuers) = ctDeferred.await()
            val (wbOk, wbUrl, wbTs) = wbDeferred.await()
            SubdomainArchiveReport(
                domain = domain,
                subdomains = subdomains,
                topIssuers = issuers,
                waybackAvailable = wbOk,
                waybackUrl = wbUrl,
                waybackTimestamp = wbTs,
                securityTxtSnippet = secTxtDeferred.await(),
                robotsTxtSnippet = robotsDeferred.await()
            )
        }
    }

    private fun queryCrtSh(domain: String): Pair<List<String>, List<String>> {
        return runCatching {
            val enc = URLEncoder.encode("%.$domain", "UTF-8")
            val req = Request.Builder()
                .url("https://crt.sh/?q=$enc&output=json")
                .header("Accept", "application/json")
                .header("User-Agent", "TraceNet-OSINT/1.0")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList<String>() to emptyList()
                val raw = resp.body?.string().orEmpty()
                if (!raw.trim().startsWith("[")) return@use emptyList<String>() to emptyList()
                val arr = JSONArray(raw)
                val hosts = sortedSetOf<String>()
                val issuerCounts = mutableMapOf<String, Int>()
                val limit = minOf(arr.length(), 400)
                for (i in 0 until limit) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val nameVal = obj.optString("name_value", "")
                    nameVal.lines().forEach { line ->
                        val cleaned = line.trim().lowercase().removePrefix("*.")
                        if (cleaned.endsWith(domain) && cleaned.contains(".")) {
                            hosts += cleaned
                        }
                    }
                    val issuer = obj.optString("issuer_name", "")
                    val cn = Regex("CN=([^,]+)").find(issuer)?.groupValues?.get(1)?.trim()
                        ?: Regex("O=([^,]+)").find(issuer)?.groupValues?.get(1)?.trim()
                        ?: ""
                    if (cn.isNotBlank()) issuerCounts[cn] = (issuerCounts[cn] ?: 0) + 1
                }
                val topIssuers = issuerCounts.entries.sortedByDescending { it.value }.take(5).map { "${it.key} (${it.value})" }
                hosts.take(80) to topIssuers
            }
        }.getOrDefault(emptyList<String>() to emptyList())
    }

    private fun queryWayback(domain: String): Triple<Boolean, String, String> {
        return runCatching {
            val enc = URLEncoder.encode(domain, "UTF-8")
            val req = Request.Builder()
                .url("https://archive.org/wayback/available?url=$enc")
                .header("Accept", "application/json")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use Triple(false, "", "")
                val closest = JSONObject(resp.body?.string().orEmpty())
                    .optJSONObject("archived_snapshots")
                    ?.optJSONObject("closest") ?: return@use Triple(false, "", "")
                Triple(
                    closest.optBoolean("available", false),
                    closest.optString("url", ""),
                    closest.optString("timestamp", "")
                )
            }
        }.getOrDefault(Triple(false, "", ""))
    }

    private fun fetchWellKnown(url: String): String {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "TraceNet-OSINT/1.0")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                val text = resp.body?.string().orEmpty().trim()
                if (text.startsWith("<") || text.isBlank()) "" else text.lines().take(10).joinToString("\n").take(450)
            }
        }.getOrDefault("")
    }
}
