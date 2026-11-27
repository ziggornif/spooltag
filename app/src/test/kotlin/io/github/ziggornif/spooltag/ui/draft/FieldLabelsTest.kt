package io.github.ziggornif.spooltag.ui.draft

import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldLabelsTest {
    @Test fun allTagEnumItemsHaveFrenchLabel() {
        val fields = SpecConfig.bundled().main
        for (name in listOf("tags", "certifications")) {
            val field = checkNotNull(fields.byName(name))
            val items = checkNotNull(field.enumItems)
            assertTrue("$name has no enum items", items.isNotEmpty())
            for ((key, specName) in items) {
                val label = field.enumText(key)
                assertTrue("Missing label for $name/$specName",
                    label.isNotBlank() && label != specName.replace('_', ' ') && label != key.toString())
            }
        }
    }

    @Test fun futureEnumItemUsesSpecName() {
        val tags = checkNotNull(SpecConfig.bundled().main.byName("tags"))
        val future = tags.copy(enumItems = mapOf(999 to "future_property"))
        assertEquals("future property", future.enumText(999))
        assertEquals("1\u202f000", future.enumText(1000))
    }

    @Test fun frenchNumberFormatting() {
        assertEquals("1,27", formatNumber(1.26953125))
        assertEquals("1,75", formatNumber(1.75))
        assertEquals("16\u202f783", formatNumber(16783))
        assertEquals("336\u202f320", formatNumber(336320.0))
        assertEquals("1,234", formatNumber(1.23449))
    }

    @Test fun unitsJoinedWithNoBreakSpace() {
        for (unit in listOf("°C", "g", "mm", "m", "g/cm³", "min", "h", "%", "o")) {
            assertEquals("1\u202f234,5\u00a0$unit", formatNumber(1234.5).withUnit(unit))
        }
        val diameter = checkNotNull(SpecConfig.bundled().main.byName("filament_diameter"))
        assertEquals("1,75\u00a0mm", diameter.displayWithUnit(FieldValue.Num(1.75)))
        assertEquals("—", diameter.displayWithUnit(null))
    }

    @Test fun decimalInputAcceptsCommaAndDot() {
        assertEquals(FieldValue.Num(1.27), parseField(FieldType.NUMBER, "1,27"))
        assertEquals(FieldValue.Num(1.27), parseField(FieldType.NUMBER, "1.27"))
        assertEquals(FieldValue.Num(1234.5), parseField(FieldType.NUMBER, formatNumber(1234.5)))
        assertEquals(FieldValue.IntV(336320), parseField(FieldType.INT, formatNumber(336320)))
    }

    @Test fun hexDropsOpaqueAlpha() {
        val field = checkNotNull(SpecConfig.bundled().main.byName("primary_color"))
        fun display(hex: String) = field.displayWithUnit(FieldValue.Rgba(hex.hexToByteArray()))
        assertEquals("#EB5405", display("eb5405ff"))
        assertEquals("#EB5405", display("eb5405"))
        assertEquals("#F47A3A99", display("f47a3a99"))
    }

    @Test fun durationFormatting() {
        val field = checkNotNull(SpecConfig.bundled().main.byName("drying_time"))
        assertEquals("6\u00a0h", field.displayWithUnit(FieldValue.IntV(360)))
        assertEquals("1\u00a0h\u00a030\u00a0min", field.displayWithUnit(FieldValue.IntV(90)))
        assertEquals("45\u00a0min", field.displayWithUnit(FieldValue.IntV(45)))
    }
}
