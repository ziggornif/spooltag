package io.github.ziggornif.spooltag.nfc

import io.github.ziggornif.spooltag.nfc.fake.FakeSlix2Tag
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RealPrusamentTagSessionTest {
    private val image = checkNotNull(javaClass.getResourceAsStream("/fake-tags/prusament-petg-prusa-orange.bin"))
        .use { it.readBytes() }
    private val uidMsbFirst = "e00401086625da8e".hexToByteArray()
    private val tag = FakeSlix2Tag(image.copyOf(), uidLsbFirst = uidMsbFirst.reversedArray())
    private val session = TagSession(tag, SpecConfig.bundled())

    @Test
    fun readReportsNoProtection() {
        val content = session.read()
        assertArrayEquals(uidMsbFirst, content.uidMsbFirst)
        assertEquals(Protection.NONE, content.protection)
        assertFalse(content.blank)
        assertTrue(content.lockedBlocks.isEmpty())
        val values = content.record!!.readMain().section.values
        assertEquals(FieldValue.Str("PETG Prusa Orange"), values["material_name"])
    }

    @Test
    fun updateAuxWritesOnlyAuxBlocks() {
        val consumed = mapOf("consumed_weight" to FieldValue.Num(120.0))
        session.updateAux(Section(consumed, emptyList(), emptyMap()))
        assertTrue(tag.writes.isNotEmpty())
        assertTrue("Written blocks: ${tag.writes}", tag.writes.all { it in 69..77 })
        assertArrayEquals(image.copyOf(276), tag.memory.copyOf(276))
        assertEquals(consumed, session.read().record!!.readAux()!!.section.values)
    }

    @Test
    fun reuseWithoutPassword() {
        val original = session.read().record!!
        val pla = Section(
            mapOf(
                "material_class" to FieldValue.EnumV(0),
                "material_type" to FieldValue.EnumV(0),
                "material_name" to FieldValue.Str("Generic PLA"),
            ),
            emptyList(), emptyMap(),
        )
        session.reuse(pla, password = null)
        val reused = session.read().record!!
        val values = reused.readMain().section.values
        assertEquals(pla.values, values - "instance_uuid")
        val uuid = values.getValue("instance_uuid") as FieldValue.UuidV
        assertEquals(4, uuid.value.version())
        assertNotEquals(original.readMain().section.values["instance_uuid"], uuid)
        val aux = checkNotNull(reused.readAux())
        assertFalse(aux.corrupt)
        assertTrue(aux.section.values.isEmpty())
        assertTrue(aux.section.unknown.isEmpty())
        assertEquals(original.uri, reused.uri)
        assertArrayEquals(image.copyOf(70), tag.memory.copyOf(70))
    }
}
