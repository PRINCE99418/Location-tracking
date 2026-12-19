package net.tracenet.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import net.tracenet.app.data.datastore.EncryptedSessionStore
import net.tracenet.app.data.db.FootprintEntity
import net.tracenet.app.data.db.LookupEntity
import net.tracenet.app.data.db.WaProfileEntity
import net.tracenet.app.data.repo.AuditLogRepository
import net.tracenet.app.data.repo.LookupRepository
import net.tracenet.app.domain.CountryDialOption
import net.tracenet.app.domain.FootprintScoreResult
import net.tracenet.app.domain.FootprintScorer
import net.tracenet.app.domain.NormalizedPhone
import net.tracenet.app.domain.PhoneNormalizer
import net.tracenet.app.domain.WhatsAppOsintEngine
import net.tracenet.app.network.NetworkMonitor
import net.tracenet.app.registry.AdapterOutcome
import net.tracenet.app.registry.AdapterStatus
import net.tracenet.app.registry.GenericHttpAdapter
import net.tracenet.app.registry.PlatformType
import net.tracenet.app.registry.RegistryLoader
import net.tracenet.app.registry.RegistryRowStatus
import javax.inject.Inject

data class ScanUiState(
    val phoneInput: String = "",
    val selectedCountry: CountryDialOption = PhoneNormalizer.supportedCountries.first(),
    val errorMessage: String? = null,
    val isOffline: Boolean = false,
    val recentLookups: List<LookupEntity> = emptyList(),
    val consentAccepted: Boolean = true
)

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val lookupRepository: LookupRepository,
    private val auditLogRepository: AuditLogRepository,
    private val sessionStore: EncryptedSessionStore,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    private val _phoneInput = MutableStateFlow("")
    private val _selectedCountry = MutableStateFlow(PhoneNormalizer.supportedCountries.first())
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _isOffline = MutableStateFlow(!networkMonitor.isOnline())

    val uiState: StateFlow<ScanUiState> = combine(
        _phoneInput,
        _selectedCountry,
        _errorMessage,
        lookupRepository.history,
        sessionStore.consentAccepted
    ) { input, country, err, history, consent ->
        ScanUiState(
            phoneInput = input,
            selectedCountry = country,
            errorMessage = err,
            isOffline = !networkMonitor.isOnline(),
            recentLookups = history.take(6),
            consentAccepted = consent
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScanUiState())

    fun onPhoneChanged(value: String) {
        _phoneInput.value = value
        _errorMessage.value = null
    }

    fun onCountrySelected(country: CountryDialOption) {
        _selectedCountry.value = country
        _errorMessage.value = null
    }

    fun refreshConnectivity() {
        _isOffline.value = !networkMonitor.isOnline()
    }

    fun validateAndPrepare(): NormalizedPhone? {
        val result = PhoneNormalizer.normalize(_phoneInput.value, _selectedCountry.value.dialCode)
        return result.fold(
            onSuccess = { normalized ->
                _errorMessage.value = null
                viewModelScope.launch {
                    sessionStore.incrementQuota()
                    auditLogRepository.log(
                        level = "INFO",
                        module = "SCAN",
                        target = normalized.e164,
                        adapterId = "phone_normalizer",
                        status = "READY",
                        message = "Target normalized -> ${normalized.e164} (${normalized.countryIso})"
                    )
                }
                normalized
            },
            onFailure = { err ->
                _errorMessage.value = err.message ?: "Malformed E.164"
                viewModelScope.launch {
                    auditLogRepository.log(
                        level = "WARN",
                        module = "SCAN",
                        target = _phoneInput.value,
                        adapterId = "phone_normalizer",
                        status = "INVALID",
                        message = "Rejected malformed input: ${err.message}"
                    )
                }
                null
            }
        )
    }
}

data class PipelineUiState(
    val targetE164: String = "",
    val progress: Float = 0f,
    val isRunning: Boolean = false,
    val isComplete: Boolean = false,
    val logs: List<String> = emptyList(),
    val errorBanner: String? = null
)

@HiltViewModel
class PipelineViewModel @Inject constructor(
    private val registryLoader: RegistryLoader,
    private val httpAdapter: GenericHttpAdapter,
    private val whatsAppOsintEngine: WhatsAppOsintEngine,
    private val lookupRepository: LookupRepository,
    private val auditLogRepository: AuditLogRepository
) : ViewModel() {

    private val _state = MutableStateFlow(PipelineUiState())
    val state: StateFlow<PipelineUiState> = _state.asStateFlow()

    private var pipelineJob: Job? = null

    fun startPipeline(rawE164: String, defaultCountryCode: String = "+92") {
        pipelineJob?.cancel()
        val normalized = PhoneNormalizer.normalize(rawE164, defaultCountryCode).getOrElse {
            _state.value = PipelineUiState(
                targetE164 = rawE164,
                isRunning = false,
                errorBanner = "> ERR: ${it.message}"
            )
            return
        }

        _state.value = PipelineUiState(
            targetE164 = normalized.e164,
            progress = 0.04f,
            isRunning = true,
            logs = listOf(
                "> TARGET: ${normalized.e164} (${normalized.countryName})",
                "> LOADING REGISTRY ADAPTERS..."
            )
        )

        pipelineJob = viewModelScope.launch {
            try {
                val rows = registryLoader.getRows().ifEmpty { registryLoader.reload() }
                val vars = mapOf(
                    "e164" to normalized.e164,
                    "e164_no_plus" to normalized.e164NoPlus
                )

                val hlrRow = rows.firstOrNull { it.spec?.platform == PlatformType.CARRIER_HLR }
                val geoRow = rows.firstOrNull { it.id == "geoip_ipwhois" && it.status == RegistryRowStatus.READY }
                val footprintRows = rows.filter { it.spec?.platform?.isFootprintPlatform == true }
                val readyFootprintRows = footprintRows.filter { it.spec != null && it.status == RegistryRowStatus.READY }
                val unconfiguredRows = footprintRows.filter { it.spec == null || it.status != RegistryRowStatus.READY }
                val totalSteps = 3 + readyFootprintRows.size.coerceAtLeast(1)
                var completedSteps = 0

                fun appendStep(line: String, inc: Boolean = true) {
                    if (inc) completedSteps++
                    val pct = (completedSteps.toFloat() / totalSteps.toFloat()).coerceIn(0.08f, 0.96f)
                    _state.value = _state.value.copy(
                        progress = pct,
                        logs = _state.value.logs + line
                    )
                }

                // M1: Carrier / HLR (live API if READY, otherwise real keyless local E.164 prefix DB)
                val hlrOutcome = if (hlrRow?.spec != null && hlrRow.status == RegistryRowStatus.READY) {
                    httpAdapter.execute(hlrRow.spec, vars)
                } else null
                if (hlrOutcome?.status == AdapterStatus.FOUND) {
                    appendStep("> [M1] carrier_hlr -> FOUND (${hlrOutcome.profile?.name.orEmpty()})")
                } else {
                    appendStep("> [M1] carrier_prefix_db -> READY (${normalized.approxCarrier} · ${normalized.countryName})")
                }

                val carrier = hlrOutcome?.profile?.name?.takeIf { it.isNotBlank() } ?: normalized.approxCarrier
                val circle = hlrOutcome?.profile?.region?.takeIf { it.isNotBlank() } ?: normalized.approxCircle
                val lineType = hlrOutcome?.profile?.extra?.get("line_type")?.takeIf { it.isNotBlank() } ?: "MOBILE"
                val ported = hlrOutcome?.profile?.extra?.get("ported")?.equals("true", true) ?: false
                val roaming = hlrOutcome?.profile?.extra?.get("roaming")?.equals("true", true) ?: false
                val hlrConfidence = if (hlrOutcome?.status == AdapterStatus.FOUND) {
                    hlrOutcome.profile?.confidence ?: 0.85f
                } else if (normalized.approxCarrier != "ITU-T E.164 ALLOC") {
                    0.65f
                } else {
                    0.45f
                }

                // M2: WhatsApp OSINT (live RapidAPI if key configured, otherwise verified wa.me deep-link)
                val waReport = whatsAppOsintEngine.inspect(normalized.e164, defaultCountryCode)
                val waFoundLive = waReport.apiMode == "LIVE_RAPIDAPI" &&
                    waReport.endpoints.any { it.status == "FOUND" }
                val waStatusLabel = when {
                    waFoundLive -> "FOUND"
                    waReport.apiMode == "LIVE_RAPIDAPI" -> "CHECKED"
                    else -> "LINK_READY"
                }
                appendStep(
                    if (waReport.apiMode == "LIVE_RAPIDAPI") {
                        "> [M2] whatsapp_osint -> $waStatusLabel (LIVE RAPIDAPI)"
                    } else {
                        "> [M2] whatsapp_direct -> LINK_READY (${waReport.waMeUrl})"
                    }
                )

                val waEntity = WaProfileEntity(
                    e164 = normalized.e164,
                    exists = waFoundLive,
                    displayName = if (waReport.isBusiness == true) "WhatsApp Business" else "",
                    about = waReport.aboutText,
                    photoUrl = "",
                    privacyRestricted = waReport.apiMode == "LIVE_RAPIDAPI" && !waFoundLive,
                    confidence = if (waFoundLive) 0.9f else 0.35f,
                    status = waStatusLabel,
                    fetchedAt = System.currentTimeMillis()
                )
                lookupRepository.saveWaProfile(waEntity)

                // M3a: Live Keyless Network Context (ipwho.is)
                val geoOutcome = geoRow?.spec?.let { httpAdapter.execute(it, mapOf("ip" to "")) }
                if (geoOutcome?.status == AdapterStatus.FOUND) {
                    val loc = listOf(geoOutcome.profile?.city, geoOutcome.profile?.region)
                        .filter { !it.isNullOrBlank() }
                        .joinToString(", ")
                        .ifBlank { geoOutcome.profile?.extra?.get("country").orEmpty() }
                    val org = geoOutcome.profile?.extra?.get("org").orEmpty().ifBlank {
                        geoOutcome.profile?.extra?.get("isp").orEmpty()
                    }
                    appendStep("> [M3] geoip_ipwhois -> FOUND ($loc ${if (org.isNotBlank()) "· $org" else ""})".trim())
                } else {
                    appendStep("> [M3] geoip_ipwhois -> SKIPPED (offline or unreachable)")
                }

                // M3b: Execute any user-configured READY footprint adapters
                val semaphore = Semaphore(4)
                val readyEntities = coroutineScope {
                    readyFootprintRows.map { row ->
                        async {
                            semaphore.withPermit {
                                val spec = row.spec!!
                                val outcome = httpAdapter.execute(spec, vars)
                                appendStep("> [M3] ${spec.id} -> ${outcome.status.name}")
                                val p = outcome.profile
                                FootprintEntity(
                                    e164 = normalized.e164,
                                    adapterId = spec.id,
                                    platform = spec.platform.name.lowercase(),
                                    status = outcome.status.name,
                                    displayValue = p?.name?.ifBlank { p.username }.orEmpty(),
                                    username = p?.username.orEmpty(),
                                    photoUrl = p?.photoUrl.orEmpty(),
                                    city = p?.city.orEmpty(),
                                    region = p?.region.orEmpty(),
                                    confidence = p?.confidence ?: 0f,
                                    sourceNotes = spec.notes,
                                    rawJson = outcome.rawJson.take(1024),
                                    fetchedAt = System.currentTimeMillis()
                                )
                            }
                        }
                    }.awaitAll()
                }

                val localEntities = listOfNotNull(
                    FootprintEntity(
                        e164 = normalized.e164,
                        adapterId = "carrier_prefix_db",
                        platform = "carrier_hlr",
                        status = if (hlrOutcome?.status == AdapterStatus.FOUND) "FOUND" else "READY",
                        displayValue = carrier,
                        username = normalized.countryIso,
                        photoUrl = "",
                        city = normalized.countryName,
                        region = circle,
                        confidence = hlrConfidence,
                        sourceNotes = "Local ITU-T / national operator prefix database",
                        rawJson = "",
                        fetchedAt = System.currentTimeMillis()
                    ),
                    geoOutcome?.takeIf { it.status == AdapterStatus.FOUND }?.let { g ->
                        FootprintEntity(
                            e164 = normalized.e164,
                            adapterId = "geoip_ipwhois",
                            platform = "geoip",
                            status = "FOUND",
                            displayValue = g.profile?.extra?.get("org").orEmpty().ifBlank { g.profile?.extra?.get("isp").orEmpty() },
                            username = g.profile?.extra?.get("asn").orEmpty(),
                            photoUrl = "",
                            city = g.profile?.city.orEmpty(),
                            region = g.profile?.region.orEmpty(),
                            confidence = 0.85f,
                            sourceNotes = "Live keyless network context (ipwho.is)",
                            rawJson = g.rawJson.take(1024),
                            fetchedAt = System.currentTimeMillis()
                        )
                    }
                )

                val skippedEntities = unconfiguredRows.map { row ->
                    FootprintEntity(
                        e164 = normalized.e164,
                        adapterId = row.id,
                        platform = row.platformName,
                        status = row.status.name,
                        displayValue = "",
                        username = "",
                        photoUrl = "",
                        city = "",
                        region = "",
                        confidence = 0f,
                        sourceNotes = row.notes,
                        rawJson = "",
                        fetchedAt = System.currentTimeMillis()
                    )
                }

                if (unconfiguredRows.isNotEmpty()) {
                    appendStep(
                        "> [OPT] ${unconfiguredRows.size} optional API adapter(s) awaiting user key (not queried)",
                        inc = false
                    )
                    appendStep(
                        "> [TIP] Tap CONFIGURE KEYS to add HLR_API_KEY / RAPIDAPI_WA_KEY",
                        inc = false
                    )
                }

                val footprintEntities = localEntities + readyEntities + skippedEntities
                lookupRepository.saveFootprint(footprintEntities)

                val scoredItems = readyEntities + listOfNotNull(
                    if (waFoundLive) FootprintEntity(
                        e164 = normalized.e164,
                        adapterId = "whatsapp_osint",
                        platform = "whatsapp",
                        status = "FOUND",
                        displayValue = waEntity.displayName,
                        username = "",
                        photoUrl = "",
                        city = "",
                        region = "",
                        confidence = 0.9f,
                        sourceNotes = "RapidAPI WhatsApp-OSINT",
                        rawJson = "",
                        fetchedAt = System.currentTimeMillis()
                    ) else null
                )
                val score = FootprintScorer.compute(scoredItems)
                val summaryName = waEntity.displayName.ifBlank {
                    readyEntities.firstOrNull { it.displayValue.isNotBlank() }?.displayValue.orEmpty()
                }
                val doneLine = if (scoredItems.isEmpty()) {
                    "> DONE // LOCAL TELEMETRY READY ($carrier · ${normalized.countryIso})"
                } else {
                    "> DONE // SCORE=${score.score}/100 (${score.verdict})"
                }

                lookupRepository.saveLookup(
                    LookupEntity(
                        e164 = normalized.e164,
                        countryIso = normalized.countryIso,
                        carrier = carrier,
                        circle = circle,
                        lineType = lineType,
                        ported = ported,
                        roaming = roaming,
                        latitude = normalized.approxLat,
                        longitude = normalized.approxLon,
                        confidence = hlrConfidence,
                        isExact = hlrOutcome?.status == AdapterStatus.FOUND,
                        footprintScore = score.score,
                        summaryName = summaryName,
                        sourceLabel = if (hlrOutcome?.status == AdapterStatus.FOUND) "HLR" else "LOCAL_DB"
                    )
                )

                auditLogRepository.log(
                    level = "OK",
                    module = "PIPELINE",
                    target = normalized.e164,
                    adapterId = "batch_engine",
                    status = "READY",
                    message = "Pipeline finished: carrier=$carrier, wa=$waStatusLabel, footprint_score=${score.score}"
                )

                _state.value = _state.value.copy(
                    progress = 1f,
                    isRunning = false,
                    isComplete = true,
                    logs = _state.value.logs + doneLine
                )
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(
                    isRunning = false,
                    logs = _state.value.logs + "> ABORTED BY OPERATOR"
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isRunning = false,
                    errorBanner = "> ERR: ${e.message ?: "Pipeline failure"}"
                )
            }
        }
    }

    fun abort() {
        pipelineJob?.cancel()
    }
}

data class ResultUiState(
    val lookup: LookupEntity? = null,
    val waProfile: WaProfileEntity? = null,
    val footprints: List<FootprintEntity> = emptyList(),
    val risk: net.tracenet.app.domain.RiskAssessment = net.tracenet.app.domain.RiskAnalyzer.evaluate(null),
    val isOffline: Boolean = false
)

@HiltViewModel
class ResultViewModel @Inject constructor(
    private val lookupRepository: LookupRepository,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    private val _selectedE164 = MutableStateFlow<String?>(null)

    fun selectNumber(e164: String?) {
        _selectedE164.value = e164
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<ResultUiState> = combine(
        _selectedE164,
        lookupRepository.history
    ) { target, history ->
        if (!target.isNullOrBlank()) {
            history.firstOrNull { it.e164 == target } ?: history.firstOrNull()
        } else {
            history.firstOrNull()
        }
    }.flatMapLatest { lookup ->
        if (lookup == null) {
            flowOf(ResultUiState(isOffline = !networkMonitor.isOnline()))
        } else {
            combine(
                lookupRepository.observeWaProfile(lookup.e164),
                lookupRepository.observeFootprint(lookup.e164)
            ) { wa, footprints ->
                ResultUiState(
                    lookup = lookup,
                    waProfile = wa,
                    footprints = footprints,
                    risk = net.tracenet.app.domain.RiskAnalyzer.evaluate(lookup, footprints),
                    isOffline = !networkMonitor.isOnline()
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ResultUiState())
}

data class FootprintUiState(
    val targetE164: String = "",
    val rows: List<FootprintEntity> = emptyList(),
    val score: FootprintScoreResult = FootprintScoreResult(0, 0, 0, 0f, "NO TELEMETRY"),
    val isRerunning: Boolean = false,
    val selectedAttribution: FootprintEntity? = null,
    val isOffline: Boolean = false
)

@HiltViewModel
class FootprintViewModel @Inject constructor(
    private val lookupRepository: LookupRepository,
    private val registryLoader: RegistryLoader,
    private val httpAdapter: GenericHttpAdapter,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    private val _targetE164 = MutableStateFlow("")
    private val _isRerunning = MutableStateFlow(false)
    private val _selectedAttribution = MutableStateFlow<FootprintEntity?>(null)

    fun setTarget(e164: String) {
        if (e164.isNotBlank()) _targetE164.value = e164
    }

    fun selectAttribution(item: FootprintEntity?) {
        _selectedAttribution.value = item
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<FootprintUiState> = combine(
        _targetE164,
        lookupRepository.latestLookup
    ) { explicit, latest ->
        explicit.ifBlank { latest?.e164.orEmpty() }
    }.flatMapLatest { e164 ->
        if (e164.isBlank()) {
            flowOf(FootprintUiState(isOffline = !networkMonitor.isOnline()))
        } else {
            combine(
                lookupRepository.observeFootprint(e164),
                _isRerunning,
                _selectedAttribution
            ) { rows, rerunning, attr ->
                FootprintUiState(
                    targetE164 = e164,
                    rows = rows,
                    score = FootprintScorer.compute(rows),
                    isRerunning = rerunning,
                    selectedAttribution = attr,
                    isOffline = !networkMonitor.isOnline()
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FootprintUiState())

    fun batchRerun() {
        val e164 = uiState.value.targetE164
        if (e164.isBlank() || _isRerunning.value) return
        viewModelScope.launch {
            _isRerunning.value = true
            runCatching {
                val rows = registryLoader.getRows().ifEmpty { registryLoader.reload() }
                    .filter { it.spec?.platform?.isFootprintPlatform == true }
                val vars = mapOf("e164" to e164, "e164_no_plus" to e164.removePrefix("+"))
                val semaphore = Semaphore(4)
                val updated = coroutineScope {
                    rows.map { row ->
                        async {
                            semaphore.withPermit {
                                val spec = row.spec
                                val outcome: AdapterOutcome? = if (spec != null && row.status == RegistryRowStatus.READY) {
                                    httpAdapter.execute(spec, vars, forceRefresh = true)
                                } else null
                                val p = outcome?.profile
                                FootprintEntity(
                                    e164 = e164,
                                    adapterId = row.id,
                                    platform = row.platformName,
                                    status = outcome?.status?.name ?: row.status.name,
                                    displayValue = p?.name?.ifBlank { p.username }.orEmpty(),
                                    username = p?.username.orEmpty(),
                                    photoUrl = p?.photoUrl.orEmpty(),
                                    city = p?.city.orEmpty(),
                                    region = p?.region.orEmpty(),
                                    confidence = p?.confidence ?: 0f,
                                    sourceNotes = row.notes,
                                    rawJson = outcome?.rawJson.orEmpty().take(1024),
                                    fetchedAt = System.currentTimeMillis()
                                )
                            }
                        }
                    }.awaitAll()
                }
                lookupRepository.saveFootprint(updated)
            }
            _isRerunning.value = false
        }
    }
}
