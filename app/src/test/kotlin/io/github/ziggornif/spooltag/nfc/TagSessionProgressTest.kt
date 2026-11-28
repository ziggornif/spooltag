package io.github.ziggornif.spooltag.nfc

import io.github.ziggornif.spooltag.nfc.fake.FakeSlix2Tag
import io.github.ziggornif.spooltag.nfc.WriteProgress.Phase
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TagSessionProgressTest {
    @Test fun progressReportsEveryBlock() {
        val tag = FakeSlix2Tag()
        val main = Section(
            mapOf("material_class" to FieldValue.EnumV(0), "material_name" to FieldValue.Str("PLA")),
            emptyList(),
            emptyMap(),
        )
        val reports = mutableListOf<WriteProgress>()

        val result = TagSession(tag, SpecConfig.bundled()).writeNew(main) { reports.add(it) }

        val total = result.writtenBlocks.size
        assertTrue(total > 1)
        assertEquals(
            listOf(WriteProgress(Phase.Detected, 0, total)) +
                (1..total).map { WriteProgress(Phase.Writing, it, total) } +
                WriteProgress(Phase.Verifying, total, total),
            reports,
        )
    }
}
