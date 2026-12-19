package net.tracenet.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import net.tracenet.app.domain.EmailOsintReport
import net.tracenet.app.domain.HandleProfileResult
import net.tracenet.app.domain.SubdomainArchiveReport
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
import net.tracenet.app.viewmodel.OsintHubUiState
import net.tracenet.app.viewmodel.OsintTab

internal fun openHttpsUrl(context: android.content.Context, rawUrl: String) {
    if (rawUrl.startsWith("https://", ignoreCase = true)) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)))
        }
    }
}

@Composable
fun OsintHubScreen(
    uiState: OsintHubUiState,
    onSelectTab: (OsintTab) -> Unit,
    onEmailChanged: (String) -> Unit,
    onRunEmail: (String?) -> Unit,
    onHandleChanged: (String) -> Unit,
    onRunHandle: (String?) -> Unit,
    onDomainChanged: (String) -> Unit,
    onRunDomain: (String?) -> Unit,
    onInspectSubdomain: (String) -> Unit,
    onIocChanged: (String) -> Unit,
    onDefang: () -> Unit,
    onRefang: () -> Unit,
    onHash: () -> Unit,
    onExtractIocs: () -> Unit,
    onEncodeB64: () -> Unit,
    onDecodeB64: () -> Unit,
    onEncodeUrl: () -> Unit,
    onDecodeUrl: () -> Unit,
    onInspectImage: (Uri) -> Unit = {},
    onLookalikeChanged: (String) -> Unit = {},
    onGenerateLookalikes: (String?) -> Unit = {},
    onProbeLookalikeDns: () -> Unit = {},
    onWaPhoneChanged: (String) -> Unit = {},
    onRunWaOsint: (String?) -> Unit = {},
    onSaveWaRapidApiKey: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val allTabs = listOf(
            OsintTab.WA_OSINT to R.string.osint_tab_wa,
            OsintTab.EMAIL to R.string.osint_tab_email,
            OsintTab.HANDLE to R.string.osint_tab_handle,
            OsintTab.SUBDOMAIN to R.string.osint_tab_sub,
            OsintTab.IOC_LAB to R.string.osint_tab_ioc,
            OsintTab.EXIF to R.string.osint_tab_exif,
            OsintTab.LOOKALIKE to R.string.osint_tab_lookalike
        )
        val tabShape = RoundedCornerShape(22.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(tabShape)
                .background(colors.bgPanel.copy(alpha = 0.68f))
                .border(1.dp, colors.border.copy(alpha = 0.48f), tabShape)
                .horizontalScroll(rememberScrollState())
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            allTabs.forEach { (tab, labelRes) ->
                val selected = tab == uiState.activeTab
                val label = stringResource(labelRes)
                val pillShape = RoundedCornerShape(16.dp)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(pillShape)
                        .background(
                            if (selected) colors.primary.copy(alpha = 0.24f) else colors.glassDeep.copy(alpha = 0.42f)
                        )
                        .border(
                            1.dp,
                            if (selected) colors.primary else colors.border.copy(alpha = 0.28f),
                            pillShape
                        )
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 14.dp)
                        .testTag("osint_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) (if (colors.isLight) colors.primary else colors.glassHighlight) else colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        when (uiState.activeTab) {
            OsintTab.WA_OSINT -> WhatsAppOsintPane(
                uiState = uiState,
                onWaPhoneChanged = onWaPhoneChanged,
                onRunWaOsint = onRunWaOsint,
                onSaveWaRapidApiKey = onSaveWaRapidApiKey,
                modifier = Modifier.weight(1f)
            )
            OsintTab.EMAIL -> EmailOsintPane(
                uiState = uiState,
                onEmailChanged = onEmailChanged,
                onRunEmail = onRunEmail,
                modifier = Modifier.weight(1f)
            )
            OsintTab.HANDLE -> HandleOsintPane(
                uiState = uiState,
                onHandleChanged = onHandleChanged,
                onRunHandle = onRunHandle,
                modifier = Modifier.weight(1f)
            )
            OsintTab.SUBDOMAIN -> SubdomainArchivePane(
                uiState = uiState,
                onDomainChanged = onDomainChanged,
                onRunDomain = onRunDomain,
                onInspectSubdomain = onInspectSubdomain,
                modifier = Modifier.weight(1f)
            )
            OsintTab.IOC_LAB -> IocLabPane(
                uiState = uiState,
                onIocChanged = onIocChanged,
                onDefang = onDefang,
                onRefang = onRefang,
                onHash = onHash,
                onExtractIocs = onExtractIocs,
                onEncodeB64 = onEncodeB64,
                onDecodeB64 = onDecodeB64,
                onEncodeUrl = onEncodeUrl,
                onDecodeUrl = onDecodeUrl,
                modifier = Modifier.weight(1f)
            )
            OsintTab.EXIF -> ExifInspectorPane(
                uiState = uiState,
                onInspectImage = onInspectImage,
                modifier = Modifier.weight(1f)
            )
            OsintTab.LOOKALIKE -> LookalikeDomainPane(
                uiState = uiState,
                onLookalikeChanged = onLookalikeChanged,
                onGenerateLookalikes = onGenerateLookalikes,
                onProbeLookalikeDns = onProbeLookalikeDns,
                onInspectDomain = onInspectSubdomain,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmailOsintPane(
    uiState: OsintHubUiState,
    onEmailChanged: (String) -> Unit,
    onRunEmail: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = "EMAIL OSINT // MX + SPF + DMARC + GRAVATAR") {
                TerminalInputField(
                    value = uiState.emailInput,
                    onValueChange = onEmailChanged,
                    label = stringResource(R.string.osint_email_label),
                    placeholder = "security@github.com",
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(onSearch = { onRunEmail(null) }),
                    testTag = "osint_email_input"
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("security@github.com", "abuse@cloudflare.com").forEach { sample ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(colors.glassDeep.copy(alpha = 0.65f))
                                .border(1.dp, colors.border.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .clickable { onRunEmail(sample) }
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
                if (uiState.emailError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(message = uiState.emailError)
                }
                Spacer(modifier = Modifier.height(10.dp))
                TerminalButton(
                    label = if (uiState.emailBusy) "[ INSPECTING... ]" else stringResource(R.string.osint_email_btn),
                    onClick = { onRunEmail(null) },
                    enabled = !uiState.emailBusy,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "osint_email_run_button"
                )
            }
        }

        val rep = uiState.emailReport
        if (rep == null || rep.error != null) {
            item {
                TerminalEmptyState(hint = "> CHECK DOMAIN MAIL AUTH (SPF/DMARC/MX) & PUBLIC GRAVATAR")
            }
        } else {
            item {
                val gradeTone = when (rep.authGrade) {
                    "STRICT" -> ChipTone.FOUND
                    "MODERATE" -> ChipTone.INFO
                    "WEAK" -> ChipTone.WARN
                    else -> ChipTone.LIMIT
                }
                TerminalPanel(title = "MAIL AUTH // ${rep.domain.uppercase()}") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusChip(label = rep.providerType, tone = ChipTone.INFO)
                        StatusChip(label = "DMARC: ${rep.authGrade}", tone = gradeTone)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalResultRow(key = "ADDRESS", value = rep.email)
                    TerminalResultRow(key = "SPF", value = rep.spfRecord.ifBlank { "MISSING" })
                    TerminalResultRow(key = "DMARC", value = rep.dmarcRecord.ifBlank { "MISSING" })
                    TerminalResultRow(key = "MX COUNT", value = "${rep.mxRecords.size}")
                    rep.mxRecords.forEach { mx ->
                        Text(
                            text = "  • $mx",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.text
                        )
                    }
                }
            }
            item {
                TerminalPanel(title = "GRAVATAR PUBLIC PROFILE") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (rep.gravatarFound) "> ${rep.gravatarName}" else "> NO PUBLIC PROFILE",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (rep.gravatarFound) colors.primary else colors.textMuted
                        )
                        StatusChip(
                            label = if (rep.gravatarFound) "FOUND" else "NOT_FOUND",
                            tone = if (rep.gravatarFound) ChipTone.FOUND else ChipTone.NOT_FOUND
                        )
                    }
                    if (rep.gravatarAbout.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        TerminalResultRow(key = "ABOUT", value = rep.gravatarAbout)
                    }
                    if (rep.gravatarFound && rep.gravatarProfileUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TerminalButton(
                            label = "[ OPEN PROFILE ]",
                            onClick = { openHttpsUrl(context, rep.gravatarProfileUrl) },
                            accentColor = colors.info,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HandleOsintPane(
    uiState: OsintHubUiState,
    onHandleChanged: (String) -> Unit,
    onRunHandle: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current
    val foundCount = uiState.handleResults.count { it.status == "FOUND" }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TerminalPanel(title = "USERNAME RECON // PUBLIC API PROBES") {
                TerminalInputField(
                    value = uiState.handleInput,
                    onValueChange = onHandleChanged,
                    label = stringResource(R.string.osint_handle_label),
                    placeholder = "octocat",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onRunHandle(null) }),
                    testTag = "osint_handle_input"
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("octocat", "torvalds", "pg").forEach { sample ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(colors.glassDeep.copy(alpha = 0.65f))
                                .border(1.dp, colors.border.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .clickable { onRunHandle(sample) }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "@$sample",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.info
                            )
                        }
                    }
                }
                if (uiState.handleError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(message = uiState.handleError)
                }
                Spacer(modifier = Modifier.height(10.dp))
                TerminalButton(
                    label = if (uiState.handleBusy) "[ PROBING 7 NETWORKS... ]" else stringResource(R.string.osint_handle_btn),
                    onClick = { onRunHandle(null) },
                    enabled = !uiState.handleBusy,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "osint_handle_run_button"
                )
                if (uiState.handleResults.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    AsciiProgressBar(
                        progress = foundCount.toFloat() / uiState.handleResults.size.toFloat(),
                        label = "HIT RATIO: $foundCount/${uiState.handleResults.size} PLATFORMS"
                    )
                }
            }
        }

        if (!uiState.handleSearched) {
            item {
                TerminalEmptyState(hint = "> PROBES GITHUB, GITLAB, HN, DEV.TO, KEYBASE, DOCKERHUB & REDDIT")
            }
        } else {
            items(uiState.handleResults, key = { it.platform }) { item ->
                TerminalPanel(
                    modifier = Modifier.let {
                        if (item.status == "FOUND") it.clickable { openHttpsUrl(context, item.profileUrl) } else it
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "> ${item.platform}",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (item.status == "FOUND") colors.primary else colors.text
                            )
                            Text(
                                text = if (item.status == "FOUND") {
                                    "${item.displayName} // ${item.summary}".trimEnd(' ', '/')
                                } else {
                                    item.profileUrl
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusChip(label = item.status, tone = mapStatusToTone(item.status))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubdomainArchivePane(
    uiState: OsintHubUiState,
    onDomainChanged: (String) -> Unit,
    onRunDomain: (String?) -> Unit,
    onInspectSubdomain: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = "PASSIVE CT SUBDOMAINS // CRT.SH + WAYBACK") {
                TerminalInputField(
                    value = uiState.domainInput,
                    onValueChange = onDomainChanged,
                    label = stringResource(R.string.recon_domain_label),
                    placeholder = "example.com",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onRunDomain(null) }),
                    testTag = "osint_sub_input"
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("example.com", "github.com").forEach { sample ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(colors.glassDeep.copy(alpha = 0.65f))
                                .border(1.dp, colors.border.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .clickable { onRunDomain(sample) }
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
                if (uiState.domainError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalErrorBlock(message = uiState.domainError)
                }
                Spacer(modifier = Modifier.height(10.dp))
                TerminalButton(
                    label = if (uiState.domainBusy) "[ QUERYING CT LOGS... ]" else stringResource(R.string.osint_sub_btn),
                    onClick = { onRunDomain(null) },
                    enabled = !uiState.domainBusy,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "osint_sub_run_button"
                )
            }
        }

        val rep = uiState.domainReport
        if (rep == null || rep.error != null) {
            item {
                TerminalEmptyState(hint = "> DISCOVER PASSIVE SSL SUBDOMAINS, WAYBACK & SECURITY.TXT")
            }
        } else {
            item {
                TerminalPanel(title = "WAYBACK ARCHIVE // ${rep.domain.uppercase()}") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusChip(
                            label = if (rep.waybackAvailable) "ARCHIVED" else "NO_SNAPSHOT",
                            tone = if (rep.waybackAvailable) ChipTone.FOUND else ChipTone.NOT_FOUND
                        )
                        if (rep.waybackTimestamp.isNotBlank()) {
                            Text(
                                text = "TS: ${rep.waybackTimestamp}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                    }
                    if (rep.waybackAvailable && rep.waybackUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TerminalButton(
                            label = "[ OPEN WAYBACK SNAPSHOT ]",
                            onClick = { openHttpsUrl(context, rep.waybackUrl) },
                            accentColor = colors.info,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (rep.topIssuers.isNotEmpty()) {
                item {
                    TerminalPanel(title = "TOP CERTIFICATE ISSUERS") {
                        rep.topIssuers.forEach { issuer ->
                            Text(
                                text = "> $issuer",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.text
                            )
                        }
                    }
                }
            }

            item {
                TerminalPanel(title = "CT SUBDOMAINS (${rep.subdomains.size}) — TAP TO RECON") {
                    if (rep.subdomains.isEmpty()) {
                        Text(
                            text = "> NO PUBLIC CT RECORDS RETURNED",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    } else {
                        rep.subdomains.forEach { host ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable { onInspectSubdomain(host) }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "> $host",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.primary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "[RECON]",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.info
                                )
                            }
                        }
                    }
                }
            }

            if (rep.securityTxtSnippet.isNotBlank()) {
                item {
                    TerminalPanel(title = "SECURITY.TXT PREVIEW") {
                        Text(
                            text = rep.securityTxtSnippet,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.text
                        )
                    }
                }
            }
            if (rep.robotsTxtSnippet.isNotBlank()) {
                item {
                    TerminalPanel(title = "ROBOTS.TXT PREVIEW") {
                        Text(
                            text = rep.robotsTxtSnippet,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IocLabPane(
    uiState: OsintHubUiState,
    onIocChanged: (String) -> Unit,
    onDefang: () -> Unit,
    onRefang: () -> Unit,
    onHash: () -> Unit,
    onExtractIocs: () -> Unit,
    onEncodeB64: () -> Unit,
    onDecodeB64: () -> Unit,
    onEncodeUrl: () -> Unit,
    onDecodeUrl: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TerminalPanel(title = "IOC LAB // OFFLINE DEFANG, HASH & EXTRACT") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TYPE DETECTED",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    StatusChip(label = uiState.detectedType, tone = ChipTone.INFO)
                }
                Spacer(modifier = Modifier.height(6.dp))
                TerminalInputField(
                    value = uiState.iocInput,
                    onValueChange = onIocChanged,
                    label = stringResource(R.string.osint_ioc_label),
                    placeholder = "https://example.com OR raw logs with IP/email/CVE...",
                    singleLine = false,
                    minLines = 3,
                    maxLines = 6,
                    testTag = "osint_ioc_input"
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TerminalButton(label = "[ DEFANG ]", onClick = onDefang, modifier = Modifier.weight(1f), testTag = "ioc_defang_btn")
                        TerminalButton(label = "[ REFANG ]", onClick = onRefang, accentColor = colors.warn, modifier = Modifier.weight(1f), testTag = "ioc_refang_btn")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TerminalButton(label = "[ HASHES ]", onClick = onHash, accentColor = colors.info, modifier = Modifier.weight(1f), testTag = "ioc_hash_btn")
                        TerminalButton(label = "[ EXTRACT IOC ]", onClick = onExtractIocs, modifier = Modifier.weight(1f), testTag = "ioc_extract_btn")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TerminalButton(label = "[ B64 ENC ]", onClick = onEncodeB64, accentColor = colors.textMuted, modifier = Modifier.weight(1f))
                        TerminalButton(label = "[ B64 DEC ]", onClick = onDecodeB64, accentColor = colors.textMuted, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TerminalButton(label = "[ URL ENC ]", onClick = onEncodeUrl, accentColor = colors.textMuted, modifier = Modifier.weight(1f))
                        TerminalButton(label = "[ URL DEC ]", onClick = onDecodeUrl, accentColor = colors.textMuted, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        if (uiState.transformedOutput.isNotBlank()) {
            item {
                TerminalPanel(title = "TRANSFORM OUTPUT") {
                    Text(
                        text = uiState.transformedOutput,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalButton(
                        label = "[ COPY OUTPUT ]",
                        onClick = { clipboard.setText(AnnotatedString(uiState.transformedOutput)) },
                        accentColor = colors.info,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        val h = uiState.hashes
        if (h != null) {
            item {
                TerminalPanel(title = "CRYPTOGRAPHIC DIGESTS") {
                    TerminalResultRow(key = "MD5", value = h.md5)
                    TerminalResultRow(key = "SHA-1", value = h.sha1)
                    TerminalResultRow(key = "SHA-256", value = h.sha256)
                    TerminalResultRow(key = "SHA-512", value = h.sha512)
                    Spacer(modifier = Modifier.height(8.dp))
                    TerminalButton(
                        label = "[ COPY SHA-256 ]",
                        onClick = { clipboard.setText(AnnotatedString(h.sha256)) },
                        accentColor = colors.primary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        val ex = uiState.extractedIocs
        if (ex != null) {
            item {
                TerminalPanel(title = "EXTRACTED IOCs (${ex.totalCount})") {
                    if (ex.totalCount == 0) {
                        Text(text = "> NO IOCS MATCHED", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    } else {
                        if (ex.ipv4s.isNotEmpty()) TerminalResultRow(key = "IPv4 (${ex.ipv4s.size})", value = ex.ipv4s.joinToString(", "))
                        if (ex.emails.isNotEmpty()) TerminalResultRow(key = "EMAIL (${ex.emails.size})", value = ex.emails.joinToString(", "))
                        if (ex.urls.isNotEmpty()) TerminalResultRow(key = "URL (${ex.urls.size})", value = ex.urls.joinToString(", "))
                        if (ex.hashes.isNotEmpty()) TerminalResultRow(key = "HASH (${ex.hashes.size})", value = ex.hashes.joinToString(", "))
                        if (ex.cves.isNotEmpty()) TerminalResultRow(key = "CVE (${ex.cves.size})", value = ex.cves.joinToString(", "))
                        if (ex.domains.isNotEmpty()) TerminalResultRow(key = "DOMAIN (${ex.domains.size})", value = ex.domains.joinToString(", "))
                    }
                }
            }
        }

        if (uiState.portalLinks.isNotEmpty()) {
            item {
                TerminalPanel(title = "EXTERNAL THREAT INTEL PORTALS") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.portalLinks.forEach { (label, url) ->
                            TerminalButton(
                                label = "[ $label ]",
                                onClick = { openHttpsUrl(context, url) },
                                accentColor = colors.warn
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OsintHubPreview() {
    TraceNetTheme {
        OsintHubScreen(
            uiState = OsintHubUiState(
                activeTab = OsintTab.HANDLE,
                handleInput = "octocat",
                handleSearched = true,
                handleResults = listOf(
                    HandleProfileResult("GITHUB", "FOUND", "https://github.com/octocat", "The Octocat", "REPOS:8 // FOLLOWERS:12000")
                )
            ),
            onSelectTab = {},
            onEmailChanged = {},
            onRunEmail = {},
            onHandleChanged = {},
            onRunHandle = {},
            onDomainChanged = {},
            onRunDomain = {},
            onInspectSubdomain = {},
            onIocChanged = {},
            onDefang = {},
            onRefang = {},
            onHash = {},
            onExtractIocs = {},
            onEncodeB64 = {},
            onDecodeB64 = {},
            onEncodeUrl = {},
            onDecodeUrl = {}
        )
    }
}
