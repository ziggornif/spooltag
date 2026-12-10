package io.github.ziggornif.spooltag.ui.draft

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.ziggornif.spooltag.opt.spec.FieldValue

internal data class PickerColor(
    val hue: Float,
    val saturation: Float,
    val brightness: Float,
    val opacity: Float,
) {
    fun toRgba(): FieldValue.Rgba {
        val argb = Color.hsv(hue, saturation, brightness, opacity).toArgb()
        val bytes = byteArrayOf(
            (argb ushr 16).toByte(), (argb ushr 8).toByte(), argb.toByte(), (argb ushr 24).toByte(),
        )
        return bytes.toDraftRgba()
    }
}

internal fun ByteArray.toDraftRgba(): FieldValue.Rgba =
    FieldValue.Rgba(if (getOrNull(3) == 0xff.toByte()) copyOf(3) else this)

internal fun Color.toPickerColor(): PickerColor {
    val max = maxOf(red, green, blue)
    val chroma = max - minOf(red, green, blue)
    val hueSector = when {
        chroma == 0f -> 0f
        max == red -> (green - blue) / chroma
        max == green -> 2f + (blue - red) / chroma
        else -> 4f + (red - green) / chroma
    }
    val hue = hueSector * 60f
    return PickerColor(
        hue = if (hue < 0f) hue + 360f else hue,
        saturation = if (max == 0f) 0f else chroma / max,
        brightness = max,
        opacity = alpha,
    )
}
