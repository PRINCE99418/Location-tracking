package net.tracenet.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.delay
import net.tracenet.app.data.db.LookupEntity
import net.tracenet.app.domain.CountryDialOption
import net.tracenet.app.domain.PhoneNormalizer
import net.tracenet.app.ui.components.AsciiProgressBar
import net.tracenet.app.ui.components.StatusChip
import net.tracenet.app.ui.components.ChipTone
import net.tracenet.app.ui.components.TerminalButton
import net.tracenet.app.ui.components.TerminalEmptyState
import net.tracenet.app.ui.components.TerminalErrorBlock
import net.tracenet.app.ui.components.TerminalPanel
import net.tracenet.app.ui.components.TerminalInputField
import net.tracenet.app.ui.theme.LocalTraceColors
import net.tracenet.app.ui.theme.TraceNetTheme
import net.tracenet.app.viewmodel.PipelineUiState
import net.tracenet.app.viewmodel.ScanUiState

@Composable
fun BootGateScreen(
    onEnterTerminal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val bootLines = listOf(
        stringResource(R.string.boot_line_1),
        stringResource(R.string.boot_line_2),
        stringResource(R.string.boot_line_3),
        stringResource(R.string.boot_line_4),
        stringResource(R.string.boot_line_5),
        stringResource(R.string.boot_line_6),
        stringResource(R.string.boot_line_7)
    )
    var canSkip by remember { mutableStateOf(false) }
    var typedCharCount by remember { mutableIntStateOf(0) }
    val fullScript = remember(bootLines) { bootLines.joinToString("\n") }
    val bootComplete = typedCharCount >= fullScript.length

    LaunchedEffect(Unit) {
        delay(400L)
        canSkip = true
    }

    LaunchedEffect(fullScript) {
        for (i in 1..fullScript.length) {
            typedCharCount = i
            delay(18L)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (canSkip || bootComplete) {
                    onEnterTerminal()
                }
            }
            .testTag("boot_gate_root")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            net.tracenet.app.ui.components.TerminalPanel(
                title = "TRACENET // INTELLIGENCE STUDIO"
            ) {
                Text(
                    text = fullScript.take(typedCharCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.text
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (bootComplete) {
                    Text(
                        text = stringResource(R.string.boot_press_any_key),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text(
                    text = stringResource(R.string.boot_skip_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
    }
}

@Composable
private fun MatrixRainLayer(
    colorArgb: Int,
    modifier: Modifier = Modifier
) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(85L)
            tick++
        }
    }
    val glyphChars = remember { "01ABCDEF#$%*@9XZ".toCharArray() }
    Canvas(modifier = modifier) {
        val cols = 18
        val colWidth = size.width / cols
        val paint = android.graphics.Paint().apply {
            color = colorArgb
            textSize = 28f
            typeface = android.graphics.Typeface.MONOSPACE
            isAntiAlias = true
        }
        drawIntoCanvas { canvas ->
            for (c in 0 until cols) {
                val headRow = ((tick + c * 5) % 28)
                for (r in 0..8) {
                    val y = (headRow - r) * 42f
                    if (y in 0f..size.height) {
                        val glyph = glyphChars[(tick + c + r * 3) % glyphChars.size].toString()
                        canvas.nativeCanvas.drawText(glyph, c * colWidth + 10f, y, paint)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScanScreen(
    uiState: ScanUiState,
    onPhoneChanged: (String) -> Unit,
    onCountrySelected: (CountryDialOption) -> Unit,
    onRunLookup: () -> Unit,
    onOpenRecent: (LookupEntity) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenRegistry: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenIpIntel: () -> Unit,
    onOpenCall: () -> Unit,
    onOpenPaywall: () -> Unit,
    onOpenNetRecon: () -> Unit = {},
    onOpenBatchScan: () -> Unit = {},
    onOpenCliShell: () -> Unit = {},
    onOpenOsintHub: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val liveParse = remember(uiState.phoneInput, uiState.selectedCountry) {
        if (uiState.phoneInput.isBlank()) null
        else PhoneNormalizer.normalize(uiState.phoneInput, uiState.selectedCountry.dialCode).getOrNull()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = stringResource(R.string.scan_banner_title)) {
                Text(
                    text = stringResource(R.string.scan_country_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PhoneNormalizer.supportedCountries.forEach { country ->
                        val selected = country.iso == uiState.selectedCountry.iso
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) colors.primary.copy(alpha = 0.22f) else colors.glassDeep.copy(alpha = 0.6f))
                                .border(1.dp, if (selected) colors.glassHighlight.copy(alpha = 0.55f) else colors.border.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .clickable { onCountrySelected(country) }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                                .testTag("country_chip_${country.iso}")
                        ) {
                            Text(
                                text = "${country.iso} ${country.dialCode}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colors.primary else colors.textMuted
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                TerminalInputField(
                    value = uiState.phoneInput,
                    onValueChange = onPhoneChanged,
                    label = stringResource(R.string.scan_input_label),
                    placeholder = stringResource(R.string.scan_input_hint),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(onSearch = { onRunLookup() }),
                    testTag = "scan_phone_input"
                )

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TerminalButton(
                        label = stringResource(R.string.scan_paste_btn),
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty().trim()
                            if (clip.isNotBlank()) onPhoneChanged(clip)
                        },
                        accentColor = colors.info,
                        modifier = Modifier.weight(1f),
                        testTag = "scan_paste_button"
                    )
                    TerminalButton(
                        label = stringResource(R.string.scan_clear_btn),
                        onClick = { onPhoneChanged("") },
                        accentColor = colors.textMuted,
                        modifier = Modifier.weight(1f),
                        testTag = "scan_clear_button"
                    )
                }

                if (liveParse != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.glassDeep.copy(alpha = 0.66f))
                            .border(1.dp, colors.primaryDim.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "> PARSED: ${liveParse.e164} // ${liveParse.countryIso} // ${liveParse.approxCarrier}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary
                        )
                    }
                }

                if (uiState.errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(
                        message = stringResource(R.string.error_invalid_e164),
                        modifier = Modifier.testTag("scan_error_block")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                TerminalButton(
                    label = stringResource(R.string.scan_run_lookup),
                    onClick = onRunLookup,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "scan_run_lookup_button"
                )
            }
        }

        item {
            TerminalPanel(title = "TACTICAL MODULE MATRIX") {
                val matrixRows = listOf(
                    Triple(stringResource(R.string.scan_quick_osint), colors.primary, "quick_osint_button") to onOpenOsintHub,
                    Triple(stringResource(R.string.scan_quick_recon), colors.info, "quick_recon_button") to onOpenNetRecon,
                    Triple(stringResource(R.string.scan_quick_batch), colors.warn, "quick_batch_button") to onOpenBatchScan,
                    Triple(stringResource(R.string.scan_quick_cli), colors.info, "quick_cli_button") to onOpenCliShell,
                    Triple(stringResource(R.string.scan_quick_ip), colors.primary, "quick_ip_button") to onOpenIpIntel,
                    Triple(stringResource(R.string.scan_quick_call), colors.primary, "quick_call_button") to onOpenCall,
                    Triple(stringResource(R.string.scan_quick_history), colors.text, "quick_history_button") to onOpenHistory,
                    Triple(stringResource(R.string.scan_quick_registry), colors.warn, "quick_registry_button") to onOpenRegistry,
                    Triple(stringResource(R.string.scan_quick_settings), colors.textMuted, "quick_settings_button") to onOpenSettings,
                    Triple(stringResource(R.string.scan_quick_plans), colors.info, "quick_plans_button") to onOpenPaywall
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    matrixRows.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { (meta, action) ->
                                TerminalButton(
                                    label = meta.first,
                                    onClick = action,
                                    accentColor = meta.second,
                                    modifier = Modifier.weight(1f),
                                    testTag = meta.third
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.scan_recent_buffer),
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary
            )
        }

        if (uiState.recentLookups.isEmpty()) {
            item {
                TerminalEmptyState(hint = stringResource(R.string.scan_empty_hint))
            }
        } else {
            items(uiState.recentLookups, key = { it.id }) { item ->
                TerminalPanel(
                    modifier = Modifier
                        .clickable { onOpenRecent(item) }
                        .testTag("recent_lookup_${item.id}")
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
                        Spacer(modifier = Modifier.width(8.dp))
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

@Composable
fun PipelineScreen(
    state: PipelineUiState,
    onOpenResult: () -> Unit,
    onAbort: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenWaOsint: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TerminalPanel(
            title = if (state.isComplete) {
                stringResource(R.string.pipeline_complete)
            } else {
                stringResource(R.string.pipeline_running)
            }
        ) {
            Text(
                text = "TARGET: ${state.targetE164}",
                style = MaterialTheme.typography.titleMedium,
                color = colors.text
            )
            Spacer(modifier = Modifier.height(10.dp))
            AsciiProgressBar(progress = state.progress)
            if (state.errorBanner != null) {
                Spacer(modifier = Modifier.height(10.dp))
                TerminalErrorBlock(message = state.errorBanner)
            }
        }

        TerminalPanel(
            title = "LIVE TELEMETRY STREAM",
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(state.logs) { line ->
                    val lineColor = when {
                        line.contains("FOUND") || line.contains("READY") ||
                            line.contains("LINK_READY") || line.contains("DONE") -> colors.primary
                        line.contains("[OPT]") || line.contains("[TIP]") ||
                            line.contains("NO_KEY") || line.contains("DISABLED") -> colors.info
                        line.contains("BLOCKED") || line.contains("WARN") || line.contains("SKIPPED") -> colors.warn
                        line.contains("ERR") || line.contains("LIMIT") || line.contains("TIMEOUT") -> colors.danger
                        else -> colors.text
                    }
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium,
                        color = lineColor
                    )
                }
            }
        }

        if (state.isRunning) {
            TerminalButton(
                label = stringResource(R.string.pipeline_abort),
                onClick = onAbort,
                accentColor = colors.danger,
                modifier = Modifier.fillMaxWidth(),
                testTag = "pipeline_abort_button"
            )
        }
        if (state.isComplete) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TerminalButton(
                    label = stringResource(R.string.pipeline_open_result),
                    onClick = onOpenResult,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "pipeline_open_result_button"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TerminalButton(
                        label = "WA OSINT",
                        onClick = onOpenWaOsint,
                        accentColor = colors.info,
                        modifier = Modifier.weight(1f),
                        testTag = "pipeline_open_wa_osint_button"
                    )
                    TerminalButton(
                        label = "CONFIGURE KEYS",
                        onClick = onOpenSettings,
                        accentColor = colors.border,
                        modifier = Modifier.weight(1f),
                        testTag = "pipeline_configure_keys_button"
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BootGatePreview() {
    TraceNetTheme { BootGateScreen(onEnterTerminal = {}) }
}

@Preview(showBackground = true)
@Composable
private fun ScanScreenPreview() {
    TraceNetTheme {
        ScanScreen(
            uiState = ScanUiState(phoneInput = "+923001234567"),
            onPhoneChanged = {},
            onCountrySelected = {},
            onRunLookup = {},
            onOpenRecent = {},
            onOpenHistory = {},
            onOpenRegistry = {},
            onOpenSettings = {},
            onOpenIpIntel = {},
            onOpenCall = {},
            onOpenPaywall = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PipelineScreenPreview() {
    TraceNetTheme {
        PipelineScreen(
            state = PipelineUiState(
                targetE164 = "+923001234567",
                progress = 0.52f,
                isRunning = true,
                logs = listOf("> [M1] carrier_hlr -> NO_KEY", "> [M2] whatsapp -> NO_KEY")
            ),
            onOpenResult = {},
            onAbort = {}
        )
    }
}
