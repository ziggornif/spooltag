package io.github.ziggornif.spooltag.opt

import io.github.ziggornif.spooltag.opt.container.EncodedTooLarge
import io.github.ziggornif.spooltag.opt.container.NoOptRecord
import io.github.ziggornif.spooltag.opt.container.OptRecord
import io.github.ziggornif.spooltag.opt.container.RegionRef
import io.github.ziggornif.spooltag.opt.container.TagImage
import io.github.ziggornif.spooltag.opt.container.UnsupportedTagFormat
import io.github.ziggornif.spooltag.opt.container.diffBlocks
import io.github.ziggornif.spooltag.opt.section.sectionFromYaml
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OptRecordTest {
    private val spec = SpecConfig.bundled()

    @Test
    fun auxUpdateTouchesOnlyAuxBlocks() {
        val old = vectorImage("01")
        val record = OptRecord.parse(old, spec)
        val region = record.aux!!
        val aux = record.readAux()!!.section
        val updated = record.withAux(aux.copy(values = aux.values + ("consumed_weight" to FieldValue.Num(120.0))))
        val changed = diffBlocks(old, updated.image, 4)
        assertTrue(changed.isNotEmpty())
        assertTrue(changed.all { it * 4 >= region.absoluteOffset && it * 4 + 4 <= region.absoluteOffset + region.size })
        assertEquals(FieldValue.Num(120.0), updated.readAux()!!.section.values["consumed_weight"])
        assertEquals(aux.values - "consumed_weight", updated.readAux()!!.section.values - "consumed_weight")
    }

    @Test
    fun reusedKeepsUriAndMeta() {
        val record = OptRecord.parse(vectorImage("01"), spec)
        val newMain = sectionFromYaml(spec.main, mapOf("material_class" to "FFF", "material_name" to "PLA generic"))
        val reused = record.reused(newMain)
        val start = record.main.absoluteOffset
        assertArrayEquals(record.image.copyOf(start), reused.image.copyOf(start))
        assertEquals("https://3dtag.org/s/334c54f088", reused.uri)
        assertEquals(newMain.values, reused.readMain().section.values)
        val aux = reused.aux!!
        assertTrue(reused.readAux()!!.section.values.isEmpty())
        val cleared = ByteArray(aux.size).apply { this[0] = 0xa0.toByte() }
        assertArrayEquals(cleared, reused.image.copyOfRange(aux.absoluteOffset, aux.absoluteOffset + aux.size))
    }

    @Test
    fun encodeRejectsOversizedSection() {
        val record = OptRecord.parse(vectorImage("01"), spec)
        val values = mutableMapOf<String, Any?>(
            "material_name" to "m".repeat(63), "brand_name" to "b".repeat(31),
            "tags" to (60000..60015).toList(), "primary_color_lab" to listOf(50.0, 11.3, 129.3),
            "primary_color_ral" to "270 30 20",
        )
        for (i in 0..4) values["secondary_color_$i"] = "#12345678"
        for (field in spec.main.fields.filter { "temperature" in it.name }) values[field.name] = 300
        val exception = assertThrows(EncodedTooLarge::class.java) {
            record.withMain(sectionFromYaml(spec.main, values))
        }
        assertEquals("main", exception.region)
        assertEquals(206, exception.available)
        assertTrue(exception.encoded > exception.available)
        assertArrayEquals(vectorImage("01"), record.image)
    }

    @Test
    fun parseOtherToolLayouts() {
        val type = spec.mimeType.encodeToByteArray()
        // Long MIME header with ID, followed by definite metadata and a definite main map.
        val ndef = "ca1c0000000901".hexToByteArray() + type + "42a0a208000a63504c41".hexToByteArray()
        // Include both a NULL TLV and a proprietary TLV before the NDEF message.
        val image = "e140080100fd02cafe03ff00".hexToByteArray() +
            byteArrayOf(ndef.size.toByte()) + ndef + byteArrayOf(0xfe.toByte())
        val record = OptRecord.parse(image, spec)
        assertNull(record.aux)
        assertNull(record.readAux())
        assertEquals(FieldValue.Str("PLA"), record.readMain().section.values["material_name"])
        assertThrows(UnsupportedTagFormat::class.java) { record.withAux(sectionFromYaml(spec.aux, emptyMap())) }
    }

    @Test
    fun auxBeforeMainWithExplicitSizesKeepsPadding() {
        val type = spec.mimeType.encodeToByteArray()
        // Meta ends at 9. Aux starts at 10 and main at 16, both explicitly four bytes.
        val payload = "a400100104020a0304eea0000000cafea0000000dead".hexToByteArray()
        val ndef = byteArrayOf(0xd2.toByte(), type.size.toByte(), payload.size.toByte()) + type + payload
        val image = "e140090103".hexToByteArray() + byteArrayOf(ndef.size.toByte()) + ndef + byteArrayOf(0xfe.toByte())
        val record = OptRecord.parse(image, spec)
        assertEquals(RegionRef(record.payloadOffset + 10, 4), record.aux)
        assertEquals(RegionRef(record.payloadOffset + 16, 4), record.main)
        val updated = record.withAux(sectionFromYaml(spec.aux, emptyMap()))
        val offset = record.aux!!.absoluteOffset
        assertArrayEquals(image.copyOf(offset), updated.image.copyOf(offset))
        assertArrayEquals(image.copyOfRange(offset + 4, image.size), updated.image.copyOfRange(offset + 4, image.size))
    }

    @Test
    fun initializeShortTlvWithoutAux() {
        val image = TagImage.initialize(spec, sizeBytes = 128, auxRegionSize = null, ndefUri = "mailto:a@example.com")
        assertArrayEquals("e1401001037991010e5506".hexToByteArray(), image.copyOf(11))
        val record = OptRecord.parse(image, spec)
        assertEquals("mailto:a@example.com", record.uri)
        assertNull(record.aux)
        assertEquals(1, record.readMain().usedSize)
        assertEquals(0xfe.toByte(), image.last())
    }

    @Test
    fun parseRejectsChunkedAndTruncatedRecords() {
        val image = vectorImage("01")
        val chunked = image.copyOf().apply { this[8] = (this[8].toInt() or 0x20).toByte() }
        assertThrows(UnsupportedTagFormat::class.java) { OptRecord.parse(chunked, spec) }
        assertThrows(UnsupportedTagFormat::class.java) { OptRecord.parse(image.copyOf(24), spec) }
    }

    @Test
    fun parseRejectsNonOpt() {
        val image = "e14002010306d10102550461fe".hexToByteArray()
        assertThrows(NoOptRecord::class.java) { OptRecord.parse(image, spec) }
    }
}
