package net.tracenet.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import kotlinx.coroutines.launch
import net.tracenet.app.data.db.LookupEntity
import net.tracenet.app.registry.RegistryRowStatus
import net.tracenet.app.ui.components.AsciiProgressBar
import net.tracenet.app.ui.components.ChipTone
import net.tracenet.app.ui.components.StatusChip
import net.tracenet.app.ui.components.TerminalButton
import net.tracenet.app.ui.components.TerminalEmptyState
import net.tracenet.app.ui.components.TerminalErrorBlock
import net.tracenet.app.ui.components.TerminalInputField
import net.tracenet.app.ui.components.TerminalModalSheet
import net.tracenet.app.ui.components.TerminalPanel
import net.tracenet.app.ui.components.TerminalResultRow
import net.tracenet.app.ui.theme.LocalTraceColors
import net.tracenet.app.ui.theme.TraceNetTheme
import net.tracenet.app.viewmodel.HistoryFilter
import net.tracenet.app.viewmodel.HistoryUiState
import net.tracenet.app.viewmodel.LogUiState
import net.tracenet.app.viewmodel.RegistryUiState
import net.tracenet.app.viewmodel.SettingsUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    uiState: HistoryUiState,
    onQueryChanged: (String) -> Unit,
    onFilterChanged: (HistoryFilter) -> Unit,
    onSelectLookup: (LookupEntity) -> Unit,
    onDeleteLookup: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TerminalPanel {
            TerminalInputField(
                value = uiState.query,
                onValueChange = onQueryChanged,
                label = "FILTER BUFFER",
                placeholder = stringResource(R.string.history_search_hint),
                testTag = "history_search_input"
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HistoryFilter.entries.forEach { f ->
                    val selected = f == uiState.filter
                    val label = when (f) {
                        HistoryFilter.ALL -> stringResource(R.string.history_filter_all)
                        HistoryFilter.EXACT -> stringResource(R.string.history_filter_exact)
                        HistoryFilter.APPROX -> stringResource(R.string.history_filter_approx)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) colors.primary.copy(alpha = 0.22f) else colors.glassDeep.copy(alpha = 0.6f))
                            .border(1.dp, if (selected) colors.glassHighlight.copy(alpha = 0.55f) else colors.border.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .clickable { onFilterChanged(f) }
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) colors.glassHighlight else colors.textMuted
                        )
                    }
                }
            }
        }

        if (uiState.items.isEmpty()) {
            TerminalEmptyState(hint = stringResource(R.string.history_empty_hint))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(uiState.items, key = { it.id }) { item ->
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                onDeleteLookup(item.id)
                                true
                            } else {
                                false
                            }
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(colors.danger.copy(alpha = 0.22f))
                                    .border(1.dp, colors.danger.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = stringResource(R.string.cd_delete),
                                    tint = colors.danger,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    ) {
                        TerminalPanel(
                            modifier = Modifier.clickable { onSelectLookup(item) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "> ${item.e164}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.text
                                    )
                                    Text(
                                        text = "${item.carrier} // SCORE ${item.footprintScore}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textMuted
                                    )
                                }
                                StatusChip(
                                    label = if (item.isExact) "EXACT" else "APPROX",
                                    tone = if (item.isExact) ChipTone.FOUND else ChipTone.WARN
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LogScreen(
    uiState: LogUiState,
    onQueryChanged: (String) -> Unit,
    onRequestExportText: suspend () -> String,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    var exportStatus by remember { mutableStateOf<String?>(null) }

    val safLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = onRequestExportText()
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    exportStatus = "> EXPORTED LOG BUFFER TO .TXT"
                }.onFailure {
                    exportStatus = "> ERR: ${it.message}"
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TerminalPanel {
            TerminalInputField(
                value = uiState.query,
                onValueChange = onQueryChanged,
                label = "GREP AUDIT BUFFER",
                placeholder = stringResource(R.string.log_search_hint),
                testTag = "log_search_input"
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.log_immutable_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                TerminalButton(
                    label = stringResource(R.string.log_export_btn),
                    onClick = { safLauncher.launch("tracenet_audit_log.txt") },
                    testTag = "log_export_button"
                )
            }
            if (exportStatus != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = exportStatus.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary
                )
            }
        }

        if (uiState.entries.isEmpty()) {
            TerminalEmptyState(hint = stringResource(R.string.log_empty_hint))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(uiState.entries, key = { it.id }) { entry ->
                    TerminalPanel {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "[${timeFmt.format(Date(entry.timestamp))}] ${entry.module} // ${entry.adapterId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                modifier = Modifier.weight(1f)
                            )
                            StatusChip(
                                label = entry.status,
                                tone = mapStatusToTone(entry.status)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "> (${entry.target}) ${entry.message}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.text
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RegistryScreen(
    uiState: RegistryUiState,
    onHotReload: () -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onPasteRows: (String) -> Unit,
    onApplyEditorJson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    var showPasteModal by remember { mutableStateOf(false) }
    var showEditorModal by remember { mutableStateOf(false) }
    var pasteBuffer by remember { mutableStateOf("") }
    var editorBuffer by remember(uiState.exportedJson) { mutableStateOf(uiState.exportedJson) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                TerminalPanel(title = "REGISTRY.JSON // ADAPTER ENGINE") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TerminalButton(
                            label = stringResource(R.string.registry_reload_btn),
                            onClick = onHotReload,
                            testTag = "registry_reload_button"
                        )
                        TerminalButton(
                            label = stringResource(R.string.registry_paste_btn),
                            onClick = { showPasteModal = true },
                            accentColor = colors.info,
                            testTag = "registry_paste_button"
                        )
                        if (BuildConfig.DEBUG) {
                            TerminalButton(
                                label = stringResource(R.string.registry_editor_btn),
                                onClick = { showEditorModal = true },
                                accentColor = colors.warn,
                                testTag = "registry_editor_button"
                            )
                        }
                    }
                    if (uiState.pasteFeedback != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.pasteFeedback,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.primary
                        )
                    }
                    if (uiState.editorFeedback != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.editorFeedback,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.warn
                        )
                    }
                }
            }

            items(uiState.rows, key = { it.id }) { row ->
                TerminalPanel(
                    modifier = Modifier.testTag("registry_row_${row.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = row.id,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.text
                                )
                                StatusChip(
                                    label = row.status.name,
                                    tone = when (row.status) {
                                        RegistryRowStatus.READY -> ChipTone.READY
                                        RegistryRowStatus.NO_KEY -> ChipTone.NO_KEY
                                        RegistryRowStatus.DISABLED -> ChipTone.DISABLED
                                        RegistryRowStatus.INVALID -> ChipTone.INVALID
                                    }
                                )
                            }
                            Text(
                                text = "PLATFORM=${row.platformName} // ${row.notes}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted
                            )
                            if (row.errorDetail != null) {
                                Text(
                                    text = "> ERR: ${row.errorDetail}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.danger
                                )
                            }
                        }
                        Switch(
                            checked = row.spec?.enabled ?: false,
                            onCheckedChange = { onToggleEnabled(row.id, it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onPrimaryInverted,
                                checkedTrackColor = colors.primary,
                                uncheckedThumbColor = colors.textMuted,
                                uncheckedTrackColor = colors.bgRoot
                            )
                        )
                    }
                }
            }
        }

        TerminalModalSheet(
            visible = showPasteModal,
            title = stringResource(R.string.registry_paste_title),
            onDismiss = { showPasteModal = false }
        ) {
            TerminalInputField(
                value = pasteBuffer,
                onValueChange = { pasteBuffer = it },
                label = "JSON ARRAY [...]",
                placeholder = "[{\"id\":\"my_hlr\",\"platform\":\"carrier_hlr\",...}]",
                singleLine = false,
                minLines = 6,
                maxLines = 10,
                testTag = "registry_paste_input"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TerminalButton(
                    label = stringResource(R.string.registry_apply_btn),
                    onClick = {
                        onPasteRows(pasteBuffer)
                        showPasteModal = false
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "registry_paste_apply_button"
                )
                TerminalButton(
                    label = stringResource(R.string.registry_close_btn),
                    onClick = { showPasteModal = false },
                    accentColor = colors.textMuted,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        TerminalModalSheet(
            visible = showEditorModal,
            title = "DEBUG REGISTRY JSON EDITOR",
            onDismiss = { showEditorModal = false }
        ) {
            TerminalInputField(
                value = editorBuffer,
                onValueChange = { editorBuffer = it },
                label = "REGISTRY.JSON OVERRIDE",
                placeholder = "[ ... ]",
                singleLine = false,
                minLines = 8,
                maxLines = 12,
                testTag = "registry_editor_input"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TerminalButton(
                    label = stringResource(R.string.registry_apply_btn),
                    onClick = {
                        onApplyEditorJson(editorBuffer)
                        showEditorModal = false
                    },
                    modifier = Modifier.weight(1f)
                )
                TerminalButton(
                    label = stringResource(R.string.registry_close_btn),
                    onClick = { showEditorModal = false },
                    accentColor = colors.textMuted,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onSaveConfig: (Int, Int, Int, String, String) -> Unit,
    onToggleAdapter: (String, Boolean) -> Unit,
    onSaveSecretKey: (String, String) -> Unit,
    onSelectThemeMode: (net.tracenet.app.ui.theme.AppThemeMode) -> Unit = {},
    onOpenRegistry: () -> Unit,
    onOpenConsent: () -> Unit,
    onOpenPaywall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    var cacheTtl by remember(uiState.settings) { mutableStateOf(uiState.settings.defaultCacheTtlMin.toString()) }
    var traceDays by remember(uiState.settings) { mutableStateOf(uiState.settings.traceRetentionDays.toString()) }
    var rawDays by remember(uiState.settings) { mutableStateOf(uiState.settings.rawJsonRetentionDays.toString()) }
    var signaling by remember(uiState.signalingUrl) { mutableStateOf(uiState.signalingUrl) }
    var traceBase by remember(uiState.traceBaseUrl) { mutableStateOf(uiState.traceBaseUrl) }
    var keyEnvName by remember { mutableStateOf("HLR_API_KEY") }
    var keyEnvSecret by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = stringResource(R.string.settings_theme_title)) {
                Text(
                    text = stringResource(R.string.settings_theme_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    net.tracenet.app.ui.theme.AppThemeMode.entries.forEach { mode ->
                        val selected = uiState.themeMode == mode
                        val chipShape = RoundedCornerShape(14.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .clip(chipShape)
                                .background(
                                    if (selected) colors.primary.copy(alpha = 0.24f) else colors.glassDeep.copy(alpha = 0.55f)
                                )
                                .border(
                                    1.dp,
                                    if (selected) colors.primary else colors.border.copy(alpha = 0.45f),
                                    chipShape
                                )
                                .clickable { onSelectThemeMode(mode) }
                                .testTag("theme_mode_${mode.storageKey.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when (mode) {
                                    net.tracenet.app.ui.theme.AppThemeMode.DYNAMIC_AUTO -> stringResource(R.string.theme_mode_dynamic)
                                    net.tracenet.app.ui.theme.AppThemeMode.ARCTIC_DARK -> stringResource(R.string.theme_mode_dark)
                                    net.tracenet.app.ui.theme.AppThemeMode.ARCTIC_LIGHT -> stringResource(R.string.theme_mode_light)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) colors.primary else colors.textMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        item {
            TerminalPanel(title = stringResource(R.string.settings_ttl_title)) {
                Text(
                    text = stringResource(R.string.settings_retention_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primaryDim
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TerminalInputField(
                        value = cacheTtl,
                        onValueChange = { cacheTtl = it },
                        label = "CACHE TTL (MIN)",
                        placeholder = "360",
                        modifier = Modifier.weight(1f)
                    )
                    TerminalInputField(
                        value = traceDays,
                        onValueChange = { traceDays = it },
                        label = "TRACE (DAYS)",
                        placeholder = "90",
                        modifier = Modifier.weight(1f)
                    )
                    TerminalInputField(
                        value = rawDays,
                        onValueChange = { rawDays = it },
                        label = "RAW JSON (D)",
                        placeholder = "30",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                TerminalInputField(
                    value = signaling,
                    onValueChange = { signaling = it },
                    label = stringResource(R.string.settings_signaling_label),
                    placeholder = "wss://echo.websocket.events"
                )
                Spacer(modifier = Modifier.height(8.dp))
                TerminalInputField(
                    value = traceBase,
                    onValueChange = { traceBase = it },
                    label = stringResource(R.string.settings_trace_base_label),
                    placeholder = "https://tracenet.local/t/"
                )
                Spacer(modifier = Modifier.height(10.dp))
                TerminalButton(
                    label = stringResource(R.string.settings_save_btn),
                    onClick = {
                        onSaveConfig(
                            cacheTtl.toIntOrNull() ?: 360,
                            traceDays.toIntOrNull() ?: 90,
                            rawDays.toIntOrNull() ?: 30,
                            signaling,
                            traceBase
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "settings_save_button"
                )
                if (uiState.saveBanner != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = uiState.saveBanner, style = MaterialTheme.typography.bodyMedium, color = colors.primary)
                }
            }
        }

        item {
            val presetKeys = listOf(
                "RAPIDAPI_WA_KEY",
                "HLR_API_KEY",
                "TRUECALLER_API_KEY",
                "GEOIP_API_KEY",
                "CNIC_REVERSE_API_KEY"
            )
            TerminalPanel(title = "ENCRYPTED KEY VAULT · RUNTIME KEY_ENV") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presetKeys.forEach { preset ->
                        val active = keyEnvName == preset
                        val chipShape = RoundedCornerShape(50)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(chipShape)
                                .background(
                                    if (active) colors.primary.copy(alpha = 0.90f)
                                    else colors.glassDeep.copy(alpha = 0.65f)
                                )
                                .border(
                                    1.dp,
                                    if (active) colors.glassHighlight else colors.border.copy(alpha = 0.45f),
                                    chipShape
                                )
                                .clickable { keyEnvName = preset }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("key_preset_$preset")
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) colors.onPrimaryInverted else colors.textMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                TerminalInputField(
                    value = keyEnvName,
                    onValueChange = { keyEnvName = it },
                    label = "KEY_ENV NAME",
                    placeholder = "RAPIDAPI_WA_KEY"
                )
                Spacer(modifier = Modifier.height(8.dp))
                TerminalInputField(
                    value = keyEnvSecret,
                    onValueChange = { keyEnvSecret = it },
                    label = "SECRET VALUE (AES-256 KEYSTORE)",
                    placeholder = "paste api key"
                )
                Spacer(modifier = Modifier.height(8.dp))
                TerminalButton(
                    label = "STORE ENCRYPTED KEY",
                    onClick = {
                        onSaveSecretKey(keyEnvName, keyEnvSecret)
                        keyEnvSecret = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "settings_save_secret_button"
                )
            }
        }

        item {
            TerminalPanel(title = "PANELS & GOVERNANCE") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TerminalButton(
                        label = stringResource(R.string.settings_registry_btn),
                        onClick = onOpenRegistry,
                        accentColor = colors.warn,
                        testTag = "settings_open_registry_button"
                    )
                    TerminalButton(
                        label = stringResource(R.string.settings_consent_btn),
                        onClick = onOpenConsent,
                        accentColor = colors.info
                    )
                    TerminalButton(
                        label = stringResource(R.string.settings_paywall_btn),
                        onClick = onOpenPaywall,
                        accentColor = colors.primary
                    )
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.settings_adapters_title),
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary
            )
        }

        items(uiState.rows, key = { it.id }) { row ->
            TerminalPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = row.id, style = MaterialTheme.typography.bodyLarge, color = colors.text)
                        Text(text = row.status.name, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                    }
                    Switch(
                        checked = row.spec?.enabled ?: false,
                        onCheckedChange = { onToggleAdapter(row.id, it) }
                    )
                }
            }
        }
    }
}

@Composable
fun ConsentScreen(
    onAccept: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val rationales = listOf(
        stringResource(R.string.consent_location_title) to stringResource(R.string.consent_location_desc),
        stringResource(R.string.consent_sms_title) to stringResource(R.string.consent_sms_desc),
        stringResource(R.string.consent_audio_title) to stringResource(R.string.consent_audio_desc),
        stringResource(R.string.consent_vpn_title) to stringResource(R.string.consent_vpn_desc)
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TerminalPanel(title = stringResource(R.string.consent_title)) {
                Text(
                    text = "> DATA MINIMIZATION: ALL PII ENCRYPTED AT REST VIA SQLCIPHER & ANDROID KEYSTORE. TRACE RECORDS PURGED AT 90D; RAW JSON AT 30D.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.text
                )
            }
        }
        items(rationales) { (title, desc) ->
            TerminalPanel(title = title) {
                Text(
                    text = "> $desc",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            }
        }
        item {
            TerminalButton(
                label = stringResource(R.string.consent_accept_btn),
                onClick = onAccept,
                modifier = Modifier.fillMaxWidth(),
                testTag = "consent_accept_button"
            )
        }
    }
}

@Composable
fun PaywallScreen(
    activePlan: String,
    quotaUsed: Int,
    onSelectPlan: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val plans = listOf(
        Triple("FREE", 25, "Local HLR prefix DB, Registry BYO-Keys, 668 Flow, Audit Log"),
        Triple("PRO", 250, "Parallel batch concurrency, Live 60s Trace Polling, IP ASN heuristics"),
        Triple("REDCELL", 2000, "Unlimited local buffer, Debug JSON registry editor, Full SAF audit export")
    )
    val maxQuota = plans.firstOrNull { it.first == activePlan }?.second ?: 25
    val ratio = (quotaUsed.toFloat() / maxQuota.toFloat()).coerceIn(0f, 1f)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = stringResource(R.string.paywall_title)) {
                Text(
                    text = stringResource(R.string.paywall_quota_title) + ": $quotaUsed / $maxQuota",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text
                )
                Spacer(modifier = Modifier.height(8.dp))
                AsciiProgressBar(progress = ratio)
            }
        }
        items(plans) { (planName, quota, desc) ->
            val isActive = planName == activePlan
            TerminalPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$planName // $quota REQ/DAY",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isActive) colors.primary else colors.text
                    )
                    if (isActive) {
                        StatusChip(label = stringResource(R.string.paywall_active_badge), tone = ChipTone.FOUND)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = "> $desc", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                Spacer(modifier = Modifier.height(10.dp))
                TerminalButton(
                    label = if (isActive) stringResource(R.string.paywall_active_badge) else stringResource(R.string.paywall_select_btn),
                    onClick = { onSelectPlan(planName) },
                    enabled = !isActive,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "paywall_select_$planName"
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HistoryScreenPreview() {
    TraceNetTheme {
        HistoryScreen(
            uiState = HistoryUiState(),
            onQueryChanged = {},
            onFilterChanged = {},
            onSelectLookup = {},
            onDeleteLookup = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun LogScreenPreview() {
    TraceNetTheme {
        LogScreen(
            uiState = LogUiState(),
            onQueryChanged = {},
            onRequestExportText = { "" }
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun RegistryScreenPreview() {
    TraceNetTheme {
        RegistryScreen(
            uiState = RegistryUiState(),
            onHotReload = {},
            onToggleEnabled = { _, _ -> },
            onPasteRows = {},
            onApplyEditorJson = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    TraceNetTheme {
        SettingsScreen(
            uiState = SettingsUiState(),
            onSaveConfig = { _, _, _, _, _ -> },
            onToggleAdapter = { _, _ -> },
            onSaveSecretKey = { _, _ -> },
            onOpenRegistry = {},
            onOpenConsent = {},
            onOpenPaywall = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ConsentScreenPreview() {
    TraceNetTheme { ConsentScreen(onAccept = {}) }
}

@Preview(showBackground = true)
@Composable
private fun PaywallScreenPreview() {
    TraceNetTheme {
        PaywallScreen(activePlan = "FREE", quotaUsed = 4, onSelectPlan = {})
    }
}
