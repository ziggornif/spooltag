package io.github.ziggornif.spooltag.ui.draft

import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "fr-rFR")
class FieldLabelsTest {
    private val resources get() = RuntimeEnvironment.getApplication().resources

    @Test fun allTagEnumItemsHaveFrenchLabel() {
        val fields = SpecConfig.bundled().main
        for (name in listOf("tags", "certifications")) {
            val field = checkNotNull(fields.byName(name))
            val items = checkNotNull(field.enumItems)
            assertTrue("$name has no enum items", items.isNotEmpty())
            for ((key, specName) in items) {
                val label = field.enumText(key, Locale.FRANCE, resources)
                assertTrue("Missing label for $name/$specName",
                    label.isNotBlank() && label != specName.replace('_', ' ') && label != key.toString())
            }
        }
    }

    @Test fun futureEnumItemUsesSpecName() {
        val tags = checkNotNull(SpecConfig.bundled().main.byName("tags"))
        val future = tags.copy(enumItems = mapOf(999 to "future_property"))
        assertEquals("future property", future.enumText(999, Locale.FRANCE, resources))
        assertEquals("1\u202f000", future.enumText(1000, Locale.FRANCE, resources))
    }

    @Test fun frenchNumberFormatting() {
        assertEquals("1,27", formatNumber(1.26953125, Locale.FRANCE))
        assertEquals("1,75", formatNumber(1.75, Locale.FRANCE))
        assertEquals("16\u202f783", formatNumber(16783, Locale.FRANCE))
        assertEquals("336\u202f320", formatNumber(336320.0, Locale.FRANCE))
        assertEquals("1,234", formatNumber(1.23449, Locale.FRANCE))
    }

    @Test fun unitsJoinedWithNoBreakSpace() {
        for (unit in listOf("°C", "g", "mm", "m", "g/cm³", "min", "h", "%", "o")) {
            assertEquals("1\u202f234,5\u00a0$unit", formatNumber(1234.5, Locale.FRANCE).withUnit(unit))
        }
        val diameter = checkNotNull(SpecConfig.bundled().main.byName("filament_diameter"))
        assertEquals("1,75\u00a0mm", diameter.displayWithUnit(FieldValue.Num(1.75), Locale.FRANCE, resources))
        assertEquals("—", diameter.displayWithUnit(null, Locale.FRANCE, resources))
    }

    @Test fun decimalInputAcceptsCommaAndDot() {
        assertEquals(FieldValue.Num(1.27), parseField(FieldType.NUMBER, "1,27", Locale.FRANCE))
        assertEquals(FieldValue.Num(1.27), parseField(FieldType.NUMBER, "1.27", Locale.FRANCE))
        assertEquals(FieldValue.Num(1234.5), parseField(FieldType.NUMBER, formatNumber(1234.5, Locale.FRANCE), Locale.FRANCE))
        assertEquals(FieldValue.IntV(336320), parseField(FieldType.INT, formatNumber(336320, Locale.FRANCE), Locale.FRANCE))
    }

    @Test fun localizedNumbersAndInput() {
        val french = Locale.FRANCE
        val english = Locale.US
        assertEquals("1\u202f234,5", formatNumber(1234.5, french))
        assertEquals("1,234.5", formatNumber(1234.5, english))
        assertEquals("-1\u202f234,568", formatNumber(-1234.5678, french))
        assertEquals("-1,234.568", formatNumber(-1234.5678, english))
        assertEquals("-1,234", formatNumber(-1234L, english))
        assertEquals("-1\u202f234", formatNumber(-1234L, french))

        for (group in listOf(" ", "\u00a0", "\u202f")) {
            assertEquals(FieldValue.Num(1234.5), parseField(FieldType.NUMBER, "1${group}234,5", french))
        }
        assertEquals(FieldValue.Num(12.5), parseField(FieldType.NUMBER, "12.5", french))
        assertEquals(FieldValue.Num(-1234.5), parseField(FieldType.NUMBER, "-1 234,5", french))
        assertEquals(FieldValue.Num(1234.5), parseField(FieldType.NUMBER, "1,234.5", english))
        assertEquals(FieldValue.Num(-1234.5), parseField(FieldType.NUMBER, "-1,234.5", english))
        assertEquals(FieldValue.IntV(-1234), parseField(FieldType.INT, "-1,234", english))
        assertNull(parseField(FieldType.NUMBER, "12,5", english))
    }

    @Test fun timestampFormattingUsesLocale() {
        val field = checkNotNull(SpecConfig.bundled().main.byName("manufactured_date"))
        val date = FieldValue.Timestamp(86_400)
        assertEquals("02/01/1970", field.display(date, Locale.FRANCE, resources))
        assertEquals("Jan 2, 1970", field.display(date, Locale.US, resources))
    }

    @Test fun hexDropsOpaqueAlpha() {
        val field = checkNotNull(SpecConfig.bundled().main.byName("primary_color"))
        fun display(hex: String) = field.displayWithUnit(FieldValue.Rgba(hex.hexToByteArray()), Locale.FRANCE, resources)
        assertEquals("#EB5405", display("eb5405ff"))
        assertEquals("#EB5405", display("eb5405"))
        assertEquals("#F47A3A99", display("f47a3a99"))
    }

    @Test fun durationFormatting() {
        val field = checkNotNull(SpecConfig.bundled().main.byName("drying_time"))
        assertEquals("6\u00a0h", field.displayWithUnit(FieldValue.IntV(360), Locale.FRANCE, resources))
        assertEquals("1\u00a0h\u00a030\u00a0min", field.displayWithUnit(FieldValue.IntV(90), Locale.FRANCE, resources))
        assertEquals("45\u00a0min", field.displayWithUnit(FieldValue.IntV(45), Locale.FRANCE, resources))
    }
}
