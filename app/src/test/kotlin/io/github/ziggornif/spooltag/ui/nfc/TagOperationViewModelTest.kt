package io.github.ziggornif.spooltag.ui.nfc

import io.github.ziggornif.spooltag.nfc.fake.FakeSlix2Tag
import io.github.ziggornif.spooltag.nfc.TagSession
import io.github.ziggornif.spooltag.nfc.TagNotReusable
import io.github.ziggornif.spooltag.nfc.WrongPassword
import io.github.ziggornif.spooltag.opt.container.OptRecord
import io.github.ziggornif.spooltag.opt.container.TagImage
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import org.junit.Assert.*
import org.junit.Test

class TagOperationViewModelTest {
    private val spec = SpecConfig.bundled()
    private val main = Section(mapOf("material_name" to FieldValue.Str("PLA")), emptyList(), emptyMap())
    private val aux = Section(mapOf("workgroup" to FieldValue.Str("Prusa")), emptyList(), emptyMap())
    private fun existing(protection: Int = 0): FakeSlix2Tag {
        val image = OptRecord.parse(TagImage.initialize(spec, 312, 32), spec)
            .withMain(main.copy(values = main.values + ("write_protection" to FieldValue.EnumV(protection))))
            .withAux(aux).image
        return FakeSlix2Tag(image.copyOf(320), protectedBoundary = if (protection == 2) 80 else 0)
    }
    private fun model(operation: TagOperation, expected: ByteArray? = null, input: Section = main) =
        TagOperationViewModel(operation, spec, input, expected)

    @Test fun writeBlankSuccess() {
        val tag = FakeSlix2Tag()
        assertTrue(model(TagOperation.WRITE).scan(tag) is ScanState.Success)
        assertEquals(main.values, TagSession(tag, spec).read().record!!.readMain().section.values)
    }

    @Test fun writeOnExistingOffersReuse() {
        val tag = existing()
        assertTrue(model(TagOperation.WRITE).scan(tag) is ScanState.OfferReuse)
        assertTrue(tag.writes.isEmpty())
    }

    @Test fun writeDoesNotReplaceForeignNdefContent() {
        val memory = byteArrayOf(
            0xe1.toByte(), 0x40, 0x27, 0x01, 0x03, 0x06,
            0xd1.toByte(), 0x01, 0x02, 0x55, 0x00, 0x61, 0xfe.toByte(),
        ).copyOf(320)
        val tag = FakeSlix2Tag(memory)
        val result = model(TagOperation.WRITE).scan(tag) as ScanState.Failure
        assertTrue(result.error is NonEmptyTag)
        assertTrue(tag.writes.isEmpty())
    }

    @Test fun reuseIrreversibleShowsNotReusableAndNoWrite() {
        val tag = existing(1)
        val result = model(TagOperation.REUSE).scan(tag) as ScanState.Failure
        assertTrue(result.error is TagNotReusable)
        assertTrue(tag.writes.isEmpty())
    }

    @Test fun reusePasswordFlow() {
        val tag = existing(2)
        val model = model(TagOperation.REUSE)
        assertTrue(model.scan(tag) is ScanState.Password)
        assertTrue(tag.writes.isEmpty())
        assertFalse(model.submitPassword("123"))
        assertTrue(model.submitPassword("00000000"))
        assertTrue((model.scan(tag) as ScanState.Failure).error is WrongPassword)
        assertTrue(tag.writes.isEmpty())
        assertTrue(model.submitPassword("01020304"))
        assertTrue(model.scan(tag) is ScanState.Success)
        assertTrue(tag.writes.isNotEmpty())
    }

    @Test fun incompleteWriteStaysInScanAndRetries() {
        val tag = FakeSlix2Tag().apply { loseAfterWrites = 3 }
        val model = model(TagOperation.WRITE)
        try {
            assertTrue(model.scan(tag) is ScanState.Incomplete)
            tag.loseAfterWrites = null
            assertTrue(model.scan(tag) is ScanState.Success)
            assertEquals(main.values, TagSession(tag, spec).read().record!!.readMain().section.values)
        } finally {
            TagSession.discardPending(tag.uidLsbFirst.reversedArray())
        }
    }

    @Test fun auxUpdateOnlyChangedFields() {
        val tag = existing()
        val record = TagSession(tag, spec).read().record!!
        val weight = FieldValue.Num(250.0)
        val patch = auxPatch(aux.values, aux.values + ("consumed_weight" to weight) +
            ("workgroup" to FieldValue.Str("Other")))
        assertEquals(mapOf("consumed_weight" to weight), patch.values)
        assertTrue(model(TagOperation.AUX, input = patch).scan(tag) is ScanState.Success)
        val updated = TagSession(tag, spec).read().record!!
        assertEquals(aux.values + patch.values, updated.readAux()!!.section.values)
        assertEquals(record.withAux(aux.copy(values = aux.values + patch.values)).image.toList(), updated.image.toList())
    }

    @Test fun differentUidRejectedForReuse() {
        val tag = existing()
        val different = tag.uidLsbFirst.reversedArray().apply { this[7] = 0 }
        assertEquals(ScanState.DifferentTag, model(TagOperation.REUSE, different).scan(tag))
        assertTrue(tag.writes.isEmpty())
    }
}
