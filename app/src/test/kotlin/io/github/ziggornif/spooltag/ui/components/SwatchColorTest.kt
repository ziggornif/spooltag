package io.github.ziggornif.spooltag.ui.components

import androidx.compose.ui.graphics.Color
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SwatchColorTest {
    private val rgb = byteArrayOf(0xEB.toByte(), 0x54, 0x05)
    private val rgba = rgb + 0x80.toByte()

    @Test fun rgb3BytesIsOpaque() {
        assertEquals(Color(0xFFEB5405), FieldValue.Rgba(rgb).toSwatchColor())
    }

    @Test fun rgba4BytesKeepsAlpha() {
        assertEquals(Color(0x80EB5405), FieldValue.Rgba(rgba).toSwatchColor())
    }

    @Test fun invalidSizesAreNull() {
        for (size in listOf(0, 1, 2, 5)) {
            assertNull(FieldValue.Rgba(ByteArray(size)).toSwatchColor())
        }
    }

    @Test fun hexParsingMatchesBytes() {
        assertEquals(FieldValue.Rgba(rgb).toSwatchColor(), swatchColorFromHex("#eB5405"))
        assertEquals(FieldValue.Rgba(rgba).toSwatchColor(), swatchColorFromHex("#Eb540580"))
        assertEquals(FieldValue.Rgba(rgb).toSwatchColor(), swatchColorFromHex("eb5405"))
        assertEquals(FieldValue.Rgba(rgba).toSwatchColor(), swatchColorFromHex("eb540580"))
        for (invalid in listOf(null, "#123", "#gg5405", "#+b5405", "#eb54058000")) {
            assertNull(swatchColorFromHex(invalid))
        }
    }
}
