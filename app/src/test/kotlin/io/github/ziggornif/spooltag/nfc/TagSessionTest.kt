package io.github.ziggornif.spooltag.nfc

import io.github.ziggornif.spooltag.nfc.fake.FakeSlix2Tag
import io.github.ziggornif.spooltag.opt.container.OptRecord
import io.github.ziggornif.spooltag.opt.container.TagImage
import io.github.ziggornif.spooltag.opt.section.RawEntry
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class TagSessionTest {
    private val config = SpecConfig.bundled()
    private val main = Section(
        mapOf("material_class" to FieldValue.EnumV(0), "material_name" to FieldValue.Str("PLA")),
        emptyList(), emptyMap(),
    )
    private val aux = Section(mapOf("consumed_weight" to FieldValue.Num(120.0)), emptyList(), emptyMap())
    private val password = byteArrayOf(1, 2, 3, 4)

    private fun vector() = OptRecord.parse(
        File("../third_party/openprinttag-specification/tests/encode_decode/01_data.bin").readBytes(), config,
    )

    private fun image(auxSize: Int? = 32) = OptRecord.parse(TagImage.initialize(config, 312, auxSize), config)

    private fun fake(record: OptRecord = vector(), locked: Set<Int> = emptySet(), boundary: Int = 0) =
        FakeSlix2Tag(record.image.copyOf(320), locked, boundary)

    private fun session(fake: FakeSlix2Tag) = TagSession(fake, config)

    @Test fun writeNewOnBlankMatchesOptCore() {
        val fake = FakeSlix2Tag()
        val vectorMain = vector().readMain().section
        session(fake).writeNew(vectorMain)
        assertArrayEquals(image().withMain(vectorMain).image, fake.memory.copyOf(312))
    }

    @Test fun writeNewRefusesNonBlank() {
        val fake = fake()
        assertThrows(TagNotBlank::class.java) { session(fake).writeNew(main) }
        assertTrue(fake.writes.isEmpty())
    }

    @Test fun updateAuxWritesOnlyAuxBlocks() {
        val record = vector()
        val fake = fake(record)
        session(fake).updateAux(aux)
        val region = record.aux!!
        assertTrue(fake.writes.isNotEmpty())
        assertTrue(fake.writes.all { it * 4 >= region.absoluteOffset && it * 4 < region.absoluteOffset + region.size })
        assertArrayEquals(record.image.copyOf(region.absoluteOffset), fake.memory.copyOf(region.absoluteOffset))
    }

    @Test fun updateAuxKeepsUnknownFields() {
        val unknown = RawEntry(byteArrayOf(0x19, 0xff.toByte(), 0xdc.toByte()), byteArrayOf(3))
        val fake = fake(image().withAux(Section(emptyMap(), listOf(unknown), emptyMap())))
        session(fake).updateAux(aux)
        assertTrue(unknown in session(fake).read().record!!.readAux()!!.section.unknown)
    }

    @Test fun updateAuxWithoutAuxRegionFails() {
        val fake = fake(image(null))
        assertThrows(NoAuxRegion::class.java) { session(fake).updateAux(aux) }
        assertTrue(fake.writes.isEmpty())
    }

    private fun protectedTag(value: Int): FakeSlix2Tag {
        val record = image().withMain(main.copy(values = main.values + ("write_protection" to FieldValue.EnumV(value))))
            .withAux(aux)
        return fake(record, boundary = record.aux!!.absoluteOffset / 4)
    }

    @Test fun reuseIrreversibleNoWrite() {
        val fake = protectedTag(1)
        assertThrows(TagNotReusable::class.java) { session(fake).reuse(main, password) }
        assertTrue(fake.writes.isEmpty())
    }

    @Test fun reuseProtectedNeedsPassword() {
        val fake = protectedTag(2)
        assertThrows(PasswordRequired::class.java) { session(fake).reuse(main, null) }
        assertTrue(fake.writes.isEmpty())
    }

    @Test fun reuseWrongPasswordNoWrite() {
        val fake = protectedTag(2)
        assertThrows(WrongPassword::class.java) { session(fake).reuse(main, ByteArray(4)) }
        assertTrue(fake.writes.isEmpty())
    }

    @Test fun reuseProtectedWithPassword() {
        val fake = protectedTag(2)
        session(fake).reuse(main, password)
        val decoded = session(fake).read().record!!
        val values = decoded.readMain().section.values
        assertEquals(main.values, values - "instance_uuid")
        assertEquals(4, (values.getValue("instance_uuid") as FieldValue.UuidV).value.version())
        assertTrue(decoded.readAux()!!.section.values.isEmpty())
    }

    @Test fun lockedBlocksRefusedBeforeWrite() {
        val fake = FakeSlix2Tag(lockedBlocks = setOf(1))
        assertThrows(BlocksLocked::class.java) { session(fake).writeNew(main) }
        assertTrue(fake.writes.isEmpty())
    }

    @Test fun tagLostMidWriteThenRetryConverges() {
        val fake = FakeSlix2Tag()
        fake.loseAfterWrites = 3
        val error = assertThrows(IncompleteWrite::class.java) { session(fake).writeNew(main) }
        fake.loseAfterWrites = null
        session(fake).writeNew(main)
        assertArrayEquals(error.targetImage, fake.memory)
    }

    @Test fun discardPendingAllowsNewOperation() {
        val fake = fake()
        val uid = fake.uidLsbFirst.reversedArray()
        fake.loseAfterWrites = 2
        try {
            assertThrows(IncompleteWrite::class.java) { session(fake).reuse(main, null) }
            fake.loseAfterWrites = null
            assertTrue(TagSession.hasPending(uid))
            assertThrows(IncompleteWrite::class.java) { session(fake).updateAux(aux) }
            TagSession.discardPending(uid)
            assertFalse(TagSession.hasPending(uid))
            session(fake).updateAux(aux)
        } finally {
            TagSession.discardPending(uid)
        }
    }

    @Test fun protectedReuseRetryPreservesTargetUuidAndRequiresPassword() {
        val fake = protectedTag(2)
        fake.loseAfterWrites = 3
        val error = assertThrows(IncompleteWrite::class.java) { session(fake).reuse(main, password) }
        fake.loseAfterWrites = null
        assertThrows(PasswordRequired::class.java) { session(fake).reuse(main, null) }
        session(fake).reuse(main, password)
        assertArrayEquals(error.targetImage, fake.memory)
    }

    @Test fun unsupportedTag() {
        val fake = FakeSlix2Tag(ByteArray(16 * 4))
        assertThrows(UnsupportedTag::class.java) { session(fake).writeNew(main) }
        assertTrue(fake.writes.isEmpty())
    }

    @Test fun multipleReadFallbackAndProbeRejection() {
        val original = vector()
        val fake = fake(original, boundary = 80)
        fake.rejectMultiRead = true
        assertEquals(original.uri, session(fake).read().record!!.uri)
        assertThrows(WriteRejected::class.java) { session(fake).updateAux(aux) }
        assertEquals(1, fake.writes.size)
        assertArrayEquals(original.image.copyOf(320), fake.memory)
    }

    @Test fun readBackMismatchThenRetryConverges() {
        val fake = FakeSlix2Tag()
        fake.corruptAfterWrites = 2
        val error = assertThrows(IncompleteWrite::class.java) { session(fake).writeNew(main) }
        fake.corruptAfterWrites = null
        session(fake).writeNew(main)
        assertArrayEquals(error.targetImage, fake.memory)
    }

    @Test fun readsOtherToolLayout() {
        val original = vector()
        val content = session(fake(original)).read()
        assertFalse(content.blank)
        assertEquals("https://3dtag.org/s/334c54f088", content.record!!.uri)
        assertEquals(SystemInfo(4, 80, 1), content.systemInfo)
    }
}
