package net.tracenet.app.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.google.android.gms.location.LocationServices
import net.tracenet.app.service.CallRuntimeState
import net.tracenet.app.service.CallSessionStatus
import net.tracenet.app.service.TraceVpnService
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
import net.tracenet.app.ui.theme.TraceNetTheme
import net.tracenet.app.viewmodel.CnicUiState
import net.tracenet.app.viewmodel.IpIntelUiState
import net.tracenet.app.viewmodel.TraceUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CnicScreen(
    uiState: CnicUiState,
    onCnicChanged: (String) -> Unit,
    onPhoneReverseChanged: (String) -> Unit,
    onValidateAndTower: () -> Unit,
    onDispatch668: () -> Unit,
    onRead668: () -> Unit,
    onRunReverse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current
    var showSmsRationale by remember { mutableStateOf(false) }

    val smsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val sendOk = grants[Manifest.permission.SEND_SMS] == true
        val readOk = grants[Manifest.permission.READ_SMS] == true
        if (sendOk) onDispatch668()
        if (readOk) onRead668()
        showSmsRationale = !sendOk && !readOk
    }

    fun hasSmsPerms(): Boolean {
        val send = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        val read = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        return send && read
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = "CNIC // PAKISTAN 668 & VALIDATOR") {
                TerminalInputField(
                    value = uiState.cnicInput,
                    onValueChange = onCnicChanged,
                    label = stringResource(R.string.cnic_input_label),
                    placeholder = stringResource(R.string.cnic_input_hint),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "cnic_input"
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TerminalButton(
                        label = stringResource(R.string.cnic_validate_btn),
                        onClick = onValidateAndTower,
                        testTag = "cnic_validate_button"
                    )
                    TerminalButton(
                        label = stringResource(R.string.cnic_send_668),
                        onClick = {
                            if (hasSmsPerms()) onDispatch668()
                            else smsPermLauncher.launch(arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS))
                        },
                        accentColor = colors.info,
                        testTag = "cnic_send_668_button"
                    )
                    TerminalButton(
                        label = stringResource(R.string.cnic_read_668),
                        onClick = {
                            if (hasSmsPerms()) onRead668()
                            else smsPermLauncher.launch(arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS))
                        },
                        accentColor = colors.primary,
                        testTag = "cnic_read_668_button"
                    )
                }

                if (showSmsRationale) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(message = stringResource(R.string.cnic_sms_permission_rationale))
                }
                if (uiState.errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(message = stringResource(R.string.cnic_error_invalid))
                }
                if (uiState.statusLog.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = uiState.statusLog,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.primary
                    )
                }
                val v = uiState.validation
                if (v != null && v.isValid) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalResultRow(key = "CNIC", value = v.formatted, confidence = 1.0f)
                    TerminalResultRow(key = "PROVINCE", value = v.province)
                    TerminalResultRow(key = "GENDER", value = v.genderHint)
                }
            }
        }

        item {
            TerminalPanel(title = "NUMBER -> CNIC REVERSE") {
                TerminalInputField(
                    value = uiState.phoneReverseInput,
                    onValueChange = onPhoneReverseChanged,
                    label = stringResource(R.string.scan_input_label),
                    placeholder = stringResource(R.string.scan_input_hint),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    testTag = "cnic_reverse_phone_input"
                )
                Spacer(modifier = Modifier.height(10.dp))
                TerminalButton(
                    label = stringResource(R.string.cnic_reverse_btn),
                    onClick = onRunReverse,
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = colors.warn,
                    testTag = "cnic_reverse_button"
                )
            }
        }

        item {
            TerminalPanel(title = stringResource(R.string.cnic_portals_title)) {
                val portals = listOf(
                    "PTA SIMS 668" to "https://cnic.sims.pk/",
                    "PTA DIRBS" to "https://dirbs.pta.gov.pk/",
                    "JAZZ PORTAL" to "https://jazz.com.pk/",
                    "TELENOR PK" to "https://www.telenor.com.pk/",
                    "ZONG 4G" to "https://www.zong.com.pk/",
                    "UFONE" to "https://www.ufone.com/"
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    portals.forEach { (label, url) ->
                        TerminalButton(
                            label = "[ $label ]",
                            onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                            accentColor = colors.info
                        )
                    }
                }
            }
        }

        if (uiState.records.isNotEmpty()) {
            items(uiState.records, key = { it.id }) { rec ->
                TerminalPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "> ${rec.cnicFormatted}",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text
                        )
                        if (rec.unverified || rec.confidence < 0.5f) {
                            StatusChip(
                                label = stringResource(R.string.cnic_unverified_badge),
                                tone = ChipTone.WARN
                            )
                        } else {
                            StatusChip(label = rec.source, tone = ChipTone.FOUND)
                        }
                    }
                    if (rec.linkedNumber.isNotBlank()) {
                        TerminalResultRow(key = "NUMBER", value = rec.linkedNumber)
                    }
                    if (rec.ownerName.isNotBlank()) {
                        TerminalResultRow(key = "OWNER", value = rec.ownerName, confidence = rec.confidence)
                    }
                    if (rec.simSummary.isNotBlank()) {
                        TerminalResultRow(key = "DETAIL", value = rec.simSummary)
                    }
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TraceLiveScreen(
    uiState: TraceUiState,
    onToggleLiveMode: (Boolean) -> Unit,
    onGenerateLink: () -> Unit,
    onRefresh: () -> Unit,
    onStop: () -> Unit,
    onGpsFix: (Double, Double, Double) -> Unit,
    onGpsDenied: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (ok) {
            runCatching {
                LocationServices.getFusedLocationProviderClient(context).lastLocation
                    .addOnSuccessListener { loc ->
                        if (loc != null) {
                            onGpsFix(loc.latitude, loc.longitude, loc.accuracy.toDouble())
                        } else {
                            onGpsDenied()
                        }
                    }
                    .addOnFailureListener { onGpsDenied() }
            }.onFailure { onGpsDenied() }
        } else {
            onGpsDenied()
        }
    }

    val latest = uiState.results.firstOrNull()
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = "TRACE_LINK // BEACON & TELEMETRY") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (!uiState.modeLive) colors.primary.copy(alpha = 0.24f) else colors.glassDeep.copy(alpha = 0.58f))
                            .border(1.dp, if (!uiState.modeLive) colors.glassHighlight.copy(alpha = 0.55f) else colors.border.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                            .clickable { onToggleLiveMode(false) }
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.trace_mode_oneshot),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (!uiState.modeLive) colors.glassHighlight else colors.textMuted
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (uiState.modeLive) colors.primary.copy(alpha = 0.24f) else colors.glassDeep.copy(alpha = 0.58f))
                            .border(1.dp, if (uiState.modeLive) colors.glassHighlight.copy(alpha = 0.55f) else colors.border.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                            .clickable { onToggleLiveMode(true) }
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.trace_mode_live),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (uiState.modeLive) colors.glassHighlight else colors.textMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                TerminalButton(
                    label = stringResource(R.string.trace_generate_btn),
                    onClick = {
                        onGenerateLink()
                        val hasLoc = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasLoc) {
                            locationLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
                            )
                        } else {
                            locationLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "trace_generate_button"
                )

                if (uiState.gpsDeniedFallback) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(message = stringResource(R.string.trace_gps_fallback_hint))
                }
                if (uiState.statusMessage.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = uiState.statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.primary
                    )
                }
            }
        }

        val link = uiState.activeLink
        if (link != null) {
            item {
                TerminalPanel(title = "ACTIVE LINK // ${link.token}") {
                    TerminalResultRow(key = "URL", value = link.shareUrl)
                    TerminalResultRow(key = "MODE", value = link.mode)
                    TerminalResultRow(key = "STATE", value = if (link.active) "POLLING ACTIVE" else "STOPPED")
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TerminalButton(
                            label = stringResource(R.string.trace_share_btn),
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, link.shareUrl)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Share Trace Link"))
                                }
                            },
                            accentColor = colors.info,
                            testTag = "trace_share_button"
                        )
                        TerminalButton(
                            label = stringResource(R.string.trace_refresh_btn),
                            onClick = onRefresh,
                            testTag = "trace_refresh_button"
                        )
                        TerminalButton(
                            label = stringResource(R.string.trace_stop_btn),
                            onClick = onStop,
                            accentColor = colors.danger,
                            testTag = "trace_stop_button"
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
                                text = "BEACON QR PAYLOAD",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.primary
                            )
                            Text(
                                text = "> SCAN WITH TARGET DEVICE TO OPEN CONSENT BEACON",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        net.tracenet.app.ui.components.TerminalQrCode(
                            content = link.shareUrl,
                            sizeDp = 104.dp
                        )
                    }
                }
            }

            item {
                TerminalPanel(title = "LIVE ACCURACY VECTOR") {
                    TerminalMapCanvas(
                        pin = latest?.let {
                            MapPinPoint(
                                latitude = it.latitude,
                                longitude = it.longitude,
                                radiusMeters = it.accuracyMeters,
                                label = "${it.sourceMode} // ${it.cityLabel}"
                            )
                        }
                    )
                    if (latest != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TerminalResultRow(key = "SOURCE", value = latest.sourceMode)
                        TerminalResultRow(key = "ACCURACY", value = "±${latest.accuracyMeters.toInt()}M")
                        TerminalResultRow(key = "TIMESTAMP", value = timeFmt.format(Date(latest.capturedAt)))
                    }
                }
            }
        } else {
            item {
                TerminalEmptyState(hint = stringResource(R.string.trace_empty_hint))
            }
        }
    }
}

@Composable
fun IpIntelScreen(
    uiState: IpIntelUiState,
    onIpChanged: (String) -> Unit,
    onEnrichIp: (String?) -> Unit,
    onFetchMyPublicIp: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current

    val vpnPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val intent = Intent(context, TraceVpnService::class.java).apply {
                action = TraceVpnService.ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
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
            TerminalPanel(title = "IP_INTEL // PACKET CAPTURE & LIVE GEOIP") {
                TerminalInputField(
                    value = uiState.ipInput,
                    onValueChange = onIpChanged,
                    label = stringResource(R.string.ip_input_label),
                    placeholder = "1.1.1.1",
                    testTag = "ip_input"
                )
                if (uiState.errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(message = uiState.errorMessage)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TerminalButton(
                        label = if (uiState.isBusy) "[ PROBING... ]" else stringResource(R.string.ip_lookup_btn),
                        onClick = { onEnrichIp(null) },
                        enabled = !uiState.isBusy,
                        modifier = Modifier.weight(1f),
                        testTag = "ip_enrich_button"
                    )
                    TerminalButton(
                        label = stringResource(R.string.ip_my_public_btn),
                        onClick = onFetchMyPublicIp,
                        enabled = !uiState.isBusy,
                        accentColor = colors.info,
                        modifier = Modifier.weight(1f),
                        testTag = "ip_my_public_button"
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                TerminalButton(
                    label = if (uiState.vpnRunning) stringResource(R.string.ip_vpn_stop) else stringResource(R.string.ip_vpn_start),
                    onClick = {
                        if (uiState.vpnRunning) {
                            val stopIntent = Intent(context, TraceVpnService::class.java).apply {
                                action = TraceVpnService.ACTION_STOP
                            }
                            context.startService(stopIntent)
                        } else {
                            val prepare = VpnService.prepare(context)
                            if (prepare != null) {
                                vpnPermLauncher.launch(prepare)
                            } else {
                                val startIntent = Intent(context, TraceVpnService::class.java).apply {
                                    action = TraceVpnService.ACTION_START
                                }
                                ContextCompat.startForegroundService(context, startIntent)
                            }
                        }
                    },
                    accentColor = if (uiState.vpnRunning) colors.danger else colors.warn,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "ip_vpn_toggle_button"
                )
            }
        }

        if (uiState.capturedIps.isNotEmpty()) {
            item {
                TerminalPanel(title = "CAPTURED CALL / PEER SOCKETS") {
                    uiState.capturedIps.take(6).forEach { pkt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable { onEnrichIp(pkt.ipAddress) }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "> ${pkt.ipAddress}:${pkt.port}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.primary
                            )
                            StatusChip(label = pkt.protocol, tone = ChipTone.INFO)
                        }
                    }
                }
            }
        }

        val intel = uiState.selectedIntel
        if (intel != null) {
            item {
                TerminalPanel(title = "GEOIP // ${intel.ipAddress}") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusChip(label = stringResource(R.string.ip_badge), tone = ChipTone.INFO)
                        StatusChip(label = intel.status, tone = mapStatusToTone(intel.status))
                    }
                    if (intel.isHostingOrVpn || intel.isCgnat) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TerminalErrorBlock(message = stringResource(R.string.ip_vpn_warning))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalResultRow(key = "CITY", value = "${intel.city} ${intel.region}".trim(), confidence = intel.confidence)
                    if (intel.country.isNotBlank()) {
                        TerminalResultRow(key = "COUNTRY", value = intel.country)
                    }
                    TerminalResultRow(key = "ASN", value = intel.asn)
                    TerminalResultRow(key = "ORG", value = intel.org)
                    TerminalResultRow(key = "ADAPTER", value = intel.source)
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalMapCanvas(
                        pin = MapPinPoint(
                            latitude = intel.latitude,
                            longitude = intel.longitude,
                            radiusMeters = 15000.0,
                            label = "${intel.city} // ${intel.asn}"
                        )
                    )
                }
            }
        } else {
            item {
                TerminalEmptyState(hint = stringResource(R.string.ip_empty_hint))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallScreen(
    initialTarget: String,
    callState: CallRuntimeState,
    onStartWebRtc: (String) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onHangUp: () -> Unit,
    onInspectPeerIp: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current
    var target by remember(initialTarget) { mutableStateOf(initialTarget.ifBlank { "+923001234567" }) }
    var micDenied by remember { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micDenied = false
            onStartWebRtc(target)
        } else {
            micDenied = true
        }
    }

    val mins = callState.elapsedSeconds / 60
    val secs = callState.elapsedSeconds % 60
    val timerFormatted = String.format(Locale.US, "%02d:%02d", mins, secs)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = "VOICE // TEL, WA.ME & WEBRTC AUDIO") {
                TerminalInputField(
                    value = target,
                    onValueChange = { target = it },
                    label = stringResource(R.string.scan_input_label),
                    placeholder = stringResource(R.string.scan_input_hint),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    testTag = "call_target_input"
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TerminalButton(
                        label = stringResource(R.string.call_dial_tel),
                        onClick = {
                            val i = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$target"))
                            runCatching { context.startActivity(i) }
                        },
                        accentColor = colors.info,
                        testTag = "call_tel_button"
                    )
                    TerminalButton(
                        label = stringResource(R.string.call_dial_wa),
                        onClick = {
                            val digits = target.filter { it.isDigit() }
                            val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits"))
                            runCatching { context.startActivity(i) }
                        },
                        accentColor = colors.primary,
                        testTag = "call_wa_button"
                    )
                }
            }
        }

        item {
            TerminalPanel(title = "WEBRTC AUDIO SESSION") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusChip(
                        label = callState.status.name,
                        tone = if (callState.status == CallSessionStatus.ACTIVE) ChipTone.FOUND else ChipTone.INFO
                    )
                    Text(
                        text = timerFormatted,
                        style = MaterialTheme.typography.displayLarge,
                        color = colors.primary
                    )
                }

                if (micDenied) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(message = stringResource(R.string.call_audio_perm_rationale))
                }

                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (callState.status == CallSessionStatus.IDLE || callState.status == CallSessionStatus.ENDED || callState.status == CallSessionStatus.ERROR) {
                        TerminalButton(
                            label = stringResource(R.string.call_webrtc_start),
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) onStartWebRtc(target) else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            testTag = "call_webrtc_start_button"
                        )
                    } else {
                        TerminalButton(
                            label = if (callState.muted) stringResource(R.string.call_unmute) else stringResource(R.string.call_mute),
                            onClick = onToggleMute,
                            accentColor = if (callState.muted) colors.warn else colors.text
                        )
                        TerminalButton(
                            label = if (callState.speakerOn) stringResource(R.string.call_earpiece) else stringResource(R.string.call_speaker),
                            onClick = onToggleSpeaker,
                            accentColor = colors.info
                        )
                        TerminalButton(
                            label = stringResource(R.string.call_webrtc_hangup),
                            onClick = onHangUp,
                            accentColor = colors.danger
                        )
                    }
                }

                if (callState.discoveredPeerIp.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    TerminalButton(
                        label = "[ ENRICH PEER IP: ${callState.discoveredPeerIp} ]",
                        onClick = { onInspectPeerIp(callState.discoveredPeerIp) },
                        accentColor = colors.warn,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (callState.logLines.isNotEmpty()) {
            item {
                TerminalPanel(title = "SIGNALING / ICE LOG") {
                    callState.logLines.forEach { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CnicScreenPreview() {
    TraceNetTheme {
        CnicScreen(
            uiState = CnicUiState(cnicInput = "35202-1234567-1"),
            onCnicChanged = {},
            onPhoneReverseChanged = {},
            onValidateAndTower = {},
            onDispatch668 = {},
            onRead668 = {},
            onRunReverse = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun TraceLiveScreenPreview() {
    TraceNetTheme {
        TraceLiveScreen(
            uiState = TraceUiState(targetE164 = "+923001234567"),
            onToggleLiveMode = {},
            onGenerateLink = {},
            onRefresh = {},
            onStop = {},
            onGpsFix = { _, _, _ -> },
            onGpsDenied = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun IpIntelScreenPreview() {
    TraceNetTheme {
        IpIntelScreen(
            uiState = IpIntelUiState(ipInput = "1.1.1.1"),
            onIpChanged = {},
            onEnrichIp = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CallScreenPreview() {
    TraceNetTheme {
        CallScreen(
            initialTarget = "+923001234567",
            callState = CallRuntimeState(status = CallSessionStatus.IDLE),
            onStartWebRtc = {},
            onToggleMute = {},
            onToggleSpeaker = {},
            onHangUp = {},
            onInspectPeerIp = {}
        )
    }
}
