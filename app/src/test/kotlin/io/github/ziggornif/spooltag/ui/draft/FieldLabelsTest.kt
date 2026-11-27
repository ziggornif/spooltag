package io.github.ziggornif.spooltag.ui.draft

import io.github.ziggornif.spooltag.opt.spec.SpecConfig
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
        assertEquals("1000", future.enumText(1000))
    }

    @Test fun formatNumberLikeSpec() {
        assertEquals("1.27", formatNumber(1.26953125))
        assertEquals("1000", formatNumber(1000.0))
        assertEquals("328947", formatNumber(328947.0))
    }
}
