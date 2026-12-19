package net.tracenet.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import net.tracenet.app.ui.theme.LocalTraceColors

@Composable
fun TerminalQrCode(
    content: String,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 148.dp
) {
    val colors = LocalTraceColors.current
    val cd = stringResource(R.string.cd_qr_code)
    val matrix = remember(content) {
        if (content.isBlank()) null
        else runCatching {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 33, 33, hints)
        }.getOrNull()
    }

    if (matrix != null) {
        val qrShape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
        Box(
            modifier = modifier
                .background(colors.glassDeep.copy(alpha = 0.85f), qrShape)
                .border(1.dp, colors.primary.copy(alpha = 0.55f), qrShape)
                .padding(10.dp)
                .semantics { contentDescription = cd }
        ) {
            Canvas(modifier = Modifier.size(sizeDp)) {
                val cols = matrix.width
                val rows = matrix.height
                val cellW = size.width / cols.toFloat()
                val cellH = size.height / rows.toFloat()
                for (y in 0 until rows) {
                    for (x in 0 until cols) {
                        if (matrix.get(x, y)) {
                            drawRect(
                                color = colors.primary,
                                topLeft = Offset(x * cellW, y * cellH),
                                size = Size(cellW + 0.5f, cellH + 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }
}
