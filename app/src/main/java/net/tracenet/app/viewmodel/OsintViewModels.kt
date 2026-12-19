package net.tracenet.app.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import net.tracenet.app.data.datastore.EncryptedSessionStore
import net.tracenet.app.data.repo.AuditLogRepository
import net.tracenet.app.domain.EmailOsintEngine
import net.tracenet.app.domain.EmailOsintReport
import net.tracenet.app.domain.ExifMetadataInspector
import net.tracenet.app.domain.ExifMetadataResult
import net.tracenet.app.domain.ExtractedIocs
import net.tracenet.app.domain.HandleOsintEngine
import net.tracenet.app.domain.HandleProfileResult
import net.tracenet.app.domain.HashBundle
import net.tracenet.app.domain.IocToolkit
import net.tracenet.app.domain.LookalikeDomainEngine
import net.tracenet.app.domain.LookalikeVariant
import net.tracenet.app.domain.SubdomainArchiveEngine
import net.tracenet.app.domain.SubdomainArchiveReport
import net.tracenet.app.domain.WhatsAppOsintEngine
import net.tracenet.app.domain.WhatsAppOsintReport
import net.tracenet.app.network.NetworkMonitor
import javax.inject.Inject

enum class OsintTab { WA_OSINT, EMAIL, HANDLE, SUBDOMAIN, IOC_LAB, EXIF, LOOKALIKE }

data class OsintHubUiState(
    val activeTab: OsintTab = OsintTab.EMAIL,
    // Email OSINT
    val emailInput: String = "",
    val emailBusy: Boolean = false,
    val emailReport: EmailOsintReport? = null,
    val emailError: String? = null,
    // Handle OSINT
    val handleInput: String = "",
    val handleBusy: Boolean = false,
    val handleResults: List<HandleProfileResult> = emptyList(),
    val handleError: String? = null,
    val handleSearched: Boolean = false,
    // Subdomain & Archive OSINT
    val domainInput: String = "",
    val domainBusy: Boolean = false,
    val domainReport: SubdomainArchiveReport? = null,
    val domainError: String? = null,
    // IOC Lab (Offline)
    val iocInput: String = "",
    val detectedType: String = "EMPTY",
    val transformedOutput: String = "",
    val hashes: HashBundle? = null,
    val extractedIocs: ExtractedIocs? = null,
    val portalLinks: List<Pair<String, String>> = emptyList(),
    // Image EXIF Inspector (Offline, Zero-Permission Photo Picker)
    val exifBusy: Boolean = false,
    val exifResult: ExifMetadataResult? = null,
    val exifError: String? = null,
    // Lookalike / Typosquat Domain Engine
    val lookalikeInput: String = "",
    val lookalikeBusy: Boolean = false,
    val lookalikeResults: List<LookalikeVariant> = emptyList(),
    val lookalikeError: String? = null,
    val lookalikeCheckedDns: Boolean = false,
    // WhatsApp-OSINT (RapidAPI + Keyless Local Mode)
    val waPhoneInput: String = "",
    val waBusy: Boolean = false,
    val waHasApiKey: Boolean = false,
    val waReport: WhatsAppOsintReport? = null,
    val waError: String? = null
)

@HiltViewModel
class OsintHubViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val emailEngine: EmailOsintEngine,
    private val handleEngine: HandleOsintEngine,
    private val subdomainEngine: SubdomainArchiveEngine,
    private val lookalikeEngine: LookalikeDomainEngine,
    private val whatsAppOsintEngine: WhatsAppOsintEngine,
    private val sessionStore: EncryptedSessionStore,
    private val auditLogRepository: AuditLogRepository,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    private val _uiState = MutableStateFlow(OsintHubUiState(activeTab = OsintTab.WA_OSINT))
    val uiState: StateFlow<OsintHubUiState> = _uiState.asStateFlow()

    init {
        refreshWaApiKeyStatus()
    }

    fun refreshWaApiKeyStatus() {
        viewModelScope.launch {
            val hasKey = whatsAppOsintEngine.hasConfiguredKey()
            _uiState.value = _uiState.value.copy(waHasApiKey = hasKey)
        }
    }

    fun onWaPhoneChanged(value: String) {
        _uiState.value = _uiState.value.copy(waPhoneInput = value, waError = null)
    }

    fun saveWaRapidApiKey(secretValue: String) {
        viewModelScope.launch {
            sessionStore.saveUserApiKey(WhatsAppOsintEngine.KEY_ENV_NAME, secretValue)
            val hasKey = whatsAppOsintEngine.hasConfiguredKey()
            _uiState.value = _uiState.value.copy(
                waHasApiKey = hasKey,
                waError = if (hasKey) null else "API key cleared — using Keyless Local Mode"
            )
            auditLogRepository.log(
                level = "OK",
                module = "OSINT_WA",
                target = WhatsAppOsintEngine.KEY_ENV_NAME,
                adapterId = "wa_osint_rapidapi",
                status = if (hasKey) "READY" else "NO_KEY",
                message = if (hasKey) "Saved encrypted RapidAPI key" else "Cleared RapidAPI key"
            )
        }
    }

    fun runWaOsint(overridePhone: String? = null) {
        val target = (overridePhone ?: _uiState.value.waPhoneInput).trim()
        if (target.isBlank()) {
            _uiState.value = _uiState.value.copy(waError = "Enter a valid phone number (e.g. +923001234567)")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(waPhoneInput = target, waBusy = true, waError = null)
            val hasKey = whatsAppOsintEngine.hasConfiguredKey()
            val report = whatsAppOsintEngine.inspect(target)
            _uiState.value = _uiState.value.copy(
                waBusy = false,
                waHasApiKey = hasKey,
                waReport = report,
                waError = report.error
            )
            auditLogRepository.log(
                level = if (report.error == null) "OK" else "WARN",
                module = "OSINT_WA",
                target = report.e164.ifBlank { target },
                adapterId = "wa_osint_rapidapi",
                status = if (report.error != null) "INVALID" else if (hasKey) "FOUND" else "NO_KEY",
                message = "Mode=${report.apiMode} Endpoints=${report.endpoints.count { it.status == "FOUND" }}/${report.endpoints.size}"
            )
        }
    }

    fun selectTab(tab: OsintTab) {
        _uiState.value = _uiState.value.copy(activeTab = tab)
    }

    // ─── EMAIL OSINT ───────────────────────────────────────────────────────────

    fun onEmailChanged(value: String) {
        _uiState.value = _uiState.value.copy(emailInput = value, emailError = null)
    }

    fun runEmailOsint(overrideEmail: String? = null) {
        val target = (overrideEmail ?: _uiState.value.emailInput).trim()
        if (target.isBlank()) {
            _uiState.value = _uiState.value.copy(emailError = "> ERR: ENTER AN EMAIL ADDRESS")
            return
        }
        if (!networkMonitor.isOnline()) {
            _uiState.value = _uiState.value.copy(emailError = "> ERR: OFFLINE — EMAIL DNS/GRAVATAR REQUIRES NETWORK")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(emailInput = target, emailBusy = true, emailError = null)
            val report = emailEngine.inspect(target)
            _uiState.value = _uiState.value.copy(
                emailBusy = false,
                emailReport = report,
                emailError = report.error
            )
            auditLogRepository.log(
                level = if (report.error == null) "OK" else "WARN",
                module = "OSINT_EMAIL",
                target = report.email,
                adapterId = "email_dmarc_gravatar",
                status = if (report.error == null) "FOUND" else "INVALID",
                message = "MX=${report.mxRecords.size} AUTH=${report.authGrade} GRAVATAR=${report.gravatarFound}"
            )
        }
    }

    // ─── HANDLE OSINT ──────────────────────────────────────────────────────────

    fun onHandleChanged(value: String) {
        _uiState.value = _uiState.value.copy(handleInput = value, handleError = null)
    }

    fun runHandleOsint(overrideHandle: String? = null) {
        val target = (overrideHandle ?: _uiState.value.handleInput).trim().removePrefix("@")
        if (!handleEngine.isValidHandle(target)) {
            _uiState.value = _uiState.value.copy(handleError = "> ERR: INVALID HANDLE (LETTERS, DIGITS, . _ - ONLY)")
            return
        }
        if (!networkMonitor.isOnline()) {
            _uiState.value = _uiState.value.copy(handleError = "> ERR: OFFLINE — PUBLIC HANDLE PROBES REQUIRE NETWORK")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                handleInput = target,
                handleBusy = true,
                handleError = null,
                handleSearched = true
            )
            val results = handleEngine.search(target)
            _uiState.value = _uiState.value.copy(
                handleBusy = false,
                handleResults = results
            )
            val foundCount = results.count { it.status == "FOUND" }
            auditLogRepository.log(
                level = if (foundCount > 0) "OK" else "INFO",
                module = "OSINT_HANDLE",
                target = "@$target",
                adapterId = "handle_recon",
                status = if (foundCount > 0) "FOUND" else "NOT_FOUND",
                message = "Found $foundCount/${results.size} public profiles for @$target"
            )
        }
    }

    // ─── SUBDOMAIN & ARCHIVE OSINT ─────────────────────────────────────────────

    fun onDomainChanged(value: String) {
        _uiState.value = _uiState.value.copy(domainInput = value, domainError = null)
    }

    fun runSubdomainArchive(overrideDomain: String? = null) {
        val target = (overrideDomain ?: _uiState.value.domainInput).trim()
        if (target.isBlank()) {
            _uiState.value = _uiState.value.copy(domainError = "> ERR: ENTER A DOMAIN (E.G. github.com)")
            return
        }
        if (!networkMonitor.isOnline()) {
            _uiState.value = _uiState.value.copy(domainError = "> ERR: OFFLINE — CT LOGS & WAYBACK REQUIRE NETWORK")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(domainInput = target, domainBusy = true, domainError = null)
            val report = subdomainEngine.discover(target)
            _uiState.value = _uiState.value.copy(
                domainBusy = false,
                domainReport = report,
                domainError = report.error
            )
            auditLogRepository.log(
                level = if (report.error == null) "OK" else "WARN",
                module = "OSINT_CT",
                target = report.domain,
                adapterId = "crtsh_wayback",
                status = if (report.subdomains.isNotEmpty()) "FOUND" else "NOT_FOUND",
                message = "CT=${report.subdomains.size} WAYBACK=${report.waybackAvailable}"
            )
        }
    }

    // ─── IOC LAB (OFFLINE) ─────────────────────────────────────────────────────

    fun onIocChanged(value: String) {
        _uiState.value = _uiState.value.copy(
            iocInput = value,
            detectedType = IocToolkit.detectIndicatorType(value),
            portalLinks = IocToolkit.portalLinksFor(value)
        )
    }

    fun defangIoc() {
        val out = IocToolkit.defang(_uiState.value.iocInput)
        _uiState.value = _uiState.value.copy(transformedOutput = out)
    }

    fun refangIoc() {
        val out = IocToolkit.refang(_uiState.value.iocInput)
        _uiState.value = _uiState.value.copy(
            transformedOutput = out,
            detectedType = IocToolkit.detectIndicatorType(out),
            portalLinks = IocToolkit.portalLinksFor(out)
        )
    }

    fun hashIoc() {
        val input = _uiState.value.iocInput
        if (input.isBlank()) return
        val bundle = IocToolkit.computeHashes(input)
        _uiState.value = _uiState.value.copy(hashes = bundle)
    }

    fun extractIocs() {
        val input = _uiState.value.iocInput
        if (input.isBlank()) return
        val extracted = IocToolkit.extractIocs(input)
        _uiState.value = _uiState.value.copy(extractedIocs = extracted)
    }

    fun encodeBase64() {
        val out = IocToolkit.encodeBase64(_uiState.value.iocInput)
        _uiState.value = _uiState.value.copy(transformedOutput = out)
    }

    fun decodeBase64() {
        val out = IocToolkit.decodeBase64(_uiState.value.iocInput)
        _uiState.value = _uiState.value.copy(transformedOutput = out)
    }

    fun encodeUrl() {
        val out = IocToolkit.encodeUrl(_uiState.value.iocInput)
        _uiState.value = _uiState.value.copy(transformedOutput = out)
    }

    fun decodeUrl() {
        val out = IocToolkit.decodeUrl(_uiState.value.iocInput)
        _uiState.value = _uiState.value.copy(transformedOutput = out)
    }

    // ─── IMAGE EXIF INSPECTOR (OFFLINE) ────────────────────────────────────────

    fun inspectImage(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(exifBusy = true, exifError = null)
            val result = ExifMetadataInspector.inspect(appContext, uri)
            _uiState.value = _uiState.value.copy(
                exifBusy = false,
                exifResult = result,
                exifError = result.error
            )
            auditLogRepository.log(
                level = if (result.error == null) "OK" else "WARN",
                module = "OSINT_EXIF",
                target = result.displayName.take(40),
                adapterId = "exif_inspector",
                status = if (result.error == null) result.privacyVerdict else "INVALID",
                message = if (result.error == null) "SHA256=${result.sha256.take(16)}... GPS=${result.hasGps}" else result.error
            )
        }
    }

    // ─── LOOKALIKE / TYPOSQUAT GENERATOR ───────────────────────────────────────

    fun onLookalikeChanged(value: String) {
        _uiState.value = _uiState.value.copy(lookalikeInput = value, lookalikeError = null)
    }

    fun generateLookalikes(overrideDomain: String? = null) {
        val raw = (overrideDomain ?: _uiState.value.lookalikeInput).trim()
        val variants = lookalikeEngine.generateVariants(raw)
        if (variants.isEmpty()) {
            _uiState.value = _uiState.value.copy(
                lookalikeInput = raw,
                lookalikeResults = emptyList(),
                lookalikeCheckedDns = false,
                lookalikeError = "> ERR: ENTER A VALID DOMAIN (E.G. github.com)"
            )
            return
        }
        _uiState.value = _uiState.value.copy(
            lookalikeInput = lookalikeEngine.normalizeDomain(raw),
            lookalikeResults = variants,
            lookalikeCheckedDns = false,
            lookalikeError = null
        )
    }

    fun probeLookalikeDns() {
        val current = _uiState.value.lookalikeResults
        if (current.isEmpty()) {
            generateLookalikes()
        }
        val toProbe = _uiState.value.lookalikeResults
        if (toProbe.isEmpty()) return
        if (!networkMonitor.isOnline()) {
            _uiState.value = _uiState.value.copy(
                lookalikeError = "> ERR: OFFLINE — PASSIVE DNS A-RECORD CHECK REQUIRES NETWORK"
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(lookalikeBusy = true, lookalikeError = null)
            val checked = lookalikeEngine.checkLiveDns(toProbe)
            val liveCount = checked.count { it.dnsStatus == "LIVE" }
            _uiState.value = _uiState.value.copy(
                lookalikeBusy = false,
                lookalikeResults = checked,
                lookalikeCheckedDns = true
            )
            auditLogRepository.log(
                level = if (liveCount > 0) "WARN" else "OK",
                module = "OSINT_LOOKALIKE",
                target = _uiState.value.lookalikeInput,
                adapterId = "lookalike_doh",
                status = if (liveCount > 0) "FOUND" else "NOT_FOUND",
                message = "Checked ${checked.size} variants — $liveCount LIVE A-records"
            )
        }
    }
}
