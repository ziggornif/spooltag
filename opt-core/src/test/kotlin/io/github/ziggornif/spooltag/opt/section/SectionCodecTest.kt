package io.github.ziggornif.spooltag.opt.section

import io.github.ziggornif.spooltag.opt.spec.FieldSet
import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.io.File
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings

class SectionCodecTest {
    private val spec = SpecConfig.bundled()
    private val fields = spec.main

    @Test
    fun encodesVector01Main() {
        val input = vector("01_input").mapAt("data").mapAt("main")
        val main = vectorMain("01")
        assertEquals(176, main.size)
        assertArrayEquals(main, SectionCodec.encode(fields, sectionFromYaml(fields, input)))
    }

    @Test
    fun decodePreservesUnknownRaw() {
        val main = vectorMain("05")
        val decoded = SectionCodec.decode(fields, main)
        // Vector 05's pinned registry defines key 27 as transmission_distance.
        assertEquals(FieldValue.Num(5.1), decoded.section.values["transmission_distance"])
        assertEquals(RawEntry("181b".hexToByteArray(), "fb4014666666666666".hexToByteArray()),
            decoded.section.untouchedRaw["transmission_distance"])
        assertEquals(listOf(RawEntry("19ffff".hexToByteArray(), "6474657374".hexToByteArray())),
            decoded.section.unknown)
        assertEquals(31, decoded.usedSize)
        assertArrayEquals(main, SectionCodec.encode(fields, decoded.section))
    }

    @Test
    fun unknownEnumItemSurvives() {
        val decoded = SectionCodec.decode(fields, vectorMain("05"))
        assertEquals(FieldValue.EnumArr(listOf(23, 9429)), decoded.section.values["tags"])
    }

    @Test
    fun decodeIgnoresTrailingGarbage() {
        val main = vectorMain("01")
        assertEquals(SectionCodec.decode(fields, main), SectionCodec.decode(fields, main + "deadbeef".hexToByteArray()))
    }

    @Test
    fun definiteMapFromOtherToolDecodes() {
        val decoded = SectionCodec.decode(fields, "a208000a63504c41".hexToByteArray())
        assertEquals(FieldValue.EnumV(0), decoded.section.values["material_class"])
        assertEquals("FFF", fields.byName("material_class")!!.enumItems!![0])
        assertEquals(FieldValue.Str("PLA"), decoded.section.values["material_name"])
    }

    @Test
    fun invalidTypeKeptAsUnknown() {
        val bytes = "bf0a01ff".hexToByteArray()
        val decoded = SectionCodec.decode(fields, bytes)
        assertEquals(listOf(10), decoded.invalidKeys)
        assertEquals(listOf(RawEntry(byteArrayOf(10), byteArrayOf(1))), decoded.section.unknown)
        assertArrayEquals(bytes, SectionCodec.encode(fields, decoded.section))
    }

    @Test
    fun knownValueReplacesInvalidUnknownWithSameKey() {
        val decoded = SectionCodec.decode(fields, "bf0a01ff".hexToByteArray())
        val updated = decoded.section.copy(values = mapOf("material_name" to FieldValue.Str("PLA")))
        assertArrayEquals("bf0a63504c41ff".hexToByteArray(), SectionCodec.encode(fields, updated))
    }

    @Test
    fun encodeRejectsTooLongString() {
        val section = Section(mapOf("brand_name" to FieldValue.Str("a".repeat(32))), emptyList(), emptyMap())
        val error = assertThrows(FieldValidationException::class.java) { SectionCodec.encode(fields, section) }
        assertEquals("brand_name", error.fieldName)
    }

    @Test
    fun decodeKeepsHugeUintUnknown() {
        val bytes = "bf1bffffffffffffffff01ff".hexToByteArray()
        val decoded = SectionCodec.decode(fields, bytes)
        assertEquals(listOf(RawEntry("1bffffffffffffffff".hexToByteArray(), byteArrayOf(1))), decoded.section.unknown)
        assertArrayEquals(bytes, SectionCodec.encode(fields, decoded.section))
    }

    @Test
    fun roundTripsSectionsFromOfficialBinaries() {
        val vectors = File(System.getProperty("spec.dir"), "tests/encode_decode")
        val fileSpec = SpecConfig.fromConfigFile(vectors.resolve("../../data/config_nfcv.yaml"))
        assertEquals(spec.mimeType, fileSpec.mimeType)
        for ((name, fieldSets) in mapOf(
            "meta" to (spec.meta to fileSpec.meta),
            "main" to (spec.main to fileSpec.main),
            "aux" to (spec.aux to fileSpec.aux),
        )) {
            val (bundled, fromFile) = fieldSets
            assertEquals(bundled.fields, fromFile.fields)
            for (id in listOf("01", "02", "03", "04", "05")) {
                val metadata = vector("${id}_info").mapAt("regions").mapAt(name)
                val offset = metadata.getValue("absolute_offset") as Int
                val size = metadata.getValue("size") as Int
                val usedSize = metadata.getValue("used_size") as Int
                val region = vectors.resolve("${id}_data.bin").readBytes().copyOfRange(offset, offset + size)
                val decoded = SectionCodec.decode(bundled, region)
                assertEquals(usedSize, decoded.usedSize, "$id $name")
                assertEquals(emptyList<Int>(), decoded.invalidKeys, "$id $name")
                val indefinite = region[0] == 0xbf.toByte()
                assertArrayEquals(region.copyOf(usedSize), SectionCodec.encode(bundled, decoded.section, indefinite), "$id $name")
            }
        }
    }

    @Test
    fun decodeFlagsCorruptRegion() {
        for (region in listOf("", "01", "bf0aff")) {
            val decoded = SectionCodec.decode(fields, region.hexToByteArray())
            assertTrue(decoded.corrupt)
            assertEquals(0, decoded.usedSize)
            assertEquals(Section(emptyMap(), emptyList(), emptyMap()), decoded.section)
        }
    }

    @Test
    fun encodeReplacesChangedRawField() {
        val decoded = SectionCodec.decode(fields, "bf180a7f61416142ffff".hexToByteArray())
        val updated = decoded.section.copy(values = mapOf("material_name" to FieldValue.Str("PLA")))
        assertArrayEquals("bf0a63504c41ff".hexToByteArray(), SectionCodec.encode(fields, updated))
    }

    private fun vectorMain(id: String): ByteArray {
        val info = vector("${id}_info")
        val usedSize = info.mapAt("regions").mapAt("main").getValue("used_size") as Int
        return (info.mapAt("raw_data").getValue("main") as String).hexToByteArray().copyOfRange(0, usedSize)
    }

    private fun vector(name: String): Map<String, Any?> =
        File(System.getProperty("spec.dir"), "tests/encode_decode/$name.yaml").inputStream().use {
            Load(LoadSettings.builder().build()).loadFromInputStream(it).asYamlMap()
        }
}

fun sectionFromYaml(fields: FieldSet, map: Map<String, Any?>): Section {
    val values = map.mapValues { (name, value) ->
        val field = requireNotNull(fields.byName(name)) { "Unknown field $name" }
        fun enumKey(item: Any?): Int = when (item) {
            is Number -> item.toInt()
            else -> field.enumItems!!.entries.single { it.value == item }.key
        }

        when (field.type) {
            FieldType.BOOL -> FieldValue.Bool(value as Boolean)
            FieldType.INT -> FieldValue.IntV((value as Number).toLong())
            FieldType.NUMBER -> FieldValue.Num((value as Number).toDouble())
            FieldType.STRING -> FieldValue.Str(value as String)
            FieldType.ENUM -> FieldValue.EnumV(enumKey(value))
            FieldType.ENUM_ARRAY -> FieldValue.EnumArr((value as List<*>).map(::enumKey))
            FieldType.TIMESTAMP -> FieldValue.Timestamp((value as Number).toLong())
            FieldType.COLOR_RGBA -> FieldValue.Rgba((value as String).removePrefix("#").hexToByteArray())
            FieldType.COLOR_LAB -> {
                val (l, a, b) = (value as List<*>).map { (it as Number).toDouble() }
                FieldValue.Lab(l, a, b)
            }
            FieldType.UUID -> FieldValue.UuidV(UUID.fromString(value as String))
        }
    }
    return Section(values, emptyList(), emptyMap())
}

private fun Map<String, Any?>.mapAt(key: String) = getValue(key).asYamlMap()

@Suppress("UNCHECKED_CAST")
private fun Any?.asYamlMap() = this as Map<String, Any?>
