package net.tracenet.app.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import net.tracenet.app.ui.components.ChipTone
import net.tracenet.app.ui.components.StatusChip
import net.tracenet.app.ui.components.TerminalButton
import net.tracenet.app.ui.components.TerminalEmptyState
import net.tracenet.app.ui.components.TerminalErrorBlock
import net.tracenet.app.ui.components.TerminalInputField
import net.tracenet.app.ui.components.TerminalPanel
import net.tracenet.app.ui.components.TerminalQrCode
import net.tracenet.app.ui.components.TerminalResultRow
import net.tracenet.app.ui.theme.LocalTraceColors
import net.tracenet.app.viewmodel.OsintHubUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WhatsAppOsintPane(
    uiState: OsintHubUiState,
    onWaPhoneChanged: (String) -> Unit,
    onRunWaOsint: (String?) -> Unit,
    onSaveWaRapidApiKey: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showKeyPanel by remember { mutableStateOf(false) }
    var keyDraft by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = stringResource(R.string.wa_osint_card_title)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusChip(
                        label = if (uiState.waHasApiKey) "LIVE RAPIDAPI" else "KEYLESS LOCAL",
                        tone = if (uiState.waHasApiKey) ChipTone.FOUND else ChipTone.INFO
                    )
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(colors.glassDeep.copy(alpha = 0.65f))
                            .border(1.dp, colors.border.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .clickable { showKeyPanel = !showKeyPanel }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("wa_osint_key_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (showKeyPanel) "HIDE KEY" else if (uiState.waHasApiKey) "UPDATE KEY" else "SET API KEY",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary
                        )
                    }
                }

                if (showKeyPanel) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.wa_osint_key_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalInputField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it },
                        label = "RAPIDAPI_WA_KEY",
                        placeholder = "Paste RapidAPI key (stored encrypted)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        testTag = "wa_osint_key_input"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TerminalButton(
                            label = "[ SAVE ENCRYPTED ]",
                            onClick = {
                                onSaveWaRapidApiKey(keyDraft.trim())
                                keyDraft = ""
                                showKeyPanel = false
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "wa_osint_key_save"
                        )
                        if (uiState.waHasApiKey) {
                            TerminalButton(
                                label = "[ CLEAR ]",
                                onClick = {
                                    onSaveWaRapidApiKey("")
                                    keyDraft = ""
                                    showKeyPanel = false
                                },
                                accentColor = colors.danger,
                                modifier = Modifier.weight(0.6f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                TerminalInputField(
                    value = uiState.waPhoneInput,
                    onValueChange = onWaPhoneChanged,
                    label = stringResource(R.string.wa_osint_phone_label),
                    placeholder = "+923001234567",
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(onSearch = { onRunWaOsint(null) }),
                    testTag = "wa_osint_phone_input"
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("+923001234567", "+14155552671").forEach { sample ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(colors.glassDeep.copy(alpha = 0.65f))
                                .border(1.dp, colors.border.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .clickable { onRunWaOsint(sample) }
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

                if (uiState.waError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(message = uiState.waError)
                }

                Spacer(modifier = Modifier.height(10.dp))
                TerminalButton(
                    label = if (uiState.waBusy) "[ PROBING WHATSAPP-OSINT... ]" else stringResource(R.string.wa_osint_run_btn),
                    onClick = { onRunWaOsint(null) },
                    enabled = !uiState.waBusy,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "wa_osint_run_button"
                )
            }
        }

        val rep = uiState.waReport
        if (rep == null || rep.error != null) {
            item {
                TerminalEmptyState(hint = "Enter any E.164 number for instant wa.me link, QR & WhatsApp-OSINT probes")
            }
        } else {
            item {
                val decodedBitmap = remember(rep.profilePhotoBase64) {
                    if (rep.profilePhotoBase64.isBlank()) null
                    else runCatching {
                        val bytes = Base64.decode(rep.profilePhotoBase64, Base64.DEFAULT)
                        if (bytes.size <= 5 * 1024 * 1024) {
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        } else null
                    }.getOrNull()
                }
                TerminalPanel(title = "TARGET PROFILE // ${rep.e164}") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (decodedBitmap != null) {
                            Image(
                                bitmap = decodedBitmap,
                                contentDescription = stringResource(R.string.cd_avatar),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(1.dp, colors.primary.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rep.e164,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.text
                            )
                            Text(
                                text = "${rep.countryName} (${rep.countryIso}) · ${rep.approxCarrier}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalResultRow(key = "REGION", value = rep.approxCircle)
                    if (rep.aboutText.isNotBlank()) TerminalResultRow(key = "ABOUT", value = rep.aboutText)
                    if (rep.isBusiness != null) {
                        TerminalResultRow(key = "BUSINESS", value = if (rep.isBusiness) "YES (VERIFIED)" else "STANDARD ACCOUNT")
                    }
                    if (rep.linkedDevicesInfo.isNotBlank()) TerminalResultRow(key = "DEVICES", value = rep.linkedDevicesInfo)
                    if (rep.privacyInfo.isNotBlank()) TerminalResultRow(key = "PRIVACY", value = rep.privacyInfo)

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TerminalButton(
                            label = "[ OPEN WA.ME ]",
                            onClick = { openHttpsUrl(context, rep.waMeUrl) },
                            modifier = Modifier.weight(1f),
                            testTag = "wa_osint_open_wame"
                        )
                        TerminalButton(
                            label = "[ COPY REPORT ]",
                            onClick = { clipboard.setText(AnnotatedString(rep.formatReport())) },
                            accentColor = colors.info,
                            modifier = Modifier.weight(1f),
                            testTag = "wa_osint_copy_report"
                        )
                    }
                }
            }

            item {
                TerminalPanel(title = "WHATSAPP-OSINT ENDPOINTS (5)") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        rep.endpoints.forEach { ep ->
                            val tone = when (ep.status) {
                                "FOUND" -> ChipTone.FOUND
                                "NO_KEY" -> ChipTone.NO_KEY
                                "LIMIT" -> ChipTone.LIMIT
                                "BLOCKED" -> ChipTone.BLOCKED
                                "TIMEOUT", "ERROR" -> ChipTone.TIMEOUT
                                else -> ChipTone.NOT_FOUND
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ep.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = ep.summary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                StatusChip(label = ep.status, tone = tone)
                            }
                        }
                    }
                }
            }

            item {
                TerminalPanel(title = "DIRECT WA.ME QR CODE") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TerminalQrCode(content = rep.waMeUrl, sizeDp = 112.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = rep.waMeUrl,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.primary
                            )
                            Text(
                                text = "Scan to open verified WhatsApp chat directly with zero third-party tracking.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                            TerminalButton(
                                label = "[ WA WEB LINK ]",
                                onClick = { openHttpsUrl(context, rep.waWebUrl) },
                                accentColor = colors.info,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
