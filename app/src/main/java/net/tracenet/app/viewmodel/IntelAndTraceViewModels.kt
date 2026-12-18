package net.tracenet.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import net.tracenet.app.data.datastore.EncryptedSessionStore
import net.tracenet.app.data.db.CnicEntity
import net.tracenet.app.data.db.IpIntelEntity
import net.tracenet.app.data.db.TraceLinkEntity
import net.tracenet.app.data.db.TraceResultEntity
import net.tracenet.app.data.repo.AuditLogRepository
import net.tracenet.app.data.repo.IpAndCnicRepository
import net.tracenet.app.data.repo.TraceRepository
import net.tracenet.app.domain.CapturedPeerIp
import net.tracenet.app.domain.CnicValidationResult
import net.tracenet.app.domain.CnicValidator
import net.tracenet.app.domain.PhoneNormalizer
import net.tracenet.app.domain.Sms668Helper
import net.tracenet.app.domain.VpnCaptureBus
import net.tracenet.app.network.NetworkMonitor
import net.tracenet.app.registry.AdapterStatus
import net.tracenet.app.registry.GenericHttpAdapter
import net.tracenet.app.registry.PlatformType
import net.tracenet.app.registry.RegistryLoader
import net.tracenet.app.registry.RegistryRowStatus
import net.tracenet.app.service.CallRuntimeState
import net.tracenet.app.service.WebRtcCallManager
import java.util.UUID
import javax.inject.Inject

data class CnicUiState(
    val cnicInput: String = "",
    val phoneReverseInput: String = "",
    val validation: CnicValidationResult? = null,
    val statusLog: String = "",
    val errorMessage: String? = null,
    val records: List<CnicEntity> = emptyList(),
    val isBusy: Boolean = false
)

@HiltViewModel
class CnicViewModel @Inject constructor(
    private val cnicRepo: IpAndCnicRepository,
    private val sms668Helper: Sms668Helper,
    private val registryLoader: RegistryLoader,
    private val httpAdapter: GenericHttpAdapter,
    private val auditLogRepository: AuditLogRepository
) : ViewModel() {

    private val _cnicInput = MutableStateFlow("")
    private val _phoneReverseInput = MutableStateFlow("")
    private val _validation = MutableStateFlow<CnicValidationResult?>(null)
    private val _statusLog = MutableStateFlow("")
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _isBusy = MutableStateFlow(false)

    val uiState: StateFlow<CnicUiState> = combine(
        _cnicInput,
        _phoneReverseInput,
        _validation,
        _statusLog,
        _errorMessage,
        cnicRepo.cnicHistory,
        _isBusy
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        CnicUiState(
            cnicInput = arr[0] as String,
            phoneReverseInput = arr[1] as String,
            validation = arr[2] as CnicValidationResult?,
            statusLog = arr[3] as String,
            errorMessage = arr[4] as String?,
            records = arr[5] as List<CnicEntity>,
            isBusy = arr[6] as Boolean
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CnicUiState())

    fun onCnicInputChanged(raw: String) {
        _cnicInput.value = CnicValidator.formatAsTyped(raw)
        _errorMessage.value = null
    }

    fun onPhoneReverseChanged(raw: String) {
        _phoneReverseInput.value = raw
        _errorMessage.value = null
    }

    fun validateCnicAndRunTower() {
        val result = CnicValidator.validate(_cnicInput.value)
        _validation.value = result
        if (!result.isValid) {
            _errorMessage.value = result.errorReason ?: "Invalid CNIC"
            return
        }
        _errorMessage.value = null
        viewModelScope.launch {
            _isBusy.value = true
            val towerRow = registryLoader.getRows().ifEmpty { registryLoader.reload() }
                .firstOrNull { it.spec?.platform == PlatformType.TOWER }
            val outcome = towerRow?.spec?.let {
                httpAdapter.execute(it, mapOf("cnic" to result.digitsOnly))
            }
            val sims = outcome?.profile?.extra?.get("sims").orEmpty()
            val owner = outcome?.profile?.name.orEmpty()
            cnicRepo.saveCnic(
                CnicEntity(
                    cnicFormatted = result.formatted,
                    linkedNumber = "",
                    ownerName = owner,
                    simSummary = if (sims.isNotBlank()) "SIMs: $sims" else "Validated (${outcome?.status?.name ?: "NO_KEY"})",
                    province = result.province,
                    genderHint = result.genderHint,
                    source = if (outcome?.status == AdapterStatus.FOUND) "TOWER_API" else "LOCAL_CHECKSUM",
                    confidence = outcome?.profile?.confidence ?: 0.9f,
                    unverified = false,
                    fetchedAt = System.currentTimeMillis()
                )
            )
            _statusLog.value = "> CNIC ${result.formatted} VALID (${result.province} // ${result.genderHint})"
            auditLogRepository.log(
                level = "OK",
                module = "CNIC",
                target = result.formatted,
                adapterId = towerRow?.id ?: "cnic_validator",
                status = outcome?.status?.name ?: "READY",
                message = "CNIC validated: ${result.province}, ${result.genderHint}"
            )
            _isBusy.value = false
        }
    }

    fun dispatch668Sms() {
        val result = CnicValidator.validate(_cnicInput.value)
        _validation.value = result
        if (!result.isValid) {
            _errorMessage.value = result.errorReason ?: "Invalid CNIC"
            return
        }
        val sendRes = sms668Helper.sendCnicTo668(result.digitsOnly)
        _statusLog.value = "> 668 SMS: ${sendRes.message}"
        viewModelScope.launch {
            auditLogRepository.log(
                level = if (sendRes.dispatched) "OK" else "WARN",
                module = "CNIC_668",
                target = result.formatted,
                adapterId = "sms_668",
                status = if (sendRes.dispatched) "READY" else "BLOCKED",
                message = sendRes.message
            )
        }
    }

    fun read668Reply() {
        val reply = sms668Helper.readLatest668Reply()
        _statusLog.value = if (reply.found) "> 668 REPLY: ${reply.body}" else "> ${reply.body}"
        if (reply.found) {
            val formatted = CnicValidator.validate(_cnicInput.value).formatted.ifBlank { "668-INBOX" }
            viewModelScope.launch {
                cnicRepo.saveCnic(
                    CnicEntity(
                        cnicFormatted = formatted,
                        linkedNumber = "",
                        ownerName = "",
                        simSummary = reply.body,
                        province = "PTA 668",
                        genderHint = "",
                        source = "668_SMS",
                        confidence = 0.95f,
                        unverified = false,
                        fetchedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun runReverseLookup(phoneOverride: String? = null) {
        val targetRaw = phoneOverride ?: _phoneReverseInput.value
        val norm = PhoneNormalizer.normalize(targetRaw, "+92").getOrElse {
            _errorMessage.value = it.message ?: "Malformed E.164"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val rows = registryLoader.getRows().ifEmpty { registryLoader.reload() }
                .filter { it.spec?.platform == PlatformType.CNIC_REVERSE }
            if (rows.isEmpty()) {
                _statusLog.value = "> NO cnic_reverse ADAPTER REGISTERED"
                _isBusy.value = false
                return@launch
            }
            for (row in rows) {
                val spec = row.spec ?: continue
                val outcome = httpAdapter.execute(spec, mapOf("e164" to norm.e164))
                val conf = outcome.profile?.confidence ?: spec.confidence
                val isUnverified = conf < 0.5f
                if (outcome.status == AdapterStatus.FOUND && outcome.profile != null) {
                    cnicRepo.saveCnic(
                        CnicEntity(
                            cnicFormatted = outcome.profile.cnic.ifBlank { "UNLISTED" },
                            linkedNumber = norm.e164,
                            ownerName = outcome.profile.name,
                            simSummary = outcome.profile.city,
                            province = outcome.profile.region,
                            genderHint = "",
                            source = "CNIC_REVERSE",
                            confidence = conf,
                            unverified = isUnverified,
                            fetchedAt = System.currentTimeMillis()
                        )
                    )
                    _statusLog.value = "> REVERSE HIT: ${outcome.profile.cnic} (${outcome.status.name})"
                } else {
                    _statusLog.value = "> ${spec.id}: ${outcome.status.name}"
                }
            }
            _isBusy.value = false
        }
    }
}

data class TraceUiState(
    val targetE164: String = "",
    val modeLive: Boolean = false,
    val activeLink: TraceLinkEntity? = null,
    val results: List<TraceResultEntity> = emptyList(),
    val gpsDeniedFallback: Boolean = false,
    val statusMessage: String = ""
)

@HiltViewModel
class TraceViewModel @Inject constructor(
    private val traceRepo: TraceRepository,
    private val sessionStore: EncryptedSessionStore,
    private val registryLoader: RegistryLoader,
    private val httpAdapter: GenericHttpAdapter,
    private val auditLogRepository: AuditLogRepository
) : ViewModel() {

    private val _targetE164 = MutableStateFlow("")
    private val _modeLive = MutableStateFlow(false)
    private val _gpsDeniedFallback = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow("")
    private var livePollingJob: Job? = null

    fun setTargetNumber(e164: String) {
        if (e164.isNotBlank()) _targetE164.value = e164
    }

    fun setLiveMode(live: Boolean) {
        _modeLive.value = live
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TraceUiState> = traceRepo.links.flatMapLatest { links ->
        val active = links.firstOrNull { it.active } ?: links.firstOrNull()
        val resultsFlow = if (active != null) traceRepo.observeResultsForToken(active.token) else flowOf(emptyList())
        combine(
            _targetE164,
            _modeLive,
            resultsFlow,
            _gpsDeniedFallback,
            _statusMessage
        ) { target, live, results, gpsDenied, msg ->
            TraceUiState(
                targetE164 = target.ifBlank { active?.targetE164.orEmpty() },
                modeLive = live,
                activeLink = active,
                results = results,
                gpsDeniedFallback = gpsDenied,
                statusMessage = msg
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TraceUiState())

    fun generateTraceLink() {
        viewModelScope.launch {
            val baseUrl = sessionStore.traceBaseUrl.first().trimEnd('/')
            val token = UUID.randomUUID().toString().replace("-", "").take(10)
            val now = System.currentTimeMillis()
            val live = _modeLive.value
            val expires = if (live) now + 30L * 60_000L else now + 15L * 60_000L
            val link = TraceLinkEntity(
                token = token,
                targetE164 = _targetE164.value.ifBlank { "SELF/SESSION" },
                shareUrl = "$baseUrl/$token",
                mode = if (live) "LIVE" else "ONE_SHOT",
                active = true,
                createdAt = now,
                expiresAt = expires,
                lastPolledAt = 0L
            )
            traceRepo.saveLink(link)
            _statusMessage.value = "> GENERATED TRACE TOKEN $token (${link.mode})"
            auditLogRepository.log(
                level = "OK",
                module = "TRACE_LINK",
                target = link.targetE164,
                adapterId = "trace_generator",
                status = "READY",
                message = "Generated ${link.mode} link ${link.shareUrl}"
            )
            if (live) startLivePolling(link)
        }
    }

    fun recordLocalDeviceFix(lat: Double, lon: Double, accuracyMeters: Double) {
        val active = uiState.value.activeLink ?: return
        viewModelScope.launch {
            traceRepo.saveResult(
                TraceResultEntity(
                    token = active.token,
                    latitude = lat,
                    longitude = lon,
                    accuracyMeters = accuracyMeters,
                    sourceMode = "GPS",
                    ipAddress = "",
                    cityLabel = "DEVICE GPS FIX",
                    capturedAt = System.currentTimeMillis()
                )
            )
            _gpsDeniedFallback.value = false
            _statusMessage.value = "> GPS FIX RECORDED (±${accuracyMeters.toInt()}m)"
        }
    }

    fun onGpsDeniedActivateIpFallback() {
        _gpsDeniedFallback.value = true
        viewModelScope.launch {
            val active = uiState.value.activeLink
            val geoRow = registryLoader.getRows().ifEmpty { registryLoader.reload() }
                .firstOrNull { it.spec?.platform == PlatformType.GEOIP && it.status == RegistryRowStatus.READY }
            val outcome = geoRow?.spec?.let { httpAdapter.execute(it, mapOf("ip" to "self")) }
            val lat = outcome?.profile?.extra?.get("lat")?.toDoubleOrNull() ?: 33.6844
            val lon = outcome?.profile?.extra?.get("lon")?.toDoubleOrNull() ?: 73.0479
            val city = outcome?.profile?.city?.ifBlank { "IP FALLBACK NODE" } ?: "IP FALLBACK NODE"
            if (active != null) {
                traceRepo.saveResult(
                    TraceResultEntity(
                        token = active.token,
                        latitude = lat,
                        longitude = lon,
                        accuracyMeters = 5000.0,
                        sourceMode = "IP_FALLBACK",
                        ipAddress = "",
                        cityLabel = city,
                        capturedAt = System.currentTimeMillis()
                    )
                )
            }
            _statusMessage.value = "> GPS DENIED — AUTO IP FALLBACK APPLIED"
        }
    }

    fun refreshNow() {
        val active = uiState.value.activeLink ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val towerRow = registryLoader.getRows().ifEmpty { registryLoader.reload() }
                .firstOrNull { it.spec?.platform == PlatformType.TOWER && it.status == RegistryRowStatus.READY }
            if (towerRow?.spec != null) {
                val outcome = httpAdapter.execute(
                    towerRow.spec,
                    mapOf("token" to active.token, "e164" to active.targetE164),
                    forceRefresh = true
                )
                val lat = outcome.profile?.extra?.get("lat")?.toDoubleOrNull()
                val lon = outcome.profile?.extra?.get("lon")?.toDoubleOrNull()
                if (lat != null && lon != null) {
                    traceRepo.saveResult(
                        TraceResultEntity(
                            token = active.token,
                            latitude = lat,
                            longitude = lon,
                            accuracyMeters = outcome.profile.extra["accuracy"]?.toDoubleOrNull() ?: 80.0,
                            sourceMode = "REMOTE_BEACON",
                            ipAddress = outcome.profile.extra["ip"].orEmpty(),
                            cityLabel = outcome.profile.city.ifBlank { "REMOTE FIX" },
                            capturedAt = now
                        )
                    )
                }
                _statusMessage.value = "> POLLED ${towerRow.id}: ${outcome.status.name}"
            } else {
                _statusMessage.value = "> POLLED ${active.token} (tower adapter NO_KEY)"
            }
            traceRepo.markPolled(active.token, now)
        }
    }

    fun stopTrace() {
        livePollingJob?.cancel()
        livePollingJob = null
        val active = uiState.value.activeLink ?: return
        viewModelScope.launch {
            traceRepo.deactivateLink(active.token)
            _statusMessage.value = "> TRACE ${active.token} STOPPED"
        }
    }

    private fun startLivePolling(link: TraceLinkEntity) {
        livePollingJob?.cancel()
        livePollingJob = viewModelScope.launch {
            while (isActive && System.currentTimeMillis() < link.expiresAt) {
                refreshNow()
                delay(60_000L)
            }
            traceRepo.deactivateLink(link.token)
        }
    }
}

data class IpIntelUiState(
    val ipInput: String = "",
    val selectedIntel: IpIntelEntity? = null,
    val capturedIps: List<CapturedPeerIp> = emptyList(),
    val vpnRunning: Boolean = false,
    val history: List<IpIntelEntity> = emptyList(),
    val errorMessage: String? = null,
    val isBusy: Boolean = false
)

@HiltViewModel
class IpIntelViewModel @Inject constructor(
    private val ipRepo: IpAndCnicRepository,
    private val registryLoader: RegistryLoader,
    private val httpAdapter: GenericHttpAdapter,
    private val auditLogRepository: AuditLogRepository,
    private val networkMonitor: NetworkMonitor,
    private val okHttpClient: okhttp3.OkHttpClient
) : ViewModel() {

    private val _ipInput = MutableStateFlow("")
    private val _selectedIntel = MutableStateFlow<IpIntelEntity?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _isBusy = MutableStateFlow(false)

    val uiState: StateFlow<IpIntelUiState> = combine(
        _ipInput,
        _selectedIntel,
        VpnCaptureBus.capturedIps,
        VpnCaptureBus.isRunning,
        ipRepo.ipHistory,
        _errorMessage,
        _isBusy
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        IpIntelUiState(
            ipInput = arr[0] as String,
            selectedIntel = arr[1] as IpIntelEntity?,
            capturedIps = arr[2] as List<CapturedPeerIp>,
            vpnRunning = arr[3] as Boolean,
            history = arr[4] as List<IpIntelEntity>,
            errorMessage = arr[5] as String?,
            isBusy = arr[6] as Boolean
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), IpIntelUiState())

    fun onIpInputChanged(ip: String) {
        _ipInput.value = ip
        _errorMessage.value = null
    }

    fun fetchMyPublicIp() {
        if (!networkMonitor.isOnline()) {
            _errorMessage.value = "> ERR: OFFLINE — CANNOT DETECT PUBLIC IP"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val req = okhttp3.Request.Builder()
                        .url("https://ipwho.is/")
                        .header("Accept", "application/json")
                        .get()
                        .build()
                    okHttpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val json = org.json.JSONObject(resp.body?.string().orEmpty())
                        val ip = json.optString("ip", "").trim()
                        if (ip.isBlank()) error("No IP returned")
                        val conn = json.optJSONObject("connection")
                        val asn = conn?.opt("asn")?.toString()?.let { if (it.startsWith("AS")) it else "AS$it" }.orEmpty()
                        val org = conn?.optString("org").orEmpty().ifBlank { conn?.optString("isp").orEmpty() }
                        val isCgnat = VpnCaptureBus.isCgnat(ip)
                        val isHosting = VpnCaptureBus.isHostingAsn(asn, org)
                        IpIntelEntity(
                            ipAddress = ip,
                            city = json.optString("city", "UNRESOLVED CITY"),
                            region = json.optString("region", ""),
                            country = json.optString("country", ""),
                            asn = asn.ifBlank { "AS_UNKNOWN" },
                            org = org.ifBlank { "UNKNOWN ORG" },
                            latitude = json.optDouble("latitude", 31.5204),
                            longitude = json.optDouble("longitude", 74.3587),
                            isHostingOrVpn = isHosting,
                            isCgnat = isCgnat,
                            confidence = 0.85f,
                            status = "FOUND",
                            source = "geoip_ipwhois",
                            fetchedAt = System.currentTimeMillis()
                        )
                    }
                }
            }.onSuccess { entity ->
                _ipInput.value = entity.ipAddress
                ipRepo.saveIp(entity)
                _selectedIntel.value = entity
                auditLogRepository.log(
                    level = "OK",
                    module = "IP_INTEL",
                    target = entity.ipAddress,
                    adapterId = "geoip_ipwhois",
                    status = "FOUND",
                    message = "Detected public IP ${entity.ipAddress} (${entity.city}, ${entity.asn})"
                )
            }.onFailure { err ->
                _errorMessage.value = "> ERR: ${err.message ?: "PUBLIC IP PROBE FAILED"}"
            }
            _isBusy.value = false
        }
    }

    fun enrichIp(overrideIp: String? = null) {
        val targetIp = (overrideIp ?: _ipInput.value).trim()
        val ipv4 = Regex("^((25[0-5]|(2[0-4]|1\\d|[1-9]|)\\d)\\.?\\b){4}$")
        val ipv6 = Regex("^[0-9a-fA-F:]{3,39}$")
        if (!ipv4.matches(targetIp) && !ipv6.matches(targetIp)) {
            _errorMessage.value = "> ERR: MALFORMED IP ADDRESS"
            return
        }
        _ipInput.value = targetIp
        _errorMessage.value = null

        viewModelScope.launch {
            _isBusy.value = true
            val cached = ipRepo.getIp(targetIp)
            if (!networkMonitor.isOnline() && cached != null) {
                _selectedIntel.value = cached
                _isBusy.value = false
                return@launch
            }

            val allRows = registryLoader.getRows().ifEmpty { registryLoader.reload() }
            val geoRow = allRows.firstOrNull {
                it.spec?.platform == PlatformType.GEOIP && it.status == RegistryRowStatus.READY
            } ?: allRows.firstOrNull { it.spec?.platform == PlatformType.GEOIP }
            val outcome = geoRow?.spec?.let { httpAdapter.execute(it, mapOf("ip" to targetIp)) }
            val p = outcome?.profile
            val asn = p?.extra?.get("asn").orEmpty()
            val org = p?.extra?.get("org").orEmpty().ifBlank { p?.extra?.get("isp").orEmpty() }
            val isCgnat = VpnCaptureBus.isCgnat(targetIp)
            val isHosting = VpnCaptureBus.isHostingAsn(asn, org)
            val entity = IpIntelEntity(
                ipAddress = targetIp,
                city = p?.city?.ifBlank { "UNRESOLVED CITY" } ?: "UNRESOLVED CITY",
                region = p?.region.orEmpty(),
                country = p?.extra?.get("country").orEmpty(),
                asn = asn.ifBlank { "AS_UNKNOWN" },
                org = org.ifBlank { "UNKNOWN ORG" },
                latitude = p?.extra?.get("lat")?.toDoubleOrNull() ?: 31.5204,
                longitude = p?.extra?.get("lon")?.toDoubleOrNull() ?: 74.3587,
                isHostingOrVpn = isHosting,
                isCgnat = isCgnat,
                confidence = p?.confidence ?: 0.2f,
                status = outcome?.status?.name ?: (geoRow?.status?.name ?: "NO_KEY"),
                source = geoRow?.id ?: "geoip_default",
                fetchedAt = System.currentTimeMillis()
            )
            ipRepo.saveIp(entity)
            _selectedIntel.value = entity
            auditLogRepository.log(
                level = if (isHosting || isCgnat) "WARN" else "INFO",
                module = "IP_INTEL",
                target = targetIp,
                adapterId = entity.source,
                status = entity.status,
                message = "IP=$targetIp ASN=${entity.asn} hosting=$isHosting cgnat=$isCgnat"
            )
            _isBusy.value = false
        }
    }
}

@HiltViewModel
class CallViewModel @Inject constructor(
    private val webRtcCallManager: WebRtcCallManager,
    private val sessionStore: EncryptedSessionStore,
    private val auditLogRepository: AuditLogRepository
) : ViewModel() {

    val callState: StateFlow<CallRuntimeState> = webRtcCallManager.state

    fun startWebRtcCall(target: String) {
        viewModelScope.launch {
            val url = sessionStore.signalingUrl.first()
            auditLogRepository.log(
                level = "INFO",
                module = "CALL_WEBRTC",
                target = target,
                adapterId = "webrtc_audio",
                status = "READY",
                message = "Initiating WebRTC audio call via $url"
            )
            webRtcCallManager.startCall(target, url)
        }
    }

    fun toggleMute() = webRtcCallManager.toggleMute()
    fun toggleSpeaker() = webRtcCallManager.toggleSpeaker()
    fun hangUp() = webRtcCallManager.hangUp()
}
