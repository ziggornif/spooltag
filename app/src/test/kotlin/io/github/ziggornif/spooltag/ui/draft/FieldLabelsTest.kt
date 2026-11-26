package io.github.ziggornif.spooltag.ui.draft

import org.junit.Assert.assertEquals
import org.junit.Test

class FieldLabelsTest {
    @Test fun formatNumberLikeSpec() {
        assertEquals("1.27", formatNumber(1.26953125))
        assertEquals("1000", formatNumber(1000.0))
        assertEquals("328947", formatNumber(328947.0))
    }
}
