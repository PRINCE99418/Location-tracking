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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import net.tracenet.app.domain.DnsRecord
import net.tracenet.app.domain.NetReconReport
import net.tracenet.app.domain.PhoneNormalizer
import net.tracenet.app.domain.RdapResult
import net.tracenet.app.domain.TlsProbeResult
import net.tracenet.app.ui.components.AsciiProgressBar
import net.tracenet.app.ui.components.ChipTone
import net.tracenet.app.ui.components.StatusChip
import net.tracenet.app.ui.components.TerminalButton
import net.tracenet.app.ui.components.TerminalEmptyState
import net.tracenet.app.ui.components.TerminalErrorBlock
import net.tracenet.app.ui.components.TerminalInputField
import net.tracenet.app.ui.components.TerminalPanel
import net.tracenet.app.ui.components.TerminalResultRow
import net.tracenet.app.ui.theme.LocalTraceColors
import net.tracenet.app.ui.theme.TraceNetTheme
import net.tracenet.app.viewmodel.BatchRowResult
import net.tracenet.app.viewmodel.BatchScanUiState
import net.tracenet.app.viewmodel.CliConsoleUiState
import net.tracenet.app.viewmodel.CliLine
import net.tracenet.app.viewmodel.CliLineTone
import net.tracenet.app.viewmodel.NetReconUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetReconScreen(
    uiState: NetReconUiState,
    onDomainChanged: (String) -> Unit,
    onRunProbe: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = "NET_RECON // LIVE DNS + TLS + RDAP") {
                TerminalInputField(
                    value = uiState.domainInput,
                    onValueChange = onDomainChanged,
                    label = stringResource(R.string.recon_domain_label),
                    placeholder = "cloudflare.com",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onRunProbe(null) }),
                    testTag = "recon_domain_input"
                )

                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("cloudflare.com", "github.com", "1.1.1.1").forEach { sample ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(colors.glassDeep.copy(alpha = 0.65f))
                                .border(1.dp, colors.border.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .clickable { onRunProbe(sample) }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                                .testTag("recon_preset_$sample")
                        ) {
                            Text(
                                text = sample,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.info
                            )
                        }
                    }
                }

                if (uiState.errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(message = uiState.errorMessage)
                }

                Spacer(modifier = Modifier.height(10.dp))
                TerminalButton(
                    label = if (uiState.isBusy) "[ PROBING TARGET... ]" else stringResource(R.string.recon_run_btn),
                    onClick = { onRunProbe(null) },
                    enabled = !uiState.isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "recon_run_button"
                )
            }
        }

        val report = uiState.report
        if (report == null) {
            item {
                TerminalEmptyState(hint = "> ENTER ANY DOMAIN OR IP FOR KEYLESS DNS, TLS & RDAP RECON")
            }
        } else {
            val tls = report.tls
            if (tls != null) {
                item {
                    TerminalPanel(title = "TLS / HTTPS HANDSHAKE (${report.elapsedMs}MS)") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusChip(
                                label = if (tls.reachable) "HTTPS ${tls.httpStatus}" else "UNREACHABLE",
                                tone = if (tls.reachable) ChipTone.FOUND else ChipTone.LIMIT
                            )
                            StatusChip(
                                label = if (tls.hstsPresent) "HSTS ON" else "NO HSTS",
                                tone = if (tls.hstsPresent) ChipTone.FOUND else ChipTone.WARN
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TerminalResultRow(key = "TLS VER", value = tls.tlsVersion)
                        TerminalResultRow(key = "CIPHER", value = tls.cipherSuite)
                        TerminalResultRow(key = "SERVER", value = tls.serverHeader)
                        TerminalResultRow(key = "CERT SUBJ", value = tls.certSubject)
                        TerminalResultRow(key = "ISSUER", value = tls.certIssuer)
                        TerminalResultRow(key = "EXPIRY", value = tls.certExpiry)
                        if (tls.error != null) {
                            TerminalErrorBlock(message = "> TLS ERR: ${tls.error}")
                        }
                    }
                }
            }

            val headersAudit = tls?.headersAudit
            if (headersAudit != null) {
                item {
                    val gradeTone = when (headersAudit.grade) {
                        "A", "B" -> ChipTone.FOUND
                        "C" -> ChipTone.INFO
                        "D" -> ChipTone.WARN
                        else -> ChipTone.LIMIT
                    }
                    TerminalPanel(title = "HTTP SECURITY HEADERS AUDIT") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusChip(label = "GRADE: ${headersAudit.grade}", tone = gradeTone)
                            Text(
                                text = "SCORE: ${headersAudit.score}/100 (${headersAudit.present.size}/6)",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        headersAudit.present.forEach { (hdr, value) ->
                            TerminalResultRow(key = "[OK] $hdr", value = value)
                        }
                        headersAudit.missing.forEach { hdr ->
                            TerminalResultRow(key = "[MISS] $hdr", value = "NOT SET")
                        }
                    }
                }
            }

            if (report.ptrRecords.isNotEmpty()) {
                item {
                    TerminalPanel(title = "REVERSE DNS (PTR RECORDS)") {
                        report.ptrRecords.forEach { ptr ->
                            TerminalResultRow(key = "PTR", value = ptr)
                        }
                    }
                }
            }

            val rdap = report.rdap
            if (rdap != null) {
                item {
                    TerminalPanel(title = "RDAP / REGISTRATION RECORD") {
                        TerminalResultRow(key = "NAME", value = rdap.name)
                        TerminalResultRow(key = "HANDLE", value = rdap.handle)
                        TerminalResultRow(key = "REGISTRAR", value = rdap.registrarOrOrg)
                        if (rdap.country.isNotBlank()) {
                            TerminalResultRow(key = "COUNTRY", value = rdap.country)
                        }
                        if (rdap.statuses.isNotEmpty()) {
                            TerminalResultRow(key = "STATUS", value = rdap.statuses.joinToString(", "))
                        }
                    }
                }
            }

            item {
                TerminalPanel(title = "DNS RECORDS (${report.dnsRecords.size})") {
                    if (report.dnsRecords.isEmpty()) {
                        Text(
                            text = "> NO DNS RECORDS RETURNED",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    } else {
                        report.dnsRecords.forEach { rec ->
                            TerminalResultRow(
                                key = "${rec.type} (${rec.ttl}s)",
                                value = rec.data
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchScanScreen(
    uiState: BatchScanUiState,
    onInputChanged: (String) -> Unit,
    onDefaultCountryChanged: (String) -> Unit,
    onImportText: (String) -> Unit,
    onRunBatch: () -> Unit,
    onOpenResult: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current

    val txtImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { content ->
                onImportText(content)
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = "BATCH_SCAN // MULTI-NUMBER PIPELINE") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PhoneNormalizer.supportedCountries.take(5).forEach { country ->
                        val selected = country.dialCode == uiState.defaultCountryCode
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) colors.primary.copy(alpha = 0.22f) else colors.glassDeep.copy(alpha = 0.6f))
                                .border(1.dp, if (selected) colors.glassHighlight.copy(alpha = 0.55f) else colors.border.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .clickable { onDefaultCountryChanged(country.dialCode) }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "${country.iso} ${country.dialCode}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colors.primary else colors.textMuted
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                TerminalInputField(
                    value = uiState.inputLines,
                    onValueChange = onInputChanged,
                    label = stringResource(R.string.batch_input_label),
                    placeholder = "+923001234567\n+923121234567\n+14155552671",
                    singleLine = false,
                    minLines = 4,
                    maxLines = 8,
                    testTag = "batch_lines_input"
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TerminalButton(
                        label = stringResource(R.string.batch_import_btn),
                        onClick = { txtImporter.launch(arrayOf("text/plain", "*/*")) },
                        accentColor = colors.info,
                        modifier = Modifier.weight(1f),
                        testTag = "batch_import_button"
                    )
                    TerminalButton(
                        label = if (uiState.isRunning) "[ RUNNING... ]" else stringResource(R.string.batch_run_btn),
                        onClick = onRunBatch,
                        enabled = !uiState.isRunning,
                        modifier = Modifier.weight(1f),
                        testTag = "batch_run_button"
                    )
                }

                if (uiState.isRunning || uiState.progress > 0f) {
                    Spacer(modifier = Modifier.height(10.dp))
                    AsciiProgressBar(progress = uiState.progress)
                }
                if (uiState.statusLine.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = uiState.statusLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.primary
                    )
                }
            }
        }

        if (uiState.results.isEmpty()) {
            item {
                TerminalEmptyState(hint = "> PASTE UP TO 25 NUMBERS OR IMPORT A .TXT LIST TO SCAN")
            }
        } else {
            items(uiState.results) { row ->
                TerminalPanel(
                    modifier = Modifier
                        .let {
                            if (row.status != "INVALID") it.clickable { onOpenResult(row.normalizedE164) } else it
                        }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "> ${row.normalizedE164}",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.text
                            )
                            Text(
                                text = "${row.countryIso} // ${row.carrier} // RISK ${row.riskScore}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusChip(label = row.status, tone = mapStatusToTone(row.status))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CliConsoleScreen(
    uiState: CliConsoleUiState,
    onInputChanged: (String) -> Unit,
    onApplyQuickCommand: (String) -> Unit,
    onExecute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.lines.size) {
        if (uiState.lines.isNotEmpty()) {
            listState.animateScrollToItem(uiState.lines.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "help",
                "waosint +923001234567",
                "ptr 8.8.8.8",
                "lookalike github.com",
                "email security@github.com",
                "user octocat",
                "sub example.com",
                "b64enc tracenet",
                "hash tracenet",
                "defang https://evil.test",
                "geoip 1.1.1.1",
                "dns cloudflare.com",
                "registry",
                "clear"
            ).forEach { cmd ->
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(colors.bgPanel.copy(alpha = 0.68f))
                        .border(1.dp, colors.border.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .clickable { onApplyQuickCommand(cmd) }
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .testTag("cli_preset_$cmd")
                ) {
                    Text(
                        text = cmd,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.info
                    )
                }
            }
        }

        TerminalPanel(
            title = "STDOUT // TRACENET-CLI",
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(uiState.lines, key = { it.id }) { line ->
                    val lineColor = when (line.tone) {
                        CliLineTone.PRIMARY -> colors.primary
                        CliLineTone.INFO -> colors.info
                        CliLineTone.WARN -> colors.warn
                        CliLineTone.DANGER -> colors.danger
                        CliLineTone.NORMAL -> colors.text
                    }
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = lineColor
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Box(modifier = Modifier.weight(1f)) {
                TerminalInputField(
                    value = uiState.input,
                    onValueChange = onInputChanged,
                    label = stringResource(R.string.cli_input_label),
                    placeholder = "geoip 8.8.8.8",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onExecute() }),
                    testTag = "cli_command_input"
                )
            }
            TerminalButton(
                label = if (uiState.isExecuting) "..." else stringResource(R.string.cli_exec_btn),
                onClick = onExecute,
                enabled = !uiState.isExecuting,
                testTag = "cli_exec_button"
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun NetReconPreview() {
    TraceNetTheme {
        NetReconScreen(
            uiState = NetReconUiState(
                domainInput = "cloudflare.com",
                report = NetReconReport(
                    target = "cloudflare.com",
                    dnsRecords = listOf(DnsRecord("A", "cloudflare.com", "104.16.132.229", 300)),
                    tls = TlsProbeResult(true, 200, "TLSv1.3", "TLS_AES_256_GCM_SHA384", "CN=cloudflare.com", "CN=WE1", "2027-01-01", "cloudflare", true, "https://cloudflare.com/"),
                    rdap = RdapResult("DOM-1", "CLOUDFLARE.COM", "US", "Cloudflare, Inc.", listOf("clientTransferProhibited")),
                    elapsedMs = 142
                )
            ),
            onDomainChanged = {},
            onRunProbe = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun BatchScanPreview() {
    TraceNetTheme {
        BatchScanScreen(
            uiState = BatchScanUiState(
                inputLines = "+923001234567\n+14155552671",
                results = listOf(
                    BatchRowResult("+923001234567", "+923001234567", "PK", "JAZZ (MOBILINK)", 24, "READY")
                )
            ),
            onInputChanged = {},
            onDefaultCountryChanged = {},
            onImportText = {},
            onRunBatch = {},
            onOpenResult = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CliConsolePreview() {
    TraceNetTheme {
        CliConsoleScreen(
            uiState = CliConsoleUiState(
                lines = listOf(
                    CliLine(1, "TRACENET INTERACTIVE SHELL", CliLineTone.PRIMARY),
                    CliLine(2, "root@tracenet:~$ geoip 1.1.1.1", CliLineTone.PRIMARY)
                )
            ),
            onInputChanged = {},
            onApplyQuickCommand = {},
            onExecute = {}
        )
    }
}
