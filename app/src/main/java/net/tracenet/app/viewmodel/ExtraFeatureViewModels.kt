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
    private val auditLogRepository: AuditLogRepository
) : ViewModel() {

    private var seq = 0L
    private fun nextId(): Long = ++seq

    private val _uiState = MutableStateFlow(
        CliConsoleUiState(
            lines = listOf(
                CliLine(nextId(), "TRACENET INTERACTIVE SHELL v1.0 // TYPE 'help'", CliLineTone.PRIMARY),
                CliLine(nextId(), "READY: scan | geoip | dns | cnic | registry | history | clear", CliLineTone.INFO)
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
        append("root@tracenet:~$ $cmdLine", CliLineTone.PRIMARY)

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
            append("  cnic <13digits> - Validate Pakistan CNIC checksum & province", CliLineTone.INFO)
            append("  registry        - List adapter counts (READY / NO_KEY / DISABLED)", CliLineTone.INFO)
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
