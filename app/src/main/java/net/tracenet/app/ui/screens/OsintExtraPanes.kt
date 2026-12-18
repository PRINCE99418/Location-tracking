package net.tracenet.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import net.tracenet.app.ui.components.AsciiProgressBar
import net.tracenet.app.ui.components.ChipTone
import net.tracenet.app.ui.components.MapPinPoint
import net.tracenet.app.ui.components.StatusChip
import net.tracenet.app.ui.components.TerminalButton
import net.tracenet.app.ui.components.TerminalEmptyState
import net.tracenet.app.ui.components.TerminalErrorBlock
import net.tracenet.app.ui.components.TerminalInputField
import net.tracenet.app.ui.components.TerminalMapCanvas
import net.tracenet.app.ui.components.TerminalPanel
import net.tracenet.app.ui.components.TerminalResultRow
import net.tracenet.app.ui.theme.LocalTraceColors
import net.tracenet.app.viewmodel.OsintHubUiState
import java.util.Locale

@Composable
internal fun ExifInspectorPane(
    uiState: OsintHubUiState,
    onInspectImage: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onInspectImage(uri)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = "EXIF INSPECTOR // ZERO-PERM PHOTO PICKER") {
                Text(
                    text = "> READS ON-DEVICE EXIF, GPS, CAMERA & FILE HASHES. NO STORAGE PERMISSION NEEDED.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                if (uiState.exifError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(message = uiState.exifError)
                }
                Spacer(modifier = Modifier.height(10.dp))
                TerminalButton(
                    label = if (uiState.exifBusy) "[ PARSING METADATA... ]" else stringResource(R.string.osint_exif_pick_btn),
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !uiState.exifBusy,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "osint_exif_pick_button"
                )
            }
        }

        val res = uiState.exifResult
        if (res == null || res.error != null) {
            item {
                TerminalEmptyState(hint = "> SELECT ANY IMAGE TO AUDIT PRIVACY LEAKS, GPS & SHA-256")
            }
        } else {
            item {
                val verdictTone = when (res.privacyVerdict) {
                    "GPS_EXPOSED" -> ChipTone.LIMIT
                    "DEVICE_FINGERPRINT" -> ChipTone.WARN
                    else -> ChipTone.FOUND
                }
                TerminalPanel(title = "PRIVACY VERDICT // ${res.displayName.take(22).uppercase()}") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "EXPOSURE LEVEL",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                        StatusChip(label = res.privacyVerdict, tone = verdictTone)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalResultRow(key = "MIME", value = res.mimeType)
                    TerminalResultRow(key = "SIZE", value = formatBytes(res.fileSizeBytes))
                    if (res.width > 0 && res.height > 0) {
                        TerminalResultRow(key = "DIM", value = "${res.width}x${res.height}")
                    }
                    TerminalResultRow(key = "MD5", value = res.md5)
                    TerminalResultRow(key = "SHA-256", value = res.sha256)
                }
            }

            item {
                TerminalPanel(title = "CAMERA & OPTICS METADATA") {
                    if (res.make.isBlank() && res.model.isBlank() && res.software.isBlank() &&
                        res.dateTimeOriginal.isBlank() && res.exposureTime.isBlank()
                    ) {
                        Text(
                            text = "> NO CAMERA / DEVICE EXIF TAGS FOUND (STRIPPED)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.primary
                        )
                    } else {
                        if (res.make.isNotBlank() || res.model.isNotBlank()) {
                            TerminalResultRow(key = "DEVICE", value = "${res.make} ${res.model}".trim())
                        }
                        if (res.software.isNotBlank()) TerminalResultRow(key = "SOFTWARE", value = res.software)
                        if (res.dateTimeOriginal.isNotBlank()) TerminalResultRow(key = "CAPTURED", value = res.dateTimeOriginal)
                        if (res.orientation.isNotBlank()) TerminalResultRow(key = "ORIENT", value = res.orientation)
                        if (res.exposureTime.isNotBlank()) TerminalResultRow(key = "SHUTTER", value = res.exposureTime)
                        if (res.fNumber.isNotBlank()) TerminalResultRow(key = "APERTURE", value = res.fNumber)
                        if (res.iso.isNotBlank()) TerminalResultRow(key = "ISO", value = res.iso)
                        if (res.focalLength.isNotBlank()) TerminalResultRow(key = "FOCAL", value = res.focalLength)
                    }
                }
            }

            if (res.hasGps && res.gpsLatitude != null && res.gpsLongitude != null) {
                item {
                    TerminalPanel(title = "EMBEDDED GPS COORDINATES [EXPOSED]") {
                        TerminalResultRow(
                            key = "LAT/LON",
                            value = String.format(Locale.US, "%.6f, %.6f", res.gpsLatitude, res.gpsLongitude)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        TerminalMapCanvas(
                            pin = MapPinPoint(
                                latitude = res.gpsLatitude,
                                longitude = res.gpsLongitude,
                                radiusMeters = 250.0,
                                label = "EXIF_GPS"
                            ),
                            height = 190.dp
                        )
                    }
                }
            }

            item {
                TerminalPanel(title = "EXPORT & HASH LOOKUP") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TerminalButton(
                            label = "[ COPY REPORT ]",
                            onClick = { clipboard.setText(AnnotatedString(res.formatReport())) },
                            modifier = Modifier.weight(1f),
                            testTag = "osint_exif_copy_btn"
                        )
                        TerminalButton(
                            label = "[ VIRUSTOTAL HASH ]",
                            onClick = { openHttpsUrl(context, res.virusTotalUrl) },
                            accentColor = colors.warn,
                            modifier = Modifier.weight(1f),
                            testTag = "osint_exif_vt_btn"
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LookalikeDomainPane(
    uiState: OsintHubUiState,
    onLookalikeChanged: (String) -> Unit,
    onGenerateLookalikes: (String?) -> Unit,
    onProbeLookalikeDns: () -> Unit,
    onInspectDomain: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val liveCount = uiState.lookalikeResults.count { it.dnsStatus == "LIVE" }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TerminalPanel(title = "LOOKALIKE / TYPOSQUAT RECON // PASSIVE DOH") {
                TerminalInputField(
                    value = uiState.lookalikeInput,
                    onValueChange = onLookalikeChanged,
                    label = stringResource(R.string.osint_lookalike_label),
                    placeholder = "github.com",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onGenerateLookalikes(null) }),
                    testTag = "osint_lookalike_input"
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("github.com", "google.com", "cloudflare.com").forEach { sample ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(colors.glassDeep.copy(alpha = 0.65f))
                                .border(1.dp, colors.border.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .clickable { onGenerateLookalikes(sample) }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = sample,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.info
                            )
                        }
                    }
                }
                if (uiState.lookalikeError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(message = uiState.lookalikeError)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TerminalButton(
                        label = stringResource(R.string.osint_lookalike_gen_btn),
                        onClick = { onGenerateLookalikes(null) },
                        modifier = Modifier.weight(1f),
                        testTag = "osint_lookalike_gen_button"
                    )
                    TerminalButton(
                        label = if (uiState.lookalikeBusy) "[ PROBING... ]" else stringResource(R.string.osint_lookalike_dns_btn),
                        onClick = onProbeLookalikeDns,
                        enabled = !uiState.lookalikeBusy,
                        accentColor = colors.info,
                        modifier = Modifier.weight(1f),
                        testTag = "osint_lookalike_dns_button"
                    )
                }
                if (uiState.lookalikeCheckedDns && uiState.lookalikeResults.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    AsciiProgressBar(
                        progress = liveCount.toFloat() / uiState.lookalikeResults.size.toFloat(),
                        label = "LIVE A-RECORDS: $liveCount/${uiState.lookalikeResults.size}"
                    )
                }
            }
        }

        if (uiState.lookalikeResults.isEmpty()) {
            item {
                TerminalEmptyState(hint = "> GENERATE HOMOGLYPH, OMISSION, SWAP & TLD-SWAP LOOKALIKES")
            }
        } else {
            items(uiState.lookalikeResults, key = { it.domain }) { item ->
                val statusTone = when (item.dnsStatus) {
                    "LIVE" -> ChipTone.WARN
                    "UNRESOLVED" -> ChipTone.NOT_FOUND
                    else -> ChipTone.INFO
                }
                TerminalPanel(
                    modifier = Modifier.clickable { onInspectDomain(item.domain) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "> ${item.domain}",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (item.dnsStatus == "LIVE") colors.warn else colors.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (item.resolvedIp.isNotBlank()) {
                                    "${item.technique} // A:${item.resolvedIp}  [TAP RECON]"
                                } else {
                                    "${item.technique} // TAP TO RECON"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusChip(label = item.dnsStatus, tone = statusTone)
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    return String.format(Locale.US, "%.2f MB", kb / 1024.0)
}
