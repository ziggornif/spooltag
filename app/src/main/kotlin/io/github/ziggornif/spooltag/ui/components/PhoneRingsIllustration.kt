package io.github.ziggornif.spooltag.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun PhoneRingsIllustration(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Canvas(modifier.size(148.dp, 120.dp).testTag("phoneRingsIllustration")) {
        val ringStroke = Stroke(2.dp.toPx())
        drawCircle(colors.primary.copy(alpha = 0.18f), 56.dp.toPx(), style = ringStroke)
        drawCircle(colors.primary.copy(alpha = 0.35f), 42.dp.toPx(), style = ringStroke)
        drawCircle(colors.primary, 28.dp.toPx(), style = ringStroke)

        val phonePosition = center + Offset(-14.dp.toPx(), -26.dp.toPx())
        val phoneSize = Size(28.dp.toPx(), 52.dp.toPx())
        val phoneCorners = CornerRadius(6.dp.toPx())
        drawRoundRect(colors.background, phonePosition, phoneSize, phoneCorners)
        drawRoundRect(
            colors.onSurface,
            phonePosition,
            phoneSize,
            phoneCorners,
            style = Stroke(2.5.dp.toPx()),
        )
        drawRoundRect(
            colors.onSurface,
            topLeft = center + Offset(-5.dp.toPx(), 18.dp.toPx()),
            size = Size(10.dp.toPx(), 2.5.dp.toPx()),
            cornerRadius = CornerRadius(1.25.dp.toPx()),
        )
    }
}
