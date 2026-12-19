package net.tracenet.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import net.tracenet.app.data.db.LookupEntity
import net.tracenet.app.data.repo.AuditLogRepository
import net.tracenet.app.data.repo.LookupRepository
import net.tracenet.app.domain.CnicValidator
import net.tracenet.app.domain.NetReconEngine
import net.tracenet.app.domain.NetReconReport
import net.tracenet.app.domain.PhoneNormalizer
import net.tracenet.app.domain.RiskAnalyzer
import net.tracenet.app.network.NetworkMonitor
import net.tracenet.app.registry.AdapterStatus
import net.tracenet.app.registry.GenericHttpAdapter
import net.tracenet.app.registry.PlatformType
import net.tracenet.app.registry.RegistryLoader
import net.tracenet.app.registry.RegistryRowStatus
import javax.inject.Inject

// ─── NET RECON (DNS + TLS + RDAP) ──────────────────────────────────────────────

data class NetReconUiState(
    val domainInput: String = "",
    val isBusy: Boolean = false,
    val report: NetReconReport? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class NetReconViewModel @Inject constructor(
    private val reconEngine: NetReconEngine,
    private val auditLogRepository: AuditLogRepository,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    private val _uiState = MutableStateFlow(NetReconUiState())
    val uiState: StateFlow<NetReconUiState> = _uiState.asStateFlow()

    fun onDomainChanged(value: String) {
        _uiState.value = _uiState.value.copy(domainInput = value, errorMessage = null)
    }

    fun runProbe(overrideDomain: String? = null) {
        val target = (overrideDomain ?: _uiState.value.domainInput).trim()
        if (target.isBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = "> ERR: ENTER A DOMAIN OR IP TO PROBE")
            return
        }
        if (!networkMonitor.isOnline()) {
            _uiState.value = _uiState.value.copy(errorMessage = "> ERR: OFFLINE — LIVE DNS/TLS/RDAP REQUIRES NETWORK")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(domainInput = target, isBusy = true, errorMessage = null)
            val report = reconEngine.probe(target)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                report = report,
                errorMessage = report.error
            )
            auditLogRepository.log(
                level = if (report.error == null) "OK" else "WARN",
                module = "NET_RECON",
                target = report.target,
                adapterId = "dns_tls_rdap",
                status = if (report.error == null) "FOUND" else "INVALID",
                message = "DNS=${report.dnsRecords.size} TLS=${report.tls?.tlsVersion ?: "N/A"} (${report.elapsedMs}ms)"
            )
        }
    }
}

// ─── BATCH SCANNER ─────────────────────────────────────────────────────────────

data class BatchRowResult(
    val rawInput: String,
    val normalizedE164: String,
    val countryIso: String,
    val carrier: String,
    val riskScore: Int,
    val status: String
)

data class BatchScanUiState(
    val inputLines: String = "",
    val defaultCountryCode: String = "+92",
    val isRunning: Boolean = false,
    val progress: Float = 0f,
    val results: List<BatchRowResult> = emptyList(),
    val statusLine: String = ""
)

@HiltViewModel
class BatchScanViewModel @Inject constructor(
    private val registryLoader: RegistryLoader,
    private val httpAdapter: GenericHttpAdapter,
    private val lookupRepository: LookupRepository,
    private val auditLogRepository: AuditLogRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(BatchScanUiState())
    val uiState: StateFlow<BatchScanUiState> = _uiState.asStateFlow()

    fun onInputChanged(value: String) {
        _uiState.value = _uiState.value.copy(inputLines = value)
    }

    fun onDefaultCountryChanged(dialCode: String) {
        _uiState.value = _uiState.value.copy(defaultCountryCode = dialCode)
    }

    fun appendImportedText(content: String) {
        val current = _uiState.value.inputLines.trim()
        val combined = if (current.isBlank()) content.trim() else "$current\n${content.trim()}"
        _uiState.value = _uiState.value.copy(
            inputLines = combined,
            statusLine = "> IMPORTED ${content.lines().count { it.isNotBlank() }} LINES"
        )
    }

    fun runBatch() {
        val lines = _uiState.value.inputLines
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(25)

        if (lines.isEmpty()) {
            _uiState.value = _uiState.value.copy(statusLine = "> ERR: BUFFER EMPTY — PASTE NUMBERS OR IMPORT .TXT")
            return
        }

        val defaultDial = _uiState.value.defaultCountryCode
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isRunning = true,
                progress = 0.05f,
                results = emptyList(),
                statusLine = "> SCANNING ${lines.size} TARGET(S)..."
            )
            val rows = registryLoader.getRows().ifEmpty { registryLoader.reload() }
            val hlrRow = rows.firstOrNull { it.spec?.platform == PlatformType.CARRIER_HLR }
            val semaphore = Semaphore(4)
            var doneCount = 0

            val results = coroutineScope {
                lines.map { raw ->
                    async {
                        semaphore.withPermit {
                            val norm = PhoneNormalizer.normalize(raw, defaultDial)
                            val rowResult = norm.fold(
                                onSuccess = { phone ->
                                    val hlrOutcome = hlrRow?.spec?.let {
                                        httpAdapter.execute(
                                            it,
                                            mapOf("e164" to phone.e164, "e164_no_plus" to phone.e164NoPlus)
                                        )
                                    }
                                    val exact = hlrOutcome?.status == AdapterStatus.FOUND
                                    val carrier = hlrOutcome?.profile?.name?.ifBlank { phone.approxCarrier } ?: phone.approxCarrier
                                    val lineType = hlrOutcome?.profile?.extra?.get("line_type")?.ifBlank { "MOBILE" } ?: "MOBILE"
                                    val entity = LookupEntity(
                                        e164 = phone.e164,
                                        countryIso = phone.countryIso,
                                        carrier = carrier,
                                        circle = hlrOutcome?.profile?.region?.ifBlank { phone.approxCircle } ?: phone.approxCircle,
                                        lineType = lineType,
                                        ported = false,
                                        roaming = false,
                                        latitude = phone.approxLat,
                                        longitude = phone.approxLon,
                                        confidence = if (exact) 0.9f else 0.45f,
                                        isExact = exact,
                                        footprintScore = 0,
                                        summaryName = "",
                                        sourceLabel = if (exact) "HLR" else "PREFIX_DB"
                                    )
                                    lookupRepository.saveLookup(entity)
                                    val risk = RiskAnalyzer.evaluate(entity)
                                    BatchRowResult(
                                        rawInput = raw,
                                        normalizedE164 = phone.e164,
                                        countryIso = phone.countryIso,
                                        carrier = carrier,
                                        riskScore = risk.score,
                                        status = if (exact) "FOUND" else "READY"
                                    )
                                },
                                onFailure = {
                                    BatchRowResult(
                                        rawInput = raw,
                                        normalizedE164 = raw,
                                        countryIso = "--",
                                        carrier = "MALFORMED E.164",
                                        riskScore = 0,
                                        status = "INVALID"
                                    )
                                }
                            )
                            doneCount++
                            _uiState.value = _uiState.value.copy(
                                progress = (doneCount.toFloat() / lines.size.toFloat()).coerceIn(0.05f, 1f)
                            )
                            rowResult
                        }
                    }
                }.awaitAll()
            }

            auditLogRepository.log(
                level = "OK",
                module = "BATCH_SCAN",
                target = "${lines.size} NUMBERS",
                adapterId = "batch_scanner",
                status = "READY",
                message = "Completed batch scan: ${results.count { it.status != "INVALID" }} valid, ${results.count { it.status == "INVALID" }} invalid"
            )

            _uiState.value = _uiState.value.copy(
                isRunning = false,
                progress = 1f,
                results = results,
                statusLine = "> BATCH COMPLETE: ${results.count { it.status != "INVALID" }}/${lines.size} RESOLVED"
            )
        }
    }
}

// ─── CLI CONSOLE SHELL ─────────────────────────────────────────────────────────

enum class CliLineTone { NORMAL, PRIMARY, INFO, WARN, DANGER }

data class CliLine(
    val id: Long,
    val text: String,
    val tone: CliLineTone = CliLineTone.NORMAL
)

data class CliConsoleUiState(
    val input: String = "",
    val isExecuting: Boolean = false,
    val lines: List<CliLine> = emptyList()
)

@HiltViewModel
class CliConsoleViewModel @Inject constructor(
    private val registryLoader: RegistryLoader,
    private val httpAdapter: GenericHttpAdapter,
    private val lookupRepository: LookupRepository,
    private val netReconEngine: NetReconEngine,
    private val emailOsintEngine: net.tracenet.app.domain.EmailOsintEngine,
    private val handleOsintEngine: net.tracenet.app.domain.HandleOsintEngine,
    private val subdomainArchiveEngine: net.tracenet.app.domain.SubdomainArchiveEngine,
    private val lookalikeDomainEngine: net.tracenet.app.domain.LookalikeDomainEngine,
    private val whatsAppOsintEngine: net.tracenet.app.domain.WhatsAppOsintEngine,
    private val auditLogRepository: AuditLogRepository
) : ViewModel() {

    private var seq = 0L
    private fun nextId(): Long = ++seq

    private val _uiState = MutableStateFlow(
        CliConsoleUiState(
            lines = listOf(
                CliLine(nextId(), "TRACENET INTERACTIVE SHELL v2.1 // TYPE 'help'", CliLineTone.PRIMARY),
                CliLine(nextId(), "READY: scan | geoip | dns | ptr | lookalike | email | sub | user | hash | b64enc | urlenc", CliLineTone.INFO)
            )
        )
    )
    val uiState: StateFlow<CliConsoleUiState> = _uiState.asStateFlow()

    fun onInputChanged(value: String) {
        _uiState.value = _uiState.value.copy(input = value)
    }

    fun applyQuickCommand(cmd: String) {
        _uiState.value = _uiState.value.copy(input = cmd)
    }

    private fun append(text: String, tone: CliLineTone = CliLineTone.NORMAL) {
        _uiState.value = _uiState.value.copy(
            lines = (_uiState.value.lines + CliLine(nextId(), text, tone)).takeLast(200)
        )
    }

    fun executeCommand(rawCmd: String? = null) {
        val cmdLine = (rawCmd ?: _uiState.value.input).trim()
        if (cmdLine.isBlank()) return
        _uiState.value = _uiState.value.copy(input = "")
        append("tracenet > $cmdLine", CliLineTone.PRIMARY)

        val parts = cmdLine.split(Regex("\\s+"))
        val op = parts.first().lowercase()
        val arg = parts.drop(1).joinToString(" ").trim()

        if (op == "clear") {
            _uiState.value = _uiState.value.copy(
                lines = listOf(CliLine(nextId(), "> BUFFER CLEARED", CliLineTone.INFO))
            )
            return
        }

        if (op == "help") {
            append("  scan <phone>    - Normalize E.164, infer carrier & risk index", CliLineTone.INFO)
            append("  geoip <ip>      - Live GeoIP + ASN lookup via active adapter", CliLineTone.INFO)
            append("  dns <domain>    - Live DNS-over-HTTPS query (A/AAAA/MX/TXT/NS)", CliLineTone.INFO)
            append("  ptr <ipv4>      - Reverse DNS PTR lookup via DoH", CliLineTone.INFO)
            append("  lookalike <dom> - Generate typosquat/lookalike domain variants", CliLineTone.INFO)
            append("  waosint <phone> - WhatsApp-OSINT (RapidAPI + keyless wa.me)", CliLineTone.INFO)
            append("  email <addr>    - MX / SPF / DMARC & Gravatar public OSINT", CliLineTone.INFO)
            append("  sub <domain>    - Passive CT subdomains (crt.sh) & Wayback", CliLineTone.INFO)
            append("  user <handle>   - Public handle lookup (GitHub/HN/GitLab/...)", CliLineTone.INFO)
            append("  hash <text>     - Offline MD5 / SHA-1 / SHA-256 generator", CliLineTone.INFO)
            append("  defang <url|ip> - Safe defang for sharing IOC indicators", CliLineTone.INFO)
            append("  ioc <text>      - Extract IPs, URLs, emails, hashes & CVEs", CliLineTone.INFO)
            append("  b64enc <text>   - Offline Base64 encode", CliLineTone.INFO)
            append("  b64dec <b64>    - Offline Base64 decode", CliLineTone.INFO)
            append("  urlenc <text>   - Offline URL encode", CliLineTone.INFO)
            append("  urldec <text>   - Offline URL decode", CliLineTone.INFO)
            append("  cnic <13digits> - Validate Pakistan CNIC checksum & province", CliLineTone.INFO)
            append("  registry        - List adapter counts (READY / NO_KEY)", CliLineTone.INFO)
            append("  history         - Show latest 5 lookups from SQLCipher DB", CliLineTone.INFO)
            append("  clear           - Clear console output", CliLineTone.INFO)
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isExecuting = true)
            when (op) {
                "scan" -> {
                    if (arg.isBlank()) {
                        append("> ERR: USAGE: scan +923001234567", CliLineTone.DANGER)
                    } else {
                        PhoneNormalizer.normalize(arg, "+92").fold(
                            onSuccess = { p ->
                                val entity = LookupEntity(
                                    e164 = p.e164,
                                    countryIso = p.countryIso,
                                    carrier = p.approxCarrier,
                                    circle = p.approxCircle,
                                    lineType = "MOBILE",
                                    ported = false,
                                    roaming = false,
                                    latitude = p.approxLat,
                                    longitude = p.approxLon,
                                    confidence = 0.55f,
                                    isExact = false,
                                    footprintScore = 0,
                                    summaryName = "",
                                    sourceLabel = "CLI"
                                )
                                val risk = RiskAnalyzer.evaluate(entity)
                                append("  E164     : ${p.e164} (${p.countryName})", CliLineTone.PRIMARY)
                                append("  CARRIER  : ${p.approxCarrier} // ${p.approxCircle}")
                                append("  RISK     : ${risk.score}/100 [${risk.level.name}]", CliLineTone.WARN)
                            },
                            onFailure = { err ->
                                append("> ERR: ${err.message}", CliLineTone.DANGER)
                            }
                        )
                    }
                }

                "geoip" -> {
                    val ip = arg.ifBlank { "1.1.1.1" }
                    val rows = registryLoader.getRows().ifEmpty { registryLoader.reload() }
                    val geoRow = rows.firstOrNull {
                        it.spec?.platform == PlatformType.GEOIP && it.status == RegistryRowStatus.READY
                    }
                    if (geoRow?.spec == null) {
                        append("> ERR: NO READY GEOIP ADAPTER", CliLineTone.WARN)
                    } else {
                        val outcome = httpAdapter.execute(geoRow.spec, mapOf("ip" to ip))
                        val p = outcome.profile
                        append("  STATUS   : ${outcome.status.name} (${geoRow.id})", CliLineTone.INFO)
                        if (p != null) {
                            append("  CITY     : ${p.city}, ${p.region} ${p.extra["country"].orEmpty()}", CliLineTone.PRIMARY)
                            append("  ASN/ORG  : ${p.extra["asn"].orEmpty()} // ${p.extra["org"].orEmpty()}")
                            append("  LAT/LON  : ${p.extra["lat"].orEmpty()}, ${p.extra["lon"].orEmpty()}")
                        } else if (!outcome.errorMessage.isNullOrBlank()) {
                            append("> ERR: ${outcome.errorMessage}", CliLineTone.DANGER)
                        }
                    }
                }

                "dns" -> {
                    if (arg.isBlank()) {
                        append("> ERR: USAGE: dns example.com", CliLineTone.DANGER)
                    } else {
                        val recs = netReconEngine.queryDnsOnly(arg)
                        if (recs.isEmpty()) {
                            append("> NO DNS RECORDS FOUND OR OFFLINE", CliLineTone.WARN)
                        } else {
                            recs.take(12).forEach { r ->
                                append("  [${r.type}] ${r.data} (TTL=${r.ttl})", CliLineTone.PRIMARY)
                            }
                        }
                    }
                }

                "ptr" -> {
                    if (arg.isBlank()) {
                        append("> ERR: USAGE: ptr 8.8.8.8", CliLineTone.DANGER)
                    } else {
                        val arpa = net.tracenet.app.domain.SecurityHeaderGrader.reverseIpv4ForPtr(arg)
                        if (arpa == null) {
                            append("> ERR: INVALID IPV4 ADDRESS", CliLineTone.DANGER)
                        } else {
                            append("  QUERY    : $arpa", CliLineTone.INFO)
                            val ptrs = netReconEngine.queryPtr(arg)
                            if (ptrs.isEmpty()) {
                                append("> NO PTR RECORD FOUND OR OFFLINE", CliLineTone.WARN)
                            } else {
                                ptrs.forEach { host ->
                                    append("  [PTR] $host", CliLineTone.PRIMARY)
                                }
                            }
                        }
                    }
                }

                "lookalike" -> {
                    if (arg.isBlank()) {
                        append("> ERR: USAGE: lookalike github.com", CliLineTone.DANGER)
                    } else {
                        val variants = lookalikeDomainEngine.generateVariants(arg, limit = 12)
                        if (variants.isEmpty()) {
                            append("> ERR: ENTER A VALID DOMAIN", CliLineTone.DANGER)
                        } else {
                            append("  VARIANTS : ${variants.size} GENERATED", CliLineTone.INFO)
                            variants.forEach { v ->
                                append("  [${v.technique}] ${v.domain}", CliLineTone.PRIMARY)
                            }
                        }
                    }
                }

                "waosint" -> {
                    if (arg.isBlank()) {
                        append("> ERR: USAGE: waosint +923001234567", CliLineTone.DANGER)
                    } else {
                        val rep = whatsAppOsintEngine.inspect(arg)
                        if (rep.error != null) {
                            append("> ERR: ${rep.error}", CliLineTone.DANGER)
                        } else {
                            append("  MODE     : ${rep.apiMode}", CliLineTone.INFO)
                            append("  TARGET   : ${rep.e164} (${rep.countryIso}) // ${rep.approxCarrier}", CliLineTone.PRIMARY)
                            append("  WA.ME    : ${rep.waMeUrl}", CliLineTone.INFO)
                            rep.endpoints.forEach { ep ->
                                append("  [${ep.status}] ${ep.label}: ${ep.summary}")
                            }
                        }
                    }
                }

                "email" -> {
                    if (arg.isBlank()) {
                        append("> ERR: USAGE: email user@example.com", CliLineTone.DANGER)
                    } else {
                        val report = emailOsintEngine.inspect(arg)
                        if (report.error != null) {
                            append(report.error, CliLineTone.DANGER)
                        } else {
                            append("  PROVIDER : ${report.providerType}", CliLineTone.INFO)
                            append("  AUTH     : ${report.authGrade} (MX=${report.mxRecords.size})", CliLineTone.PRIMARY)
                            if (report.spfRecord.isNotBlank()) append("  SPF      : ${report.spfRecord.take(80)}")
                            if (report.dmarcRecord.isNotBlank()) append("  DMARC    : ${report.dmarcRecord.take(80)}")
                            append(
                                "  GRAVATAR : ${if (report.gravatarFound) "FOUND (${report.gravatarName})" else "NOT_FOUND"}",
                                if (report.gravatarFound) CliLineTone.PRIMARY else CliLineTone.NORMAL
                            )
                        }
                    }
                }

                "sub" -> {
                    if (arg.isBlank()) {
                        append("> ERR: USAGE: sub example.com", CliLineTone.DANGER)
                    } else {
                        val report = subdomainArchiveEngine.discover(arg)
                        if (report.error != null) {
                            append(report.error, CliLineTone.DANGER)
                        } else {
                            append("  CT HOSTS : ${report.subdomains.size} FOUND", CliLineTone.INFO)
                            report.subdomains.take(12).forEach { host ->
                                append("  - $host", CliLineTone.PRIMARY)
                            }
                            if (report.waybackAvailable) {
                                append("  WAYBACK  : ${report.waybackTimestamp} -> ${report.waybackUrl}", CliLineTone.INFO)
                            }
                        }
                    }
                }

                "user" -> {
                    if (arg.isBlank()) {
                        append("> ERR: USAGE: user octocat", CliLineTone.DANGER)
                    } else {
                        val results = handleOsintEngine.search(arg)
                        if (results.isEmpty()) {
                            append("> ERR: INVALID HANDLE", CliLineTone.DANGER)
                        } else {
                            results.forEach { r ->
                                val tone = when (r.status) {
                                    "FOUND" -> CliLineTone.PRIMARY
                                    "BLOCKED" -> CliLineTone.WARN
                                    else -> CliLineTone.NORMAL
                                }
                                append("  [${r.status}] ${r.platform}: ${r.displayName.ifBlank { r.profileUrl }}", tone)
                            }
                        }
                    }
                }

                "hash" -> {
                    if (arg.isBlank()) {
                        append("> ERR: USAGE: hash <text>", CliLineTone.DANGER)
                    } else {
                        val h = net.tracenet.app.domain.IocToolkit.computeHashes(arg)
                        append("  MD5      : ${h.md5}", CliLineTone.PRIMARY)
                        append("  SHA-1    : ${h.sha1}", CliLineTone.INFO)
                        append("  SHA-256  : ${h.sha256}", CliLineTone.PRIMARY)
                    }
                }

                "defang" -> {
                    if (arg.isBlank()) {
                        append("> ERR: USAGE: defang https://example.com", CliLineTone.DANGER)
                    } else {
                        append("  > ${net.tracenet.app.domain.IocToolkit.defang(arg)}", CliLineTone.PRIMARY)
                    }
                }

                "ioc" -> {
                    if (arg.isBlank()) {
                        append("> ERR: USAGE: ioc <raw log text>", CliLineTone.DANGER)
                    } else {
                        val ex = net.tracenet.app.domain.IocToolkit.extractIocs(arg)
                        append("  EXTRACTED: ${ex.totalCount} IOC(S)", CliLineTone.INFO)
                        if (ex.ipv4s.isNotEmpty()) append("  IPS      : ${ex.ipv4s.joinToString()}", CliLineTone.PRIMARY)
                        if (ex.emails.isNotEmpty()) append("  EMAILS   : ${ex.emails.joinToString()}", CliLineTone.PRIMARY)
                        if (ex.urls.isNotEmpty()) append("  URLS     : ${ex.urls.joinToString()}", CliLineTone.WARN)
                        if (ex.hashes.isNotEmpty()) append("  HASHES   : ${ex.hashes.joinToString()}", CliLineTone.PRIMARY)
                        if (ex.cves.isNotEmpty()) append("  CVES     : ${ex.cves.joinToString()}", CliLineTone.DANGER)
                        if (ex.domains.isNotEmpty()) append("  DOMAINS  : ${ex.domains.joinToString()}")
                    }
                }

                "b64enc" -> {
                    if (arg.isBlank()) append("> ERR: USAGE: b64enc <text>", CliLineTone.DANGER)
                    else append("  > ${net.tracenet.app.domain.IocToolkit.encodeBase64(arg)}", CliLineTone.PRIMARY)
                }

                "b64dec" -> {
                    if (arg.isBlank()) append("> ERR: USAGE: b64dec <base64>", CliLineTone.DANGER)
                    else append("  > ${net.tracenet.app.domain.IocToolkit.decodeBase64(arg)}", CliLineTone.PRIMARY)
                }

                "urlenc" -> {
                    if (arg.isBlank()) append("> ERR: USAGE: urlenc <text>", CliLineTone.DANGER)
                    else append("  > ${net.tracenet.app.domain.IocToolkit.encodeUrl(arg)}", CliLineTone.PRIMARY)
                }

                "urldec" -> {
                    if (arg.isBlank()) append("> ERR: USAGE: urldec <text>", CliLineTone.DANGER)
                    else append("  > ${net.tracenet.app.domain.IocToolkit.decodeUrl(arg)}", CliLineTone.PRIMARY)
                }

                "cnic" -> {
                    if (arg.isBlank()) {
                        append("> ERR: USAGE: cnic 35202-1234567-1", CliLineTone.DANGER)
                    } else {
                        val v = CnicValidator.validate(arg)
                        if (v.isValid) {
                            append("  CNIC     : ${v.formatted} [VALID]", CliLineTone.PRIMARY)
                            append("  PROVINCE : ${v.province} // GENDER: ${v.genderHint}")
                        } else {
                            append("> ERR: ${v.errorReason}", CliLineTone.DANGER)
                        }
                    }
                }

                "registry" -> {
                    val rows = registryLoader.getRows().ifEmpty { registryLoader.reload() }
                    val ready = rows.count { it.status == RegistryRowStatus.READY }
                    val noKey = rows.count { it.status == RegistryRowStatus.NO_KEY }
                    append("  TOTAL=${rows.size} // READY=$ready // NO_KEY=$noKey", CliLineTone.INFO)
                    rows.take(10).forEach { r ->
                        append("  - ${r.id} [${r.status.name}]", if (r.status == RegistryRowStatus.READY) CliLineTone.PRIMARY else CliLineTone.NORMAL)
                    }
                }

                "history" -> {
                    val list = lookupRepository.history.first().take(5)
                    if (list.isEmpty()) {
                        append("  > BUFFER EMPTY", CliLineTone.WARN)
                    } else {
                        list.forEach { item ->
                            append("  > ${item.e164} | ${item.carrier} | FP:${item.footprintScore}", CliLineTone.PRIMARY)
                        }
                    }
                }

                else -> {
                    append("> UNKNOWN COMMAND '$op' — TYPE 'help'", CliLineTone.DANGER)
                }
            }

            auditLogRepository.log(
                level = "INFO",
                module = "CLI_SHELL",
                target = cmdLine.take(40),
                adapterId = "cli_shell",
                status = "READY",
                message = "Executed CLI command: $cmdLine"
            )
            _uiState.value = _uiState.value.copy(isExecuting = false)
        }
    }
}
