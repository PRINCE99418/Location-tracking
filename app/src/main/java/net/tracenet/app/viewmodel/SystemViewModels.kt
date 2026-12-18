package net.tracenet.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.tracenet.app.data.datastore.EncryptedSessionStore
import net.tracenet.app.data.db.LogEntity
import net.tracenet.app.data.db.LookupEntity
import net.tracenet.app.data.db.RegistryOverrideEntity
import net.tracenet.app.data.db.SettingsEntity
import net.tracenet.app.data.repo.AuditLogRepository
import net.tracenet.app.data.repo.LookupRepository
import net.tracenet.app.data.repo.SettingsRepository
import net.tracenet.app.registry.PasteValidationSummary
import net.tracenet.app.registry.RegistryLoader
import net.tracenet.app.registry.RegistryRowState
import net.tracenet.app.registry.RegistryValidator
import javax.inject.Inject

enum class HistoryFilter { ALL, EXACT, APPROX }

data class HistoryUiState(
    val query: String = "",
    val filter: HistoryFilter = HistoryFilter.ALL,
    val items: List<LookupEntity> = emptyList()
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val lookupRepository: LookupRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    private val _filter = MutableStateFlow(HistoryFilter.ALL)

    val uiState: StateFlow<HistoryUiState> = combine(
        _query,
        _filter,
        lookupRepository.history
    ) { q, f, list ->
        val filtered = list.filter { item ->
            val matchesFilter = when (f) {
                HistoryFilter.ALL -> true
                HistoryFilter.EXACT -> item.isExact
                HistoryFilter.APPROX -> !item.isExact
            }
            val matchesQuery = q.isBlank() ||
                item.e164.contains(q, ignoreCase = true) ||
                item.carrier.contains(q, ignoreCase = true) ||
                item.summaryName.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
        HistoryUiState(q, f, filtered)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HistoryUiState())

    fun onQueryChanged(q: String) {
        _query.value = q
    }

    fun onFilterChanged(f: HistoryFilter) {
        _filter.value = f
    }

    fun deleteItem(id: Long) {
        viewModelScope.launch {
            lookupRepository.deleteLookup(id)
        }
    }
}

data class LogUiState(
    val query: String = "",
    val entries: List<LogEntity> = emptyList()
)

@HiltViewModel
class LogViewModel @Inject constructor(
    private val auditLogRepository: AuditLogRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")

    val uiState: StateFlow<LogUiState> = combine(
        _query,
        auditLogRepository.recentLogs
    ) { q, logs ->
        val filtered = if (q.isBlank()) logs else logs.filter {
            it.message.contains(q, ignoreCase = true) ||
                it.target.contains(q, ignoreCase = true) ||
                it.adapterId.contains(q, ignoreCase = true) ||
                it.status.contains(q, ignoreCase = true)
        }
        LogUiState(q, filtered)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LogUiState())

    fun onQueryChanged(q: String) {
        _query.value = q
    }

    suspend fun exportLogsPlainText(): String = auditLogRepository.exportPlainText()
}

data class RegistryUiState(
    val rows: List<RegistryRowState> = emptyList(),
    val pasteFeedback: String? = null,
    val editorFeedback: String? = null,
    val exportedJson: String = ""
)

@HiltViewModel
class RegistryViewModel @Inject constructor(
    private val registryLoader: RegistryLoader,
    private val settingsRepository: SettingsRepository,
    private val auditLogRepository: AuditLogRepository
) : ViewModel() {

    private val _pasteFeedback = MutableStateFlow<String?>(null)
    private val _editorFeedback = MutableStateFlow<String?>(null)
    private val _exportedJson = MutableStateFlow("")

    init {
        viewModelScope.launch {
            if (registryLoader.getRows().isEmpty()) {
                registryLoader.reload()
            }
            _exportedJson.value = registryLoader.exportCurrentRegistryJson()
        }
    }

    val uiState: StateFlow<RegistryUiState> = combine(
        registryLoader.rows,
        _pasteFeedback,
        _editorFeedback,
        _exportedJson
    ) { rows, pasteMsg, editorMsg, json ->
        RegistryUiState(rows, pasteMsg, editorMsg, json)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RegistryUiState())

    fun hotReload() {
        viewModelScope.launch {
            registryLoader.reload()
            _exportedJson.value = registryLoader.exportCurrentRegistryJson()
            _pasteFeedback.value = "> HOT RELOAD COMPLETE"
        }
    }

    fun toggleEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch {
            registryLoader.toggleRowEnabled(id, enabled)
            _exportedJson.value = registryLoader.exportCurrentRegistryJson()
        }
    }

    fun pasteRows(jsonText: String) {
        viewModelScope.launch {
            val summary: PasteValidationSummary = registryLoader.pasteAndMergeRows(jsonText)
            _exportedJson.value = registryLoader.exportCurrentRegistryJson()
            val msg = buildString {
                append("> MERGED: ${summary.validRows.size} ROW(S)")
                if (summary.rejectedRows.isNotEmpty()) {
                    append(" // SKIPPED ${summary.rejectedRows.size}: ")
                    append(summary.rejectedRows.joinToString("; ") { (idx, err) -> "#$idx($err)" })
                }
            }
            _pasteFeedback.value = msg
            auditLogRepository.log(
                level = if (summary.rejectedRows.isEmpty()) "OK" else "WARN",
                module = "REGISTRY",
                target = "PASTE_ROWS",
                adapterId = "registry_loader",
                status = "READY",
                message = msg
            )
        }
    }

    fun applyEditorJson(fullJsonArray: String) {
        viewModelScope.launch {
            val summary = RegistryValidator.parseAndValidateArray(fullJsonArray)
            if (summary.validRows.isEmpty()) {
                val firstErr = summary.rejectedRows.firstOrNull()?.second ?: "Empty or invalid JSON"
                _editorFeedback.value = "> ERR: $firstErr"
                return@launch
            }
            val entities = summary.validRows.mapNotNull { row ->
                row.spec?.let { spec ->
                    RegistryOverrideEntity(
                        id = spec.id,
                        rawRowJson = row.rawJson,
                        enabledOverride = spec.enabled
                    )
                }
            }
            settingsRepository.saveOverrides(entities)
            registryLoader.reload()
            _exportedJson.value = registryLoader.exportCurrentRegistryJson()
            _editorFeedback.value = if (summary.rejectedRows.isEmpty()) {
                "> SAVED ${entities.size} VALIDATED ROWS"
            } else {
                "> SAVED ${entities.size}, SKIPPED ${summary.rejectedRows.size}: ${summary.rejectedRows.joinToString { "#${it.first}:${it.second}" }}"
            }
        }
    }
}

data class SettingsUiState(
    val settings: SettingsEntity = SettingsEntity(),
    val rows: List<RegistryRowState> = emptyList(),
    val consentAccepted: Boolean = false,
    val activePlan: String = "FREE",
    val quotaUsed: Int = 0,
    val signalingUrl: String = "wss://echo.websocket.events",
    val traceBaseUrl: String = "https://tracenet.local/t/",
    val themeMode: net.tracenet.app.ui.theme.AppThemeMode = net.tracenet.app.ui.theme.AppThemeMode.DYNAMIC_AUTO,
    val saveBanner: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val sessionStore: EncryptedSessionStore,
    private val registryLoader: RegistryLoader,
    private val auditLogRepository: AuditLogRepository
) : ViewModel() {

    private val _saveBanner = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            if (registryLoader.getRows().isEmpty()) {
                registryLoader.reload()
            }
        }
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        registryLoader.rows,
        sessionStore.consentAccepted,
        sessionStore.activePlan,
        sessionStore.quotaUsed,
        sessionStore.signalingUrl,
        sessionStore.traceBaseUrl,
        sessionStore.themeMode,
        _saveBanner
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        SettingsUiState(
            settings = arr[0] as SettingsEntity,
            rows = arr[1] as List<RegistryRowState>,
            consentAccepted = arr[2] as Boolean,
            activePlan = arr[3] as String,
            quotaUsed = arr[4] as Int,
            signalingUrl = arr[5] as String,
            traceBaseUrl = arr[6] as String,
            themeMode = net.tracenet.app.ui.theme.AppThemeMode.fromKey(arr[7] as String),
            saveBanner = arr[8] as String?
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    fun setThemeMode(mode: net.tracenet.app.ui.theme.AppThemeMode) {
        viewModelScope.launch {
            sessionStore.setThemeMode(mode.storageKey)
            _saveBanner.value = "Theme updated: ${mode.label}"
        }
    }

    fun saveConfig(
        cacheTtlMin: Int,
        traceRetentionDays: Int,
        rawJsonRetentionDays: Int,
        signalingUrl: String,
        traceBaseUrl: String
    ) {
        viewModelScope.launch {
            val current = settingsRepository.getSettings()
            settingsRepository.saveSettings(
                current.copy(
                    defaultCacheTtlMin = cacheTtlMin.coerceIn(5, 10080),
                    traceRetentionDays = traceRetentionDays.coerceIn(1, 365),
                    rawJsonRetentionDays = rawJsonRetentionDays.coerceIn(1, 180),
                    updatedAt = System.currentTimeMillis()
                )
            )
            sessionStore.setSignalingUrl(signalingUrl)
            sessionStore.setTraceBaseUrl(traceBaseUrl)
            _saveBanner.value = "> CONFIG SAVED TO ENCRYPTED STORE"
        }
    }

    fun toggleAdapter(id: String, enabled: Boolean) {
        viewModelScope.launch {
            registryLoader.toggleRowEnabled(id, enabled)
        }
    }

    fun saveUserSecretKey(envName: String, secretValue: String) {
        if (envName.isBlank()) return
        viewModelScope.launch {
            sessionStore.saveUserApiKey(envName, secretValue)
            registryLoader.reload()
            _saveBanner.value = "> KEY UPDATED FOR $envName"
            auditLogRepository.log(
                level = "OK",
                module = "SETTINGS",
                target = envName,
                adapterId = "secret_store",
                status = "READY",
                message = "Updated encrypted runtime key for $envName"
            )
        }
    }

    fun acceptConsent() {
        viewModelScope.launch {
            sessionStore.setConsentAccepted(true)
            auditLogRepository.log(
                level = "OK",
                module = "CONSENT",
                target = "OPERATOR",
                adapterId = "dpdp_gate",
                status = "READY",
                message = "Operator acknowledged DPDP consent & permission rationales"
            )
        }
    }

    fun selectPlan(plan: String) {
        viewModelScope.launch {
            sessionStore.setActivePlan(plan)
            auditLogRepository.log(
                level = "INFO",
                module = "TIER",
                target = plan,
                adapterId = "quota_manager",
                status = "READY",
                message = "Switched operator access tier to $plan"
            )
        }
    }
}
