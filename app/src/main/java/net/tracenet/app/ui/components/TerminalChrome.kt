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
                        colors.bgRoot,
                        colors.glassDeep,
                        colors.bgPanel.copy(alpha = if (colors.isLight) 0.92f else 0.88f),
                        colors.bgRoot
                    )
                )
            )
    ) {
        // Pure frosted ice-blue glass: faceted ice, inner rim glow, frost ferns, cracks & bubbles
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

        // Subtle low-poly crystalline ice facets underneath the frost
        val facetAlpha = if (colors.isLight) 0.14f else 0.16f
        val facets = listOf(
            Triple(Offset(0f, 0f), Offset(w * 0.56f, 0f), Offset(w * 0.24f, h * 0.28f)) to colors.bgElevated.copy(alpha = facetAlpha * 1.1f),
            Triple(Offset(w * 0.56f, 0f), Offset(w, 0f), Offset(w * 0.68f, h * 0.30f)) to colors.glowBlue.copy(alpha = facetAlpha * 0.85f),
            Triple(Offset(0f, h * 0.22f), Offset(w * 0.40f, h * 0.44f), Offset(0f, h * 0.68f)) to colors.glassDeep.copy(alpha = facetAlpha * 1.4f),
            Triple(Offset(w, h * 0.18f), Offset(w * 0.62f, h * 0.50f), Offset(w, h * 0.72f)) to colors.bgElevated.copy(alpha = facetAlpha * 1.2f),
            Triple(Offset(w * 0.26f, h * 0.52f), Offset(w * 0.72f, h * 0.46f), Offset(w * 0.48f, h * 0.88f)) to colors.glowBlue.copy(alpha = facetAlpha * 0.65f),
            Triple(Offset(0f, h * 0.74f), Offset(w * 0.48f, h * 0.88f), Offset(0f, h)) to colors.bgElevated.copy(alpha = facetAlpha),
            Triple(Offset(w * 0.48f, h * 0.88f), Offset(w, h * 0.70f), Offset(w, h)) to colors.glowBlue.copy(alpha = facetAlpha * 0.9f)
        )
        facets.forEach { (pts, col) ->
            val path = Path().apply {
                moveTo(pts.first.x, pts.first.y)
                lineTo(pts.second.x, pts.second.y)
                lineTo(pts.third.x, pts.third.y)
                close()
            }
            drawPath(path = path, color = col)
            drawPath(
                path = path,
                color = colors.glassHighlight.copy(alpha = if (colors.isLight) 0.06f else 0.035f),
                style = Stroke(width = 0.6.dp.toPx())
            )
        }

        // Ambient frosted glacier-blue mist blooms matching the reference corners
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.glowBlue.copy(alpha = if (colors.isLight) 0.28f else 0.40f), Color.Transparent),
                center = Offset(w * 0.08f, h * 0.06f),
                radius = w * 0.82f
            ),
            radius = w * 0.82f,
            center = Offset(w * 0.08f, h * 0.06f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.glowBlue.copy(alpha = if (colors.isLight) 0.26f else 0.36f), Color.Transparent),
                center = Offset(w * 0.94f, h * 0.14f),
                radius = w * 0.68f
            ),
            radius = w * 0.68f,
            center = Offset(w * 0.94f, h * 0.14f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.primary.copy(alpha = if (colors.isLight) 0.22f else 0.30f), Color.Transparent),
                center = Offset(w * 0.92f, h * 0.86f),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(w * 0.92f, h * 0.86f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.glowBlue.copy(alpha = if (colors.isLight) 0.20f else 0.28f), Color.Transparent),
                center = Offset(w * 0.08f, h * 0.92f),
                radius = w * 0.64f
            ),
            radius = w * 0.64f,
            center = Offset(w * 0.08f, h * 0.92f)
        )

        // Frosted inner perimeter edge glow framing the full viewport
        val edgeGlowAlpha = if (colors.isLight) 0.16f else 0.18f
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(colors.border.copy(alpha = edgeGlowAlpha), Color.Transparent),
                startX = 0f,
                endX = w * 0.12f
            )
        )
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, colors.border.copy(alpha = edgeGlowAlpha)),
                startX = w * 0.88f,
                endX = w
            )
        )
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(colors.glassHighlight.copy(alpha = edgeGlowAlpha * 0.9f), Color.Transparent),
                startY = 0f,
                endY = h * 0.06f
            )
        )
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, colors.border.copy(alpha = edgeGlowAlpha * 1.1f)),
                startY = h * 0.93f,
                endY = h
            )
        )

        // Delicate crystalline frost ferns creeping from corners (matching screenshot top-right & top-left)
        val frostColor = if (colors.isLight) colors.primary.copy(alpha = 0.18f) else colors.glassHighlight.copy(alpha = 0.26f)
        drawFrostFern(Offset(w, h * 0.02f), length = w * 0.28f, angleDeg = 146f, color = frostColor, depth = 3)
        drawFrostFern(Offset(w * 0.92f, 0f), length = w * 0.20f, angleDeg = 118f, color = frostColor.copy(alpha = frostColor.alpha * 0.85f), depth = 2)
        drawFrostFern(Offset(0f, h * 0.05f), length = w * 0.17f, angleDeg = 34f, color = frostColor.copy(alpha = frostColor.alpha * 0.78f), depth = 2)
        drawFrostFern(Offset(0f, h * 0.95f), length = w * 0.18f, angleDeg = -34f, color = frostColor.copy(alpha = frostColor.alpha * 0.70f), depth = 2)
        drawFrostFern(Offset(w, h * 0.92f), length = w * 0.16f, angleDeg = -142f, color = frostColor.copy(alpha = frostColor.alpha * 0.65f), depth = 2)

        // Fine jagged white crystalline ice fracture lines
        val crackColor = if (colors.isLight) colors.border.copy(alpha = 0.28f) else colors.glassHighlight.copy(alpha = 0.26f)
        val crackPath = Path().apply {
            // Top-right sweeping crack
            moveTo(w * 0.66f, h * 0.15f)
            lineTo(w * 0.75f, h * 0.11f)
            lineTo(w * 0.86f, h * 0.07f)
            lineTo(w * 0.98f, h * 0.015f)
            // Mid-left hairline fracture
            moveTo(0f, h * 0.36f)
            lineTo(w * 0.09f, h * 0.37f)
            lineTo(w * 0.15f, h * 0.355f)
            moveTo(w * 0.09f, h * 0.37f)
            lineTo(w * 0.11f, h * 0.40f)
            // Lower sweeping arc crack
            moveTo(w * 0.30f, h * 0.79f)
            lineTo(w * 0.37f, h * 0.87f)
            lineTo(w * 0.41f, h * 0.96f)
            lineTo(w * 0.43f, h)
        }
        drawPath(
            path = crackPath,
            color = crackColor,
            style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round)
        )

        // Crisp subtle horizontal specular hairline glints inside the ice
        val glintColor = colors.glassHighlight.copy(alpha = if (colors.isLight) 0.16f else 0.19f)
        listOf(
            Triple(0.18f, 0.71f, 0.08f),
            Triple(0.28f, 0.72f, 0.04f),
            Triple(0.76f, 0.70f, 0.06f),
            Triple(0.10f, 0.83f, 0.05f),
            Triple(0.45f, 0.89f, 0.05f)
        ).forEach { (fx, fy, fw) ->
            drawLine(
                color = glintColor,
                start = Offset(w * fx, h * fy),
                end = Offset(w * (fx + fw), h * fy),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Trapped micro air bubbles with crisp rim highlight
        val bubbles = listOf(
            Triple(0.18f, 0.16f, 2.2f),
            Triple(0.56f, 0.10f, 2.8f),
            Triple(0.58f, 0.12f, 1.8f),
            Triple(0.60f, 0.09f, 1.5f),
            Triple(0.54f, 0.13f, 1.3f),
            Triple(0.75f, 0.27f, 2.4f),
            Triple(0.21f, 0.56f, 2.0f),
            Triple(0.84f, 0.62f, 2.6f),
            Triple(0.14f, 0.76f, 2.1f),
            Triple(0.50f, 0.82f, 1.8f),
            Triple(0.86f, 0.88f, 2.8f),
            Triple(0.82f, 0.91f, 1.5f)
        )
        val bubbleRim = if (colors.isLight) colors.primary.copy(alpha = 0.26f) else colors.glassHighlight.copy(alpha = 0.34f)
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
                color = colors.glassHighlight.copy(alpha = if (colors.isLight) 0.12f else 0.20f),
                radius = r * 0.42f,
                center = center + Offset(-r * 0.24f, -r * 0.24f)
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
    if (depth <= 0 || length < 5f) return
    val rad = angleDeg * (PI / 180.0)
    val end = Offset(
        x = start.x + (cos(rad) * length).toFloat(),
        y = start.y + (sin(rad) * length).toFloat()
    )
    drawLine(
        color = color,
        start = start,
        end = end,
        strokeWidth = (depth * 0.6f).dp.toPx(),
        cap = StrokeCap.Round
    )
    val branchPoints = listOf(0.28f, 0.54f, 0.78f)
    branchPoints.forEach { t ->
        val p = Offset(start.x + (end.x - start.x) * t, start.y + (end.y - start.y) * t)
        val branchLen = length * (0.44f - t * 0.14f)
        drawFrostFern(p, branchLen, angleDeg + 44f, color.copy(alpha = color.alpha * 0.78f), depth - 1)
        drawFrostFern(p, branchLen, angleDeg - 44f, color.copy(alpha = color.alpha * 0.78f), depth - 1)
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

    val headerShape = RoundedCornerShape(28.dp)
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
                .height(56.dp)
                .clip(headerShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            colors.bgElevated.copy(alpha = if (colors.isLight) 0.80f else 0.78f),
                            colors.bgPanel.copy(alpha = if (colors.isLight) 0.74f else 0.72f),
                            colors.bgElevated.copy(alpha = if (colors.isLight) 0.82f else 0.80f)
                        )
                    )
                )
                .border(
                    width = 3.5.dp,
                    color = colors.glowBlue.copy(alpha = if (colors.isLight) 0.20f else 0.24f),
                    shape = headerShape
                )
                .border(
                    width = 1.4.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            colors.glassHighlight.copy(alpha = if (colors.isLight) 0.78f else 0.74f),
                            colors.border.copy(alpha = if (colors.isLight) 0.56f else 0.54f),
                            colors.glassHighlight.copy(alpha = if (colors.isLight) 0.62f else 0.58f)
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
                            colors.bgElevated.copy(alpha = if (colors.isLight) 0.84f else 0.80f),
                            colors.bgPanel.copy(alpha = if (colors.isLight) 0.80f else 0.84f)
                        )
                    )
                )
                .border(
                    width = 3.5.dp,
                    color = colors.glowBlue.copy(alpha = if (colors.isLight) 0.20f else 0.26f),
                    shape = dockShape
                )
                .border(
                    width = 1.4.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            colors.glassHighlight.copy(alpha = if (colors.isLight) 0.78f else 0.74f),
                            colors.border.copy(alpha = if (colors.isLight) 0.56f else 0.54f),
                            colors.glassHighlight.copy(alpha = if (colors.isLight) 0.62f else 0.58f)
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
                val pillShape = RoundedCornerShape(24.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(pillShape)
                        .background(
                            if (isSelected) {
                                if (colors.isLight) {
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            colors.primary.copy(alpha = 0.18f),
                                            colors.glowBlue.copy(alpha = 0.22f)
                                        )
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            colors.primary.copy(alpha = 0.94f),
                                            colors.info.copy(alpha = 0.84f)
                                        )
                                    )
                                }
                            } else {
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    1.2.dp,
                                    colors.glassHighlight.copy(alpha = 0.85f),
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
                        color = when {
                            isSelected && !colors.isLight -> colors.onPrimaryInverted
                            isSelected && colors.isLight -> colors.primary
                            else -> colors.textMuted
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
