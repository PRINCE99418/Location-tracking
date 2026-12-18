package net.tracenet.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Payment
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import net.tracenet.app.data.db.FootprintEntity
import net.tracenet.app.data.db.LookupEntity
import net.tracenet.app.data.db.WaProfileEntity
import net.tracenet.app.domain.FootprintScoreResult
import net.tracenet.app.ui.components.AsciiProgressBar
import net.tracenet.app.ui.components.ChipTone
import net.tracenet.app.ui.components.ConfidenceBlocks
import net.tracenet.app.ui.components.MapPinPoint
import net.tracenet.app.ui.components.StatusChip
import net.tracenet.app.ui.components.TerminalButton
import net.tracenet.app.ui.components.TerminalEmptyState
import net.tracenet.app.ui.components.TerminalMapCanvas
import net.tracenet.app.ui.components.TerminalModalSheet
import net.tracenet.app.ui.components.TerminalPanel
import net.tracenet.app.ui.components.TerminalResultRow
import net.tracenet.app.ui.components.TypewriterHeadline
import net.tracenet.app.ui.theme.LocalTraceColors
import net.tracenet.app.ui.theme.TraceNetTheme
import net.tracenet.app.viewmodel.FootprintUiState
import net.tracenet.app.viewmodel.ResultUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResultScreen(
    uiState: ResultUiState,
    onTraceExact: (String) -> Unit,
    onOpenFootprint: (String) -> Unit,
    onOpenCall: (String) -> Unit,
    onOpenCnicReverse: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current
    val lookup = uiState.lookup

    if (lookup == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(14.dp)
        ) {
            TerminalEmptyState(hint = stringResource(R.string.result_empty_hint))
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel {
                TypewriterHeadline(text = "> ${lookup.e164}")
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.result_source_hlr),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primaryDim
                    )
                    StatusChip(
                        label = stringResource(R.string.result_badge_approx),
                        tone = if (lookup.isExact) ChipTone.FOUND else ChipTone.WARN
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TerminalButton(
                        label = stringResource(R.string.result_btn_trace),
                        onClick = { onTraceExact(lookup.e164) },
                        testTag = "result_trace_exact_button"
                    )
                    TerminalButton(
                        label = stringResource(R.string.result_btn_footprint),
                        onClick = { onOpenFootprint(lookup.e164) },
                        accentColor = colors.info,
                        testTag = "result_footprint_button"
                    )
                    TerminalButton(
                        label = stringResource(R.string.result_btn_call),
                        onClick = { onOpenCall(lookup.e164) },
                        testTag = "result_call_button"
                    )
                    TerminalButton(
                        label = stringResource(R.string.result_btn_whatsapp),
                        onClick = {
                            val digits = lookup.e164.removePrefix("+")
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits"))
                            runCatching { context.startActivity(intent) }
                        },
                        accentColor = colors.primary,
                        testTag = "result_wa_button"
                    )
                    TerminalButton(
                        label = stringResource(R.string.result_btn_cnic_rev),
                        onClick = { onOpenCnicReverse(lookup.e164) },
                        accentColor = colors.warn,
                        testTag = "result_cnic_rev_button"
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                val dossierText = androidx.compose.runtime.remember(lookup, uiState.waProfile, uiState.risk) {
                    net.tracenet.app.domain.DossierFormatter.formatPhoneDossier(lookup, uiState.waProfile, uiState.risk)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TerminalButton(
                        label = stringResource(R.string.result_copy_dossier),
                        onClick = {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(dossierText))
                        },
                        accentColor = colors.info,
                        modifier = Modifier.weight(1f),
                        testTag = "result_copy_dossier_button"
                    )
                    TerminalButton(
                        label = stringResource(R.string.result_share_dossier),
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, dossierText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Share TraceNet Dossier"))
                            }
                        },
                        accentColor = colors.primary,
                        modifier = Modifier.weight(1f),
                        testTag = "result_share_dossier_button"
                    )
                }
            }
        }

        item {
            val risk = uiState.risk
            val riskTone = when (risk.level) {
                net.tracenet.app.domain.RiskLevel.LOW -> ChipTone.FOUND
                net.tracenet.app.domain.RiskLevel.MEDIUM -> ChipTone.INFO
                net.tracenet.app.domain.RiskLevel.ELEVATED -> ChipTone.WARN
                net.tracenet.app.domain.RiskLevel.HIGH -> ChipTone.LIMIT
            }
            TerminalPanel(title = stringResource(R.string.result_risk_title)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${risk.score}/100",
                        style = MaterialTheme.typography.displayLarge,
                        color = colors.primary
                    )
                    StatusChip(label = risk.level.name, tone = riskTone)
                }
                Spacer(modifier = Modifier.height(6.dp))
                AsciiProgressBar(progress = risk.score / 100f)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "> ${risk.summary}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
                risk.signals.forEach { sig ->
                    Text(
                        text = "  • $sig",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.text
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DOSSIER QR MATRIX",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primary
                        )
                        Text(
                            text = "> SCAN TO TRANSFER COMPACT INTEL PAYLOAD",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    net.tracenet.app.ui.components.TerminalQrCode(
                        content = net.tracenet.app.domain.DossierFormatter.formatCompactQrPayload(lookup, risk),
                        sizeDp = 104.dp
                    )
                }
            }
        }

        item {
            TerminalPanel(title = stringResource(R.string.result_carrier_card)) {
                TerminalResultRow(
                    key = stringResource(R.string.result_label_carrier),
                    value = lookup.carrier,
                    confidence = lookup.confidence
                )
                TerminalResultRow(
                    key = stringResource(R.string.result_label_circle),
                    value = lookup.circle,
                    confidence = lookup.confidence
                )
                TerminalResultRow(
                    key = stringResource(R.string.result_label_country),
                    value = lookup.countryIso
                )
                TerminalResultRow(
                    key = stringResource(R.string.result_label_line_type),
                    value = lookup.lineType
                )
                TerminalResultRow(
                    key = stringResource(R.string.result_label_ported),
                    value = if (lookup.ported) "YES" else "NO"
                )
                TerminalResultRow(
                    key = stringResource(R.string.result_label_roaming),
                    value = if (lookup.roaming) "YES" else "NO"
                )
            }
        }

        item {
            val wa = uiState.waProfile
            TerminalPanel(title = stringResource(R.string.result_wa_card)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.glassDeep.copy(alpha = 0.72f))
                            .border(1.dp, colors.border.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!wa?.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = wa.photoUrl,
                                contentDescription = stringResource(R.string.cd_avatar),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.AccountCircle,
                                contentDescription = stringResource(R.string.cd_avatar),
                                tint = colors.primaryDim,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        StatusChip(
                            label = wa?.status ?: "NO_KEY",
                            tone = mapStatusToTone(wa?.status ?: "NO_KEY")
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        TerminalResultRow(
                            key = stringResource(R.string.result_label_registered),
                            value = when {
                                wa == null -> "PENDING"
                                wa.exists -> "YES"
                                wa.status == "NO_KEY" -> "PRIVACY / NO_KEY"
                                else -> "NO"
                            }
                        )
                        TerminalResultRow(
                            key = stringResource(R.string.result_label_name),
                            value = wa?.displayName?.ifBlank { "RESTRICTED / HIDDEN" } ?: "N/A",
                            confidence = wa?.confidence
                        )
                        if (!wa?.about.isNullOrBlank()) {
                            TerminalResultRow(
                                key = stringResource(R.string.result_label_about),
                                value = wa.about
                            )
                        }
                    }
                }
            }
        }

        item {
            TerminalPanel(title = stringResource(R.string.result_map_card)) {
                TerminalMapCanvas(
                    pin = MapPinPoint(
                        latitude = lookup.latitude,
                        longitude = lookup.longitude,
                        radiusMeters = if (lookup.isExact) 5000.0 else 45000.0,
                        label = "${lookup.circle} // ${lookup.carrier}"
                    )
                )
            }
        }
    }
}

@Composable
fun FootprintScreen(
    uiState: FootprintUiState,
    onBatchRerun: () -> Unit,
    onOpenAttribution: (FootprintEntity?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                TerminalPanel(title = stringResource(R.string.footprint_score_title)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "> ${uiState.targetE164.ifBlank { "---" }}",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text
                        )
                        Text(
                            text = "${uiState.score.score}/100",
                            style = MaterialTheme.typography.displayLarge,
                            color = colors.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    AsciiProgressBar(progress = uiState.score.score / 100f)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "> VERDICT: ${uiState.score.verdict} (${uiState.score.foundCount}/${uiState.score.totalChecked} FOUND)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.primaryDim
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TerminalButton(
                        label = if (uiState.isRerunning) "[ SCANNING... ]" else stringResource(R.string.footprint_rerun),
                        onClick = onBatchRerun,
                        enabled = !uiState.isRerunning && uiState.targetE164.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "footprint_rerun_button"
                    )
                }
            }

            if (uiState.rows.isEmpty()) {
                item {
                    TerminalEmptyState(hint = stringResource(R.string.footprint_empty_hint))
                }
            } else {
                items(uiState.rows, key = { it.adapterId }) { row ->
                    TerminalPanel(
                        modifier = Modifier.testTag("footprint_row_${row.adapterId}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = platformIcon(row.platform),
                                contentDescription = stringResource(R.string.cd_platform_icon),
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = row.platform.uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.text
                                    )
                                    StatusChip(
                                        label = row.status,
                                        tone = mapStatusToTone(row.status)
                                    )
                                }
                                Text(
                                    text = "> ${row.displayValue.ifBlank { row.username.ifBlank { "---" } }}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textMuted
                                )
                            }
                            ConfidenceBlocks(confidence = row.confidence)
                            IconButton(
                                onClick = { onOpenAttribution(row) },
                                modifier = Modifier.testTag("footprint_info_${row.adapterId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = stringResource(R.string.cd_info),
                                    tint = colors.info,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        val attr = uiState.selectedAttribution
        TerminalModalSheet(
            visible = attr != null,
            title = stringResource(R.string.footprint_attribution_title),
            onDismiss = { onOpenAttribution(null) }
        ) {
            if (attr != null) {
                TerminalResultRow(key = "ADAPTER", value = attr.adapterId)
                TerminalResultRow(key = "PLATFORM", value = attr.platform.uppercase())
                TerminalResultRow(key = "STATUS", value = attr.status)
                TerminalResultRow(key = "CONFIDENCE", value = "${(attr.confidence * 100).toInt()}%", confidence = attr.confidence)
                TerminalResultRow(key = "NOTES", value = attr.sourceNotes.ifBlank { "Registry adapter" })
                Spacer(modifier = Modifier.height(10.dp))
                TerminalButton(
                    label = stringResource(R.string.registry_close_btn),
                    onClick = { onOpenAttribution(null) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

fun mapStatusToTone(status: String): ChipTone = when (status.uppercase()) {
    "FOUND", "READY" -> ChipTone.FOUND
    "BLOCKED", "WARN" -> ChipTone.BLOCKED
    "NO_KEY" -> ChipTone.NO_KEY
    "LIMIT" -> ChipTone.LIMIT
    "TIMEOUT", "INVALID" -> ChipTone.TIMEOUT
    "DISABLED", "NOT_FOUND" -> ChipTone.NOT_FOUND
    else -> ChipTone.INFO
}

private fun platformIcon(platform: String): ImageVector = when (platform.lowercase()) {
    "whatsapp", "telegram", "signal", "viber", "line", "wechat" -> Icons.AutoMirrored.Outlined.Chat
    "upi", "easypaisa", "jazzcash" -> Icons.Outlined.Payment
    "truecaller" -> Icons.Outlined.Phone
    "linkedin", "facebook", "instagram", "snapchat" -> Icons.Outlined.AlternateEmail
    "cnic_reverse", "tower" -> Icons.Outlined.Badge
    "google" -> Icons.Outlined.Public
    else -> Icons.Outlined.Security
}

@Preview(showBackground = true)
@Composable
private fun ResultScreenPreview() {
    TraceNetTheme {
        ResultScreen(
            uiState = ResultUiState(
                lookup = LookupEntity(
                    e164 = "+923001234567",
                    countryIso = "PK",
                    carrier = "JAZZ (MOBILINK)",
                    circle = "PK NATIONAL CIRCLE",
                    lineType = "MOBILE",
                    ported = false,
                    roaming = false,
                    latitude = 30.3753,
                    longitude = 69.3451,
                    confidence = 0.7f,
                    isExact = false,
                    footprintScore = 42,
                    summaryName = "Z. KHAN",
                    sourceLabel = "HLR"
                ),
                waProfile = WaProfileEntity(
                    e164 = "+923001234567",
                    exists = false,
                    displayName = "",
                    about = "",
                    photoUrl = "",
                    privacyRestricted = false,
                    confidence = 0f,
                    status = "NO_KEY",
                    fetchedAt = 0L
                )
            ),
            onTraceExact = {},
            onOpenFootprint = {},
            onOpenCall = {},
            onOpenCnicReverse = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun FootprintScreenPreview() {
    TraceNetTheme {
        FootprintScreen(
            uiState = FootprintUiState(
                targetE164 = "+923001234567",
                score = FootprintScoreResult(64, 3, 15, 0.9f, "HIGH DIGITAL FOOTPRINT"),
                rows = listOf(
                    FootprintEntity("+923001234567", "whatsapp_default", "whatsapp", "NO_KEY", "", "", "", "", "", 0f, "Needs key", "", 0L)
                )
            ),
            onBatchRerun = {},
            onOpenAttribution = {}
        )
    }
}
