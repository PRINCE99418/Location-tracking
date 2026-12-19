package net.tracenet.app.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.delay
import net.tracenet.app.ui.theme.LocalTraceColors
import kotlin.math.roundToInt

fun triggerTerminalHaptic(context: Context) {
    runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            mgr?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}

@Composable
fun Modifier.frostedGlassOutline(
    cornerRadius: androidx.compose.ui.unit.Dp = 26.dp,
    accentColor: Color? = null
): Modifier {
    val colors = LocalTraceColors.current
    val rim = accentColor ?: colors.border
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .clip(shape)
        .border(
            width = 1.4.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    colors.glassHighlight.copy(alpha = if (colors.isLight) 0.72f else 0.68f),
                    rim.copy(alpha = if (colors.isLight) 0.56f else 0.52f),
                    colors.glassHighlight.copy(alpha = if (colors.isLight) 0.62f else 0.60f)
                )
            ),
            shape = shape
        )
        .padding(1.2.dp)
        .border(
            width = 0.8.dp,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    colors.glowBlue.copy(alpha = 0.40f),
                    colors.glassHighlight.copy(alpha = 0.16f),
                    colors.glowBlue.copy(alpha = 0.40f)
                )
            ),
            shape = RoundedCornerShape((cornerRadius - 1.dp).coerceAtLeast(4.dp))
        )
}

@Composable
fun TerminalPanel(
    modifier: Modifier = Modifier,
    title: String? = null,
    backgroundColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalTraceColors.current
    val shape = RoundedCornerShape(26.dp)
    val bgBrush = if (backgroundColor != null) {
        Brush.verticalGradient(listOf(backgroundColor.copy(alpha = 0.86f), backgroundColor.copy(alpha = 0.74f)))
    } else {
        Brush.linearGradient(
            colors = listOf(
                colors.bgElevated.copy(alpha = if (colors.isLight) 0.78f else 0.72f),
                colors.bgPanel.copy(alpha = if (colors.isLight) 0.74f else 0.68f),
                colors.glassDeep.copy(alpha = if (colors.isLight) 0.76f else 0.74f)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgBrush)
            // Outer soft frosted edge halo simulating thick cold glass
            .border(
                width = 4.dp,
                color = colors.glowBlue.copy(alpha = if (colors.isLight) 0.20f else 0.24f),
                shape = shape
            )
            // Crisp specular frosted ice-blue rim outline
            .border(
                width = 1.4.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        colors.glassHighlight.copy(alpha = if (colors.isLight) 0.78f else 0.72f),
                        colors.border.copy(alpha = if (colors.isLight) 0.60f else 0.54f),
                        colors.glassHighlight.copy(alpha = if (colors.isLight) 0.64f else 0.62f)
                    )
                ),
                shape = shape
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            colors.glowBlue.copy(alpha = if (colors.isLight) 0.06f else 0.14f),
                            Color.Transparent
                        )
                    )
                )
                .padding(16.dp)
        ) {
            if (title != null) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (colors.isLight) colors.primary else colors.glassHighlight,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }
            content()
        }
    }
}

@Composable
fun TerminalButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color? = null,
    testTag: String? = null
) {
    val colors = LocalTraceColors.current
    val context = LocalContext.current
    val isPrimaryAction = accentColor == null
    val baseAccent = accentColor ?: colors.primary
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(24.dp)

    val fillBrush = when {
        !enabled -> Brush.verticalGradient(
            listOf(colors.bgElevated.copy(alpha = 0.28f), colors.glassDeep.copy(alpha = 0.28f))
        )
        isPrimaryAction && !colors.isLight -> Brush.verticalGradient(
            if (isPressed) {
                listOf(colors.glassHighlight, colors.primary)
            } else {
                listOf(
                    colors.primary.copy(alpha = 0.94f),
                    colors.info.copy(alpha = 0.84f)
                )
            }
        )
        isPressed -> Brush.verticalGradient(
            listOf(baseAccent.copy(alpha = 0.95f), baseAccent.copy(alpha = 0.80f))
        )
        else -> Brush.verticalGradient(
            listOf(baseAccent.copy(alpha = 0.24f), colors.bgElevated.copy(alpha = 0.30f))
        )
    }
    val textColor = when {
        !enabled -> colors.textMuted
        isPrimaryAction && !colors.isLight -> colors.onPrimaryInverted
        isPressed -> colors.onPrimaryInverted
        colors.isLight -> colors.primary
        else -> colors.glassHighlight
    }
    val borderBrush = if (enabled) {
        Brush.verticalGradient(
            listOf(
                colors.glassHighlight.copy(alpha = if (isPrimaryAction) 0.90f else 0.68f),
                baseAccent.copy(alpha = if (isPrimaryAction) 0.72f else 0.54f)
            )
        )
    } else {
        Brush.verticalGradient(listOf(colors.border.copy(alpha = 0.25f), colors.border.copy(alpha = 0.25f)))
    }
    val cleanLabel = label.removePrefix("[").removeSuffix("]").trim()

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .clip(shape)
            .background(fillBrush)
            .border(
                width = if (isPrimaryAction && enabled) 2.5.dp else 1.2.dp,
                color = if (isPrimaryAction && enabled) colors.glowBlue.copy(alpha = 0.32f) else Color.Transparent,
                shape = shape
            )
            .border(1.2.dp, borderBrush, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null
            ) {
                triggerTerminalHaptic(context)
                onClick()
            }
            .let { if (testTag != null) it.testTag(testTag) else it }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = cleanLabel.uppercase(),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TerminalInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 10,
    testTag: String? = null
) {
    val colors = LocalTraceColors.current
    val shape = RoundedCornerShape(20.dp)
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted,
            modifier = Modifier.padding(start = 6.dp, bottom = 5.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colors.glassDeep.copy(alpha = 0.78f),
                            colors.bgPanel.copy(alpha = 0.62f)
                        )
                    )
                )
                .border(
                    width = 1.2.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            colors.glassHighlight.copy(alpha = 0.42f),
                            colors.border.copy(alpha = 0.52f)
                        )
                    ),
                    shape = shape
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textMuted.copy(alpha = 0.70f)
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.text),
                cursorBrush = SolidColor(colors.primary),
                singleLine = singleLine,
                minLines = minLines,
                maxLines = maxLines,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                modifier = Modifier
                    .fillMaxWidth()
                    .let { if (testTag != null) it.testTag(testTag) else it }
            )
        }
    }
}

@Composable
fun AsciiProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    widthChars: Int = 16,
    label: String? = null
) {
    val colors = LocalTraceColors.current
    val clamped = progress.coerceIn(0f, 1f)
    val pct = (clamped * 100).roundToInt()
    val trackShape = RoundedCornerShape(50)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label?.uppercase() ?: "PROGRESS",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.primary
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(trackShape)
                .background(colors.glassDeep.copy(alpha = 0.78f))
                .border(0.5.dp, colors.border.copy(alpha = 0.4f), trackShape)
        ) {
            if (clamped > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(clamped)
                        .height(8.dp)
                        .clip(trackShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(colors.glowBlue, colors.primary, colors.glassHighlight)
                            )
                        )
                )
            }
        }
    }
}

enum class ChipTone {
    FOUND, NOT_FOUND, BLOCKED, NO_KEY, LIMIT, TIMEOUT, READY, DISABLED, INVALID, INFO, WARN
}

@Composable
fun StatusChip(
    label: String,
    tone: ChipTone,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val chipColor = when (tone) {
        ChipTone.FOUND, ChipTone.READY -> colors.primary
        ChipTone.NOT_FOUND, ChipTone.DISABLED -> colors.textMuted
        ChipTone.BLOCKED, ChipTone.WARN -> colors.warn
        ChipTone.NO_KEY, ChipTone.INFO -> colors.info
        ChipTone.LIMIT, ChipTone.TIMEOUT, ChipTone.INVALID -> colors.danger
    }
    val shape = RoundedCornerShape(50)
    val formatted = label.removePrefix("[").removeSuffix("]").trim().uppercase()
    Box(
        modifier = modifier
            .clip(shape)
            .background(chipColor.copy(alpha = 0.16f))
            .border(1.dp, chipColor.copy(alpha = 0.48f), shape)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(
            text = formatted,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = chipColor,
            maxLines = 1
        )
    }
}

@Composable
fun ConfidenceBlocks(
    confidence: Float,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val activeBlocks = (confidence.coerceIn(0f, 1f) * 5f).roundToInt().coerceIn(0, 5)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(5) { idx ->
            val filled = idx < activeBlocks
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (filled) colors.primary else colors.border.copy(alpha = 0.3f))
            )
        }
    }
}

@Composable
fun TerminalResultRow(
    key: String,
    value: String,
    confidence: Float? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "• ",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.primary
        )
        Text(
            text = "${key.uppercase()}: ",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.text,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (confidence != null) {
            Spacer(modifier = Modifier.width(8.dp))
            ConfidenceBlocks(confidence = confidence)
        }
    }
}

@Composable
fun TerminalErrorBlock(
    message: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.danger.copy(alpha = 0.14f))
            .border(1.dp, colors.danger.copy(alpha = 0.52f), shape)
            .padding(12.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.danger
        )
    }
}

@Composable
fun TerminalEmptyState(
    hint: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    TerminalPanel(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "◈",
                style = MaterialTheme.typography.displayLarge,
                color = colors.primary.copy(alpha = 0.72f)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.no_data_in_buffer).removePrefix(">").trim(),
                style = MaterialTheme.typography.titleMedium,
                color = colors.text
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = hint.removePrefix(">").trim(),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted
            )
        }
    }
}

@Composable
fun TypewriterHeadline(
    text: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalTraceColors.current
    var visibleCount by remember(text) { mutableStateOf(0) }
    LaunchedEffect(text) {
        visibleCount = 0
        for (i in 1..text.length) {
            visibleCount = i
            delay(12L)
        }
    }
    Text(
        text = text.take(visibleCount),
        style = MaterialTheme.typography.headlineMedium,
        color = if (colors.isLight) colors.primary else colors.glassHighlight,
        modifier = modifier
    )
}

@Composable
fun TerminalModalSheet(
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalTraceColors.current
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it },
        exit = slideOutVertically { it }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bgRoot.copy(alpha = 0.78f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(sheetShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                colors.bgElevated.copy(alpha = 0.94f),
                                colors.bgPanel.copy(alpha = 0.96f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                colors.glassHighlight.copy(alpha = 0.55f),
                                colors.border.copy(alpha = 0.35f)
                            )
                        ),
                        shape = sheetShape
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(44.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.glassHighlight.copy(alpha = 0.35f))
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.primary
                )
                Spacer(modifier = Modifier.height(12.dp))
                content()
            }
        }
    }
}
