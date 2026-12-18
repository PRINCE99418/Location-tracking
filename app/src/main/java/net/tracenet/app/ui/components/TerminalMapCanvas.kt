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
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import net.tracenet.app.ui.theme.LocalTraceColors
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

data class MapPinPoint(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = 5000.0,
    val label: String = ""
)

/**
 * Dark Mapbox-style tactical vector map with coordinate graticule,
 * animated radar sweep, zoom controls, and phosphor-green circle overlays.
 */
@Composable
fun TerminalMapCanvas(
    pin: MapPinPoint?,
    modifier: Modifier = Modifier,
    height: Dp = 210.dp
) {
    val colors = LocalTraceColors.current
    val mapCd = stringResource(R.string.cd_map)
    var zoom by remember(pin) { mutableFloatStateOf(if (pin != null) 2.2f else 1.0f) }
    var panOffset by remember(pin) { mutableStateOf(Offset.Zero) }

    val sweepTransition = rememberInfiniteTransition(label = "radar_sweep")
    val sweepAngle by sweepTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep_angle"
    )

    val mapShape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(mapShape)
            .background(colors.glassDeep.copy(alpha = 0.86f))
            .border(1.dp, colors.border.copy(alpha = 0.52f), mapShape)
            .semantics { contentDescription = mapCd }
            .pointerInput(pin) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    zoom = (zoom * gestureZoom).coerceIn(1f, 8f)
                    panOffset = Offset(
                        x = (panOffset.x + pan.x).coerceIn(-400f, 400f),
                        y = (panOffset.y + pan.y).coerceIn(-250f, 250f)
                    )
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Grid lines (dark Mapbox-style vector graticule)
            val cols = 12
            val rows = 6
            for (i in 1 until cols) {
                val x = w * i / cols
                drawLine(
                    color = colors.border.copy(alpha = 0.7f),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 1f
                )
                // Top ruler tick
                drawLine(
                    color = colors.primary.copy(alpha = 0.35f),
                    start = Offset(x, 0f),
                    end = Offset(x, 4.dp.toPx()),
                    strokeWidth = 1f
                )
            }
            for (j in 1 until rows) {
                val y = h * j / rows
                drawLine(
                    color = colors.border.copy(alpha = 0.7f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f
                )
                // Left ruler tick
                drawLine(
                    color = colors.primary.copy(alpha = 0.35f),
                    start = Offset(0f, y),
                    end = Offset(4.dp.toPx(), y),
                    strokeWidth = 1f
                )
            }

            fun project(lat: Double, lon: Double): Offset {
                val centerLat = pin?.latitude ?: 20.0
                val centerLon = pin?.longitude ?: 45.0
                val baseX = ((lon - centerLon) / 360.0) * w * zoom + (w / 2f) + panOffset.x
                val baseY = ((centerLat - lat) / 180.0) * h * zoom + (h / 2f) + panOffset.y
                return Offset(baseX.toFloat(), baseY.toFloat())
            }

            // Simplified vector landmass contours for dark map context
            val continents = listOf(
                listOf(
                    36.0 to -9.0, 50.0 to 2.0, 55.0 to 38.0, 62.0 to 90.0,
                    50.0 to 135.0, 35.0 to 130.0, 22.0 to 114.0, 10.0 to 105.0,
                    8.0 to 77.0, 24.0 to 67.0, 25.0 to 55.0, 13.0 to 44.0,
                    31.0 to 32.0, 36.0 to -9.0
                ),
                listOf(
                    35.0 to -6.0, 31.0 to 32.0, 12.0 to 51.0, -25.0 to 35.0,
                    -34.0 to 18.0, 5.0 to 9.0, 15.0 to -17.0, 35.0 to -6.0
                ),
                listOf(
                    60.0 to -140.0, 50.0 to -60.0, 25.0 to -80.0, 10.0 to -75.0,
                    -5.0 to -35.0, -52.0 to -68.0, -18.0 to -72.0, 18.0 to -105.0,
                    48.0 to -125.0, 60.0 to -140.0
                )
            )
            continents.forEach { poly ->
                val path = Path()
                poly.forEachIndexed { index, (lat, lon) ->
                    val pt = project(lat, lon)
                    if (index == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                }
                drawPath(
                    path = path,
                    color = colors.bgElevated,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            // Target green circle overlays + radar sweep
            if (pin != null) {
                val center = project(pin.latitude, pin.longitude)
                val metersPerPx = max(50.0, 40000.0 / zoom) * cos(Math.toRadians(pin.latitude)).coerceAtLeast(0.2)
                val rawRadius = (pin.radiusMeters / metersPerPx).toFloat()
                val ringRadius = min(max(rawRadius, 18.dp.toPx()), min(w, h) * 0.42f)

                drawArc(
                    color = colors.primary.copy(alpha = 0.22f),
                    startAngle = sweepAngle,
                    sweepAngle = 48f,
                    useCenter = true,
                    topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f)
                )

                drawCircle(
                    color = colors.primary.copy(alpha = 0.14f),
                    radius = ringRadius,
                    center = center
                )
                drawCircle(
                    color = colors.primary.copy(alpha = 0.65f),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = 1.2.dp.toPx())
                )
                drawCircle(
                    color = colors.primary.copy(alpha = 0.85f),
                    radius = 7.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = colors.primary,
                    radius = 3.dp.toPx(),
                    center = center
                )
                val tick = 14.dp.toPx()
                drawLine(colors.primary, Offset(center.x - tick, center.y), Offset(center.x - 9.dp.toPx(), center.y), 1.5f)
                drawLine(colors.primary, Offset(center.x + 9.dp.toPx(), center.y), Offset(center.x + tick, center.y), 1.5f)
                drawLine(colors.primary, Offset(center.x, center.y - tick), Offset(center.x, center.y - 9.dp.toPx()), 1.5f)
                drawLine(colors.primary, Offset(center.x, center.y + 9.dp.toPx()), Offset(center.x, center.y + tick), 1.5f)
            }
        }

        // Top-right tactical zoom controls
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                "+" to { zoom = (zoom * 1.4f).coerceIn(1f, 8f) },
                "-" to { zoom = (zoom / 1.4f).coerceIn(1f, 8f) },
                "RST" to {
                    zoom = if (pin != null) 2.2f else 1.0f
                    panOffset = Offset.Zero
                }
            ).forEach { (label, action) ->
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.bgPanel.copy(alpha = 0.88f))
                        .border(1.dp, colors.border.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .clickable { action() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("map_ctrl_$label"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary
                    )
                }
            }
        }

        if (pin != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.bgPanel.copy(alpha = 0.86f))
                    .border(1.dp, colors.border.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "${String.format(Locale.US, "%.4f", pin.latitude)}, ${String.format(Locale.US, "%.4f", pin.longitude)} // ±${pin.radiusMeters.toInt()}M // Z:${String.format(Locale.US, "%.1f", zoom)}X",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary
                )
                if (pin.label.isNotBlank()) {
                    Text(
                        text = pin.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }
        }
    }
}
