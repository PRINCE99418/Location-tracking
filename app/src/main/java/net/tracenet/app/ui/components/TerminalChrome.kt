package net.tracenet.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.delay
import net.tracenet.app.ui.theme.LocalTraceColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TerminalShellOverlay(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = LocalTraceColors.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        colors.glassDeep,
                        colors.bgRoot,
                        colors.glassDeep
                    )
                )
            )
    ) {
        // Pure frosted ice-blue ambient aura, subtle frost ferns & trapped bubbles (no characters)
        ArcticGlassBackdrop(modifier = Modifier.fillMaxSize())
        content()
    }
}

@Composable
fun ArcticGlassBackdrop(modifier: Modifier = Modifier) {
    val colors = LocalTraceColors.current
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Ambient glacier-blue translucent mist glows
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.glowBlue.copy(alpha = 0.28f),
                    Color.Transparent
                ),
                center = Offset(w * 0.14f, h * 0.08f),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(w * 0.14f, h * 0.08f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.primary.copy(alpha = 0.18f),
                    Color.Transparent
                ),
                center = Offset(w * 0.90f, h * 0.86f),
                radius = w * 0.65f
            ),
            radius = w * 0.65f,
            center = Offset(w * 0.90f, h * 0.86f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.glowBlue.copy(alpha = 0.16f),
                    Color.Transparent
                ),
                center = Offset(w * 0.78f, h * 0.24f),
                radius = w * 0.48f
            ),
            radius = w * 0.48f,
            center = Offset(w * 0.78f, h * 0.24f)
        )

        // Delicate crystalline frost ferns in corners (pure botanical ice geometry)
        val frostColor = if (colors.isLight) colors.primary.copy(alpha = 0.14f) else colors.glassHighlight.copy(alpha = 0.18f)
        drawFrostFern(Offset(w, h * 0.02f), length = w * 0.22f, angleDeg = 148f, color = frostColor, depth = 2)
        drawFrostFern(Offset(w * 0.94f, h * 0.0f), length = w * 0.16f, angleDeg = 122f, color = frostColor, depth = 2)
        drawFrostFern(Offset(0f, h * 0.06f), length = w * 0.14f, angleDeg = 35f, color = frostColor.copy(alpha = frostColor.alpha * 0.72f), depth = 2)
        drawFrostFern(Offset(0f, h * 0.94f), length = w * 0.15f, angleDeg = -36f, color = frostColor.copy(alpha = frostColor.alpha * 0.72f), depth = 2)

        // Fine crystalline ice fracture lines
        val crackPath = Path().apply {
            moveTo(0f, h * 0.34f)
            lineTo(w * 0.08f, h * 0.35f)
            lineTo(w * 0.14f, h * 0.335f)
            moveTo(w * 0.72f, h * 0.14f)
            lineTo(w * 0.84f, h * 0.09f)
            lineTo(w * 0.97f, h * 0.03f)
            moveTo(w * 0.28f, h * 0.86f)
            lineTo(w * 0.36f, h * 0.94f)
            lineTo(w * 0.40f, h)
        }
        drawPath(
            path = crackPath,
            color = if (colors.isLight) colors.border.copy(alpha = 0.20f) else colors.glassHighlight.copy(alpha = 0.11f),
            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
        )

        // Subtle trapped air bubbles & ice specks
        val bubbles = listOf(
            Triple(0.18f, 0.16f, 2.2f),
            Triple(0.62f, 0.11f, 3.0f),
            Triple(0.64f, 0.13f, 1.8f),
            Triple(0.66f, 0.10f, 1.4f),
            Triple(0.76f, 0.28f, 2.6f),
            Triple(0.24f, 0.56f, 1.8f),
            Triple(0.84f, 0.62f, 2.4f),
            Triple(0.12f, 0.78f, 2.0f),
            Triple(0.55f, 0.82f, 1.6f),
            Triple(0.88f, 0.90f, 2.8f)
        )
        val bubbleRim = if (colors.isLight) colors.primary.copy(alpha = 0.22f) else colors.glassHighlight.copy(alpha = 0.18f)
        bubbles.forEach { (fx, fy, rDp) ->
            val center = Offset(w * fx, h * fy)
            val r = rDp.dp.toPx()
            drawCircle(
                color = bubbleRim,
                radius = r,
                center = center,
                style = Stroke(width = 0.9.dp.toPx())
            )
            drawCircle(
                color = colors.primary.copy(alpha = 0.08f),
                radius = r * 0.55f,
                center = center + Offset(-r * 0.2f, -r * 0.2f)
            )
        }
    }
}

private fun DrawScope.drawFrostFern(
    start: Offset,
    length: Float,
    angleDeg: Float,
    color: Color,
    depth: Int
) {
    if (depth <= 0 || length < 6f) return
    val rad = angleDeg * (PI / 180.0)
    val end = Offset(
        x = start.x + (cos(rad) * length).toFloat(),
        y = start.y + (sin(rad) * length).toFloat()
    )
    drawLine(
        color = color,
        start = start,
        end = end,
        strokeWidth = (depth * 0.7f).dp.toPx(),
        cap = StrokeCap.Round
    )
    val branchPoints = listOf(0.35f, 0.62f, 0.84f)
    branchPoints.forEach { t ->
        val p = Offset(start.x + (end.x - start.x) * t, start.y + (end.y - start.y) * t)
        val branchLen = length * (0.42f - t * 0.15f)
        drawFrostFern(p, branchLen, angleDeg + 42f, color.copy(alpha = color.alpha * 0.8f), depth - 1)
        drawFrostFern(p, branchLen, angleDeg - 42f, color.copy(alpha = color.alpha * 0.8f), depth - 1)
    }
}

@Composable
fun ScanlineOverlay(modifier: Modifier = Modifier) {
    // Kept as a no-op subtle glass sheen helper for compatibility with any caller
    val colors = LocalTraceColors.current
    Canvas(modifier = modifier) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    colors.glassHighlight.copy(alpha = 0.03f),
                    Color.Transparent
                )
            )
        )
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

    val headerShape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(headerShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            colors.bgPanel.copy(alpha = 0.84f),
                            colors.bgElevated.copy(alpha = 0.78f),
                            colors.bgPanel.copy(alpha = 0.86f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            colors.glassHighlight.copy(alpha = 0.45f),
                            colors.border.copy(alpha = 0.42f),
                            colors.primary.copy(alpha = 0.25f)
                        )
                    ),
                    shape = headerShape
                )
                .padding(horizontal = 6.dp),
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
                Spacer(modifier = Modifier.width(10.dp))
            }

            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (isOffline) colors.warn else colors.primary.copy(alpha = if (cursorVisible) 1f else 0.45f)
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.terminal_prompt_prefix, screenName.uppercase()),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onCliClick != null) {
                IconButton(
                    onClick = onCliClick,
                    modifier = Modifier
                        .testTag("header_cli_button")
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

        if (!hudSummary.isNullOrBlank()) {
            val stripShape = RoundedCornerShape(50)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(stripShape)
                    .background(colors.glassDeep.copy(alpha = 0.65f))
                    .border(1.dp, colors.border.copy(alpha = 0.35f), stripShape)
                    .padding(horizontal = 14.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = hudSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isOffline) colors.warn else colors.primary)
                    )
                    Text(
                        text = if (isOffline) "OFFLINE" else "LIVE",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isOffline) colors.warn else colors.primary
                    )
                }
            }
        }

        if (isOffline) {
            val warnShape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(warnShape)
                    .background(colors.warn.copy(alpha = 0.14f))
                    .border(1.dp, colors.warn.copy(alpha = 0.55f), warnShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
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
    val dockShape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(dockShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            colors.bgElevated.copy(alpha = 0.86f),
                            colors.bgPanel.copy(alpha = 0.90f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            colors.glassHighlight.copy(alpha = 0.48f),
                            colors.border.copy(alpha = 0.35f)
                        )
                    ),
                    shape = dockShape
                )
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TerminalTab.entries.forEach { tab ->
                val isSelected = tab == activeTab
                val baseLabel = stringResource(tab.labelRes).removePrefix("[").removeSuffix("]").trim()
                val pillShape = RoundedCornerShape(22.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(pillShape)
                        .background(
                            if (isSelected) {
                                Brush.verticalGradient(
                                    colors = listOf(
                                        colors.primary.copy(alpha = 0.34f),
                                        colors.glowBlue.copy(alpha = 0.28f)
                                    )
                                )
                            } else {
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    1.dp,
                                    colors.glassHighlight.copy(alpha = 0.55f),
                                    pillShape
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onTabSelected(tab) }
                        .testTag("nav_tab_${tab.routeKey}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = baseLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) (if (colors.isLight) colors.primary else colors.glassHighlight) else colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
