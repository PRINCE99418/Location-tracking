package net.tracenet.app.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class DnsRecord(
    val type: String,
    val name: String,
    val data: String,
    val ttl: Int
)

data class TlsProbeResult(
    val reachable: Boolean,
    val httpStatus: Int,
    val tlsVersion: String,
    val cipherSuite: String,
    val certSubject: String,
    val certIssuer: String,
    val certExpiry: String,
    val serverHeader: String,
    val hstsPresent: Boolean,
    val finalUrl: String,
    val error: String? = null
)

data class RdapResult(
    val handle: String,
    val name: String,
    val country: String,
    val registrarOrOrg: String,
    val statuses: List<String>,
    val error: String? = null
)

data class NetReconReport(
    val target: String,
    val dnsRecords: List<DnsRecord> = emptyList(),
    val tls: TlsProbeResult? = null,
    val rdap: RdapResult? = null,
    val elapsedMs: Long = 0L,
    val error: String? = null
)

@Singleton
class NetReconEngine @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val ipv4Regex = Regex("^((25[0-5]|(2[0-4]|1\\d|[1-9]|)\\d)\\.?\\b){4}$")
    private val hostRegex = Regex("^[a-zA-Z0-9.-]{2,253}$")

    fun normalizeHost(raw: String): String {
        return raw.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore(":")
            .lowercase()
    }

    suspend fun probe(rawTarget: String): NetReconReport = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val host = normalizeHost(rawTarget)
        if (host.isBlank() || (!hostRegex.matches(host) && !host.contains(":"))) {
            return@withContext NetReconReport(
                target = rawTarget,
                error = "> ERR: MALFORMED HOSTNAME OR IP"
            )
        }
        val isIp = ipv4Regex.matches(host) || host.contains(":")

        coroutineScope {
            val dnsDeferred = async {
                if (isIp) emptyList() else queryDns(host)
            }
            val tlsDeferred = async {
                probeTlsAndHeaders(host)
            }
            val rdapDeferred = async {
                queryRdap(host, isIp)
            }

            NetReconReport(
                target = host,
                dnsRecords = dnsDeferred.await(),
                tls = tlsDeferred.await(),
                rdap = rdapDeferred.await(),
                elapsedMs = System.currentTimeMillis() - started
            )
        }
    }

    suspend fun queryDnsOnly(rawHost: String): List<DnsRecord> = withContext(Dispatchers.IO) {
        val host = normalizeHost(rawHost)
        if (host.isBlank()) emptyList() else queryDns(host)
    }

    private suspend fun queryDns(host: String): List<DnsRecord> = coroutineScope {
        val types = listOf("A", "AAAA", "MX", "TXT", "NS")
        types.map { rrType ->
            async {
                runCatching {
                    val encoded = URLEncoder.encode(host, "UTF-8")
                    val url = "https://dns.google/resolve?name=$encoded&type=$rrType"
                    val req = Request.Builder()
                        .url(url)
                        .header("Accept", "application/dns-json")
                        .get()
                        .build()
                    okHttpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use emptyList()
                        val body = resp.body?.string().orEmpty()
                        val json = JSONObject(body)
                        val answers = json.optJSONArray("Answer") ?: return@use emptyList()
                        buildList {
                            for (i in 0 until answers.length()) {
                                val obj = answers.optJSONObject(i) ?: continue
                                add(
                                    DnsRecord(
                                        type = rrType,
                                        name = obj.optString("name", host),
                                        data = obj.optString("data", ""),
                                        ttl = obj.optInt("TTL", 0)
                                    )
                                )
                            }
                        }
                    }
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()
    }

    private fun probeTlsAndHeaders(host: String): TlsProbeResult {
        return runCatching {
            val url = "https://$host/"
            val headReq = Request.Builder().url(url).head().build()
            var response = okHttpClient.newCall(headReq).execute()
            if (response.code == 405) {
                response.close()
                response = okHttpClient.newCall(Request.Builder().url(url).get().build()).execute()
            }
            response.use { resp ->
                val handshake = resp.handshake
                val cert = handshake?.peerCertificates?.firstOrNull() as? X509Certificate
                val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                TlsProbeResult(
                    reachable = true,
                    httpStatus = resp.code,
                    tlsVersion = handshake?.tlsVersion?.javaName ?: "NONE",
                    cipherSuite = handshake?.cipherSuite?.javaName ?: "NONE",
                    certSubject = cert?.subjectX500Principal?.name ?: "N/A",
                    certIssuer = cert?.issuerX500Principal?.name ?: "N/A",
                    certExpiry = cert?.notAfter?.let { dateFmt.format(it) } ?: "N/A",
                    serverHeader = resp.header("Server").orEmpty().ifBlank { "HIDDEN" },
                    hstsPresent = resp.header("Strict-Transport-Security") != null,
                    finalUrl = resp.request.url.toString()
                )
            }
        }.getOrElse { err ->
            TlsProbeResult(
                reachable = false,
                httpStatus = 0,
                tlsVersion = "FAILED",
                cipherSuite = "N/A",
                certSubject = "N/A",
                certIssuer = "N/A",
                certExpiry = "N/A",
                serverHeader = "N/A",
                hstsPresent = false,
                finalUrl = "https://$host/",
                error = err.message ?: "TLS handshake failed"
            )
        }
    }

    private fun queryRdap(host: String, isIp: Boolean): RdapResult {
        return runCatching {
            val kind = if (isIp) "ip" else "domain"
            val req = Request.Builder()
                .url("https://rdap.org/$kind/$host")
                .header("Accept", "application/rdap+json, application/json")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@use RdapResult(
                        handle = "HTTP ${resp.code}",
                        name = host.uppercase(),
                        country = "",
                        registrarOrOrg = "",
                        statuses = emptyList(),
                        error = "RDAP returned HTTP ${resp.code}"
                    )
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val handle = json.optString("handle", "UNSPECIFIED")
                val name = json.optString("ldhName", json.optString("name", host))
                val country = json.optString("country", "")
                val statusesJson = json.optJSONArray("status")
                val statuses = buildList {
                    if (statusesJson != null) {
                        for (i in 0 until statusesJson.length()) {
                            add(statusesJson.optString(i))
                        }
                    }
                }
                var registrar = ""
                val entities = json.optJSONArray("entities")
                if (entities != null) {
                    for (i in 0 until entities.length()) {
                        val ent = entities.optJSONObject(i) ?: continue
                        val vcard = ent.optJSONArray("vcardArray")
                        if (vcard != null && vcard.length() >= 2) {
                            val props = vcard.optJSONArray(1)
                            if (props != null) {
                                for (j in 0 until props.length()) {
                                    val prop = props.optJSONArray(j) ?: continue
                                    if (prop.optString(0) == "fn") {
                                        registrar = prop.optString(3)
                                        break
                                    }
                                }
                            }
                        }
                        if (registrar.isNotBlank()) break
                    }
                }
                RdapResult(
                    handle = handle,
                    name = name,
                    country = country,
                    registrarOrOrg = registrar.ifBlank { "REGISTRAR UNLISTED" },
                    statuses = statuses
                )
            }
        }.getOrElse { err ->
            RdapResult(
                handle = "ERR",
                name = host.uppercase(),
                country = "",
                registrarOrOrg = "",
                statuses = emptyList(),
                error = err.message ?: "RDAP error"
            )
        }
    }
}
