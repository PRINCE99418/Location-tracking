package net.tracenet.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.delay
import net.tracenet.app.ui.theme.LocalTraceColors

@Composable
fun TerminalShellOverlay(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = LocalTraceColors.current
    val flickerTransition = rememberInfiniteTransition(label = "crt_flicker")
    val flickerAlpha by flickerTransition.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "crt_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgRoot)
            .graphicsLayer { alpha = flickerAlpha }
    ) {
        content()
        ScanlineOverlay(modifier = Modifier.fillMaxSize())
    }
}

@Composable
fun ScanlineOverlay(modifier: Modifier = Modifier) {
    val colors = LocalTraceColors.current
    Canvas(modifier = modifier) {
        val lineHeightPx = 4.dp.toPx()
        val gapPx = 2.dp.toPx()
        val stepPx = lineHeightPx + gapPx
        var y = 0f
        while (y < size.height) {
            drawRect(
                color = colors.primary.copy(alpha = 0.05f),
                topLeft = Offset(0f, y),
                size = Size(size.width, lineHeightPx)
            )
            y += stepPx
        }
    }
}

@Composable
fun TerminalHeaderBar(
    screenName: String,
    isOffline: Boolean,
    showBack: Boolean = false,
    onBack: (() -> Unit)? = null,
    onCliClick: (() -> Unit)? = null,
    onHistoryClick: (() -> Unit)? = null,
    onSettingsClick: (() -> Unit)? = null,
    hudSummary: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    var cursorVisible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500L)
            cursorVisible = !cursorVisible
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bgPanel)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBack && onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("header_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(8.dp))
            }

            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.terminal_prompt_prefix, screenName.lowercase()),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .width(8.dp)
                        .height(15.dp)
                        .background(
                            if (cursorVisible) colors.primary else colors.primary.copy(alpha = 0f)
                        )
                )
            }

            if (onCliClick != null) {
                IconButton(
                    onClick = onCliClick,
                    modifier = Modifier.testTag("header_cli_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Terminal,
                        contentDescription = stringResource(R.string.cd_cli),
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (onHistoryClick != null) {
                IconButton(
                    onClick = onHistoryClick,
                    modifier = Modifier.testTag("header_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = stringResource(R.string.cd_history),
                        tint = colors.text,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (onSettingsClick != null) {
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.testTag("header_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.cd_settings),
                        tint = colors.text,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.border)
        )

        if (!hudSummary.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgRoot)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = hudSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primaryDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isOffline) "NET:OFFLINE" else "NET:LIVE",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOffline) colors.warn else colors.primary
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.border)
            )
        }

        if (isOffline) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.warn.copy(alpha = 0.14f))
                    .border(1.dp, colors.warn)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("offline_banner")
            ) {
                Text(
                    text = stringResource(R.string.offline_banner),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.warn
                )
            }
        }
    }
}

enum class TerminalTab(val routeKey: String, val labelRes: Int) {
    SCAN("scan", R.string.nav_scan),
    INTEL("intel", R.string.nav_intel),
    TRACE("trace", R.string.nav_trace),
    ID("id", R.string.nav_id),
    LOG("log", R.string.nav_log)
}

@Composable
fun TerminalBottomBar(
    activeTab: TerminalTab,
    onTabSelected: (TerminalTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bgPanel)
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.border)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TerminalTab.entries.forEach { tab ->
                val isSelected = tab == activeTab
                val baseLabel = stringResource(tab.labelRes)
                val displayLabel = if (isSelected) "> $baseLabel" else baseLabel
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .background(
                            if (isSelected) colors.primary.copy(alpha = 0.12f) else colors.bgPanel
                        )
                        .clickable { onTabSelected(tab) }
                        .testTag("nav_tab_${tab.routeKey}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = displayLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (isSelected) colors.primary else colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
