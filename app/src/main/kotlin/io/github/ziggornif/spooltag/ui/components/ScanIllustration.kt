package io.github.ziggornif.spooltag.ui.components

import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.R

@Composable
internal fun ScanIllustration(
    progress: Float?,
    modifier: Modifier = Modifier,
    animateWaiting: Boolean = true,
    contentDescription: String? = stringResource(R.string.app_name),
) {
    val colors = MaterialTheme.colorScheme
    val fraction = progress?.coerceIn(0f, 1f) ?: 0f
    val resolver = LocalContext.current.contentResolver
    val pulse = progress == null && animateWaiting &&
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    val haloAlpha = if (pulse) {
        val transition = rememberInfiniteTransition(label = "Scan halo")
        transition.animateFloat(
            initialValue = 0.14f,
            targetValue = 0.30f,
            animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
            label = "Halo opacity",
        )
    } else {
        null
    }
    val original = ImageVector.vectorResource(R.drawable.spooltag_mark)
    val originalInk = SolidColor(colorResource(R.color.spooltag_mark_ink))
    val mark = remember(original, originalInk, colors.onSurface, colors.primary) {
        val ink = SolidColor(colors.onSurface)
        val accent = SolidColor(colors.primary)
        val builder = ImageVector.Builder(
            defaultWidth = original.defaultWidth,
            defaultHeight = original.defaultHeight,
            viewportWidth = original.viewportWidth,
            viewportHeight = original.viewportHeight,
        )
        // The brand mark is a flat vector. Keep its geometry and map its two colours to theme tokens.
        for (node in original.root) {
            val path = node as VectorPath
            builder.addPath(
                pathData = path.pathData,
                pathFillType = path.pathFillType,
                fill = path.fill?.let { if (it == originalInk) ink else accent },
                stroke = path.stroke?.let { if (it == originalInk) ink else accent },
                strokeLineWidth = path.strokeLineWidth,
                strokeLineCap = path.strokeLineCap,
                strokeLineJoin = path.strokeLineJoin,
            )
        }
        builder.build()
    }
    BoxWithConstraints(
        modifier.size(220.dp).semantics {
            if (contentDescription != null) this.contentDescription = contentDescription
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val diameter = size.minDimension
            drawCircle(
                colors.primary.copy(alpha = haloAlpha?.value ?: 0.14f),
                radius = diameter * 0.48f,
                style = Stroke(2.dp.toPx()),
            )
            val radius = diameter * 0.42f
            val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(colors.outline, radius, style = stroke)
            if (fraction > 0f) {
                drawArc(
                    color = colors.primary,
                    startAngle = -90f,
                    sweepAngle = fraction * 360f,
                    useCenter = false,
                    topLeft = center - Offset(radius, radius),
                    size = Size(radius * 2, radius * 2),
                    style = stroke,
                )
            }
        }
        val markSize = minOf(maxWidth, maxHeight) * 0.55f
        Image(rememberVectorPainter(mark), null, Modifier.size(markSize))
    }
}
