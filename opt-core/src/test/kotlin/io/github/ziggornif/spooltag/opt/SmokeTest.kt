package io.github.ziggornif.spooltag.opt

import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SmokeTest {
    @Test
    fun specResourcesBundled() {
        assertTrue(javaClass.getResource("/opt-spec/data/main_fields.yaml") != null)
        assertEquals(312L, File(System.getProperty("spec.dir"), "tests/encode_decode/01_data.bin").length())
    }
}
