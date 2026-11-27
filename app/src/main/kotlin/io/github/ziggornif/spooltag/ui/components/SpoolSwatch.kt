package io.github.ziggornif.spooltag.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme

@Composable
internal fun SpoolSwatch(color: Color?, size: Dp, modifier: Modifier = Modifier) {
    val ring = SpoolTagTheme.colors.swatchRing
    Canvas(modifier.size(size)) {
        val radius = this.size.minDimension / 2
        val stroke = 2.dp.toPx().coerceAtMost(radius)
        if (radius <= 0f) return@Canvas

        color?.let { drawCircle(it, radius) }
        if (color != null && color.alpha < 1f) {
            val bounds = Rect(center, radius)
            clipPath(Path().apply { addOval(bounds) }) {
                val spacing = 5.dp.toPx()
                var x = bounds.left - bounds.height
                while (x < bounds.right) {
                    drawLine(
                        ring,
                        Offset(x, bounds.bottom),
                        Offset(x + bounds.height, bounds.top),
                        strokeWidth = 1.dp.toPx(),
                    )
                    x += spacing
                }
            }
        }
        drawCircle(ring, radius - stroke / 2, style = Stroke(stroke))
    }
}
