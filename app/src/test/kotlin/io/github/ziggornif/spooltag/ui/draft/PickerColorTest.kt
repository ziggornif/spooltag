package io.github.ziggornif.spooltag.ui.draft

import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.components.toSwatchColor
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class PickerColorTest {
    @Test fun hexAndHsvUseRgbaChannelOrder() {
        val hsv = toHsv("#00FF0080")
        assertEquals(120f, hsv.hue, 0.001f)
        assertEquals(1f, hsv.saturation, 0.001f)
        assertEquals(1f, hsv.brightness, 0.001f)
        assertEquals(128f / 255f, hsv.opacity, 0.001f)
        assertEquals("#00FF0080", hsv.toRgba().displayHex())
    }

    @Test fun opaqueColorsOmitAlpha() {
        assertEquals(rgba("eb5405"), toHsv("#EB5405FF").toRgba())
        assertEquals(rgba("eb5405"), toHsv("#EB540580").copy(opacity = 1f).toRgba())
        assertEquals(rgba("eb540580"), toHsv("#EB5405").copy(opacity = 0.5f).toRgba())
        assertEquals(rgba("eb5405"), parseField(FieldType.COLOR_RGBA, "#EB5405FF", Locale.ROOT))
    }

    @Test fun existingRgbAndRgbaRoundTrip() {
        for (hex in listOf("eb5405", "12345680", "aa882300", "aa5588", "987654fe", "000000", "ffffff", "aaaaaa")) {
            val existing = rgba(hex)
            val roundTripped = checkNotNull(existing.toSwatchColor()).toPickerColor().toRgba()
            assertEquals(hex, existing, roundTripped)
        }
    }

    private fun toHsv(hex: String): PickerColor {
        val value = parseField(FieldType.COLOR_RGBA, hex, Locale.ROOT) as FieldValue.Rgba
        return checkNotNull(value.toSwatchColor()).toPickerColor()
    }

    private fun rgba(hex: String) = FieldValue.Rgba(hex.hexToByteArray())
}
