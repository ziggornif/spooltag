package io.github.ziggornif.spooltag.nfc.fake

import io.github.ziggornif.spooltag.nfc.IncompleteWrite
import io.github.ziggornif.spooltag.nfc.PasswordRequired
import io.github.ziggornif.spooltag.nfc.Protection
import io.github.ziggornif.spooltag.nfc.TagConnectionLost
import io.github.ziggornif.spooltag.nfc.TagNotReusable
import io.github.ziggornif.spooltag.nfc.TagSession
import io.github.ziggornif.spooltag.nfc.WrongPassword
import io.github.ziggornif.spooltag.opt.container.OptRecord
import io.github.ziggornif.spooltag.opt.container.TagImage
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.io.File
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FakeTagsTest {
    private val config = SpecConfig.bundled()
    private val replacement = Section(
        mapOf(
            "material_name" to FieldValue.Str("Generic PLA"),
            "material_class" to FieldValue.EnumV(0),
            "material_type" to FieldValue.EnumV(0),
        ),
        emptyList(),
        emptyMap(),
    )
    private val consumed = FieldValue.Num(827.0)
    private val fixtureOutput = System.getenv("SPOOLTAG_GENERATE_FAKE_FIXTURES")?.let(::File)

    @Before
    @After
    fun restoreFixtures() = FakeTags.names.forEach(FakeTags::reset)

    @Test
    fun fakeTagStatePersistsAcrossReads() {
        val value = FieldValue.Num(120.0)
        withTag("prusament") { it.updateAux(Section(mapOf("consumed_weight" to value), emptyList(), emptyMap())) }
        assertEquals(value, withTag("prusament") { it.read().record!!.readAux()!!.section.values["consumed_weight"] })
    }

    @Test
    fun resetRestoresFixture() {
        val original = withTag("prusament") { it.read().image }
        withTag("prusament") { it.updateAux(Section(mapOf("consumed_weight" to FieldValue.Num(42.0)), emptyList(), emptyMap())) }
        assertFalse(original.contentEquals(withTag("prusament") { it.read().image }))
        FakeTags.reset("prusament")
        assertArrayEquals(original, withTag("prusament") { it.read().image })
    }

    @Test
    fun flakyLosesConnectionOnceThenWorks() {
        val original = withTag("flaky") { it.read().image }
        val error = assertThrows(IncompleteWrite::class.java) {
            withTag("flaky") { it.reuse(replacement, password = null) }
        }
        assertTrue(error.cause is TagConnectionLost)
        val partial = withTag("flaky") { it.readForDiagnostics().image }
        assertEquals(3, original.asList().chunked(4).zip(partial.asList().chunked(4)).count { (a, b) -> a != b })
        withTag("flaky") { it.reuse(replacement, password = null) }
        assertEquals(replacement.values, withTag("flaky") { it.read().record!!.readMain().section.values } - "instance_uuid")
    }

    @Test
    fun protectedFixtureNeedsPassword() {
        verifyGeneratedFixture("protected", 2)
        if (fixtureOutput != null) return
        val original = withTag("protected") { it.read() }
        assertEquals(Protection.PROTECT_PAGE_UNLOCKABLE, original.protection)
        assertThrows(PasswordRequired::class.java) { withTag("protected") { it.reuse(replacement, null) } }
        assertThrows(WrongPassword::class.java) { withTag("protected") { it.reuse(replacement, ByteArray(4)) } }
        assertArrayEquals(original.image, withTag("protected") { it.read().image })
        withTag("protected") { it.reuse(replacement, byteArrayOf(1, 2, 3, 4)) }
        assertEquals(replacement.values, withTag("protected") { it.read().record!!.readMain().section.values } - "instance_uuid")
    }

    @Test
    fun lockedFixtureRefusesReuse() {
        verifyGeneratedFixture("locked", 1)
        if (fixtureOutput != null) return
        val original = withTag("locked") { it.read() }
        assertEquals(Protection.IRREVERSIBLE, original.protection)
        val aux = original.record!!.aux!!
        val writable = (original.image.indices step 4).filter {
            it >= aux.absoluteOffset && it + 4 <= aux.absoluteOffset + aux.size
        }.map { it / 4 }.toSet()
        assertTrue(writable.isNotEmpty())
        assertEquals((0 until original.image.size / 4).toSet() - writable, original.lockedBlocks)
        assertThrows(TagNotReusable::class.java) { withTag("locked") { it.reuse(replacement, null) } }
        assertArrayEquals(original.image, withTag("locked") { it.read().image })
        withTag("locked") { it.updateAux(Section(mapOf("consumed_weight" to consumed), emptyList(), emptyMap())) }
        assertEquals(consumed, withTag("locked") { it.read().record!!.readAux()!!.section.values["consumed_weight"] })
    }

    private fun <T> withTag(name: String, block: (TagSession) -> T): T =
        checkNotNull(FakeTags.get(name)?.open()).use { block(TagSession(it, config)) }

    private fun verifyGeneratedFixture(name: String, protection: Int) {
        val emptyImage = TagImage.initialize(config, sizeBytes = 320)
        val main = replacement.copy(values = replacement.values + ("write_protection" to FieldValue.EnumV(protection)))
        val image = OptRecord.parse(emptyImage, config).withMain(main).image
        val filename = "$name.bin"
        if (fixtureOutput != null) {
            fixtureOutput.resolve(filename).writeBytes(image)
        } else {
            val committed = checkNotNull(javaClass.getResourceAsStream("/fake-tags/$filename")).use { it.readBytes() }
            assertArrayEquals(committed, image)
        }
    }
}
