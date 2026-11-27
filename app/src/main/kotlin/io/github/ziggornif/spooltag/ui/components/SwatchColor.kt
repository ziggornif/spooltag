package io.github.ziggornif.spooltag.ui.components

import androidx.compose.ui.graphics.Color
import io.github.ziggornif.spooltag.opt.spec.FieldValue

fun FieldValue.Rgba.toSwatchColor(): Color? {
    if (value.size !in 3..4) return null
    return Color(
        red = value[0].toUByte().toInt(),
        green = value[1].toUByte().toInt(),
        blue = value[2].toUByte().toInt(),
        alpha = value.getOrNull(3)?.toUByte()?.toInt() ?: 255,
    )
}

fun swatchColorFromHex(hex: String?): Color? {
    // Stored spool colours omit the leading #.
    val digits = hex?.trim()?.removePrefix("#") ?: return null
    if (digits.length != 6 && digits.length != 8) return null
    if (digits.any { it !in '0'..'9' && it.lowercaseChar() !in 'a'..'f' }) return null
    return FieldValue.Rgba(digits.hexToByteArray()).toSwatchColor()
}
