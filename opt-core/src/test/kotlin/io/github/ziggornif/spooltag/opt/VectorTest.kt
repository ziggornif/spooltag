package io.github.ziggornif.spooltag.opt

import io.github.ziggornif.spooltag.opt.container.OptRecord
import io.github.ziggornif.spooltag.opt.container.RegionRef
import io.github.ziggornif.spooltag.opt.container.TagImage
import io.github.ziggornif.spooltag.opt.section.RawEntry
import io.github.ziggornif.spooltag.opt.section.sectionFromYaml
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.io.File
import kotlin.math.round
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.fail
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings

internal val specTests = File(System.getProperty("spec.dir"), "tests")
internal fun vectorImage(id: String) = specTests.resolve("encode_decode/${id}_data.bin").readBytes()

class VectorTest {
    private val spec = SpecConfig.bundled()

    @ParameterizedTest(name = "vector {0}")
    @ValueSource(strings = ["01", "02", "03", "04", "05"])
    fun encode(id: String) {
        val input = yamlFile("encode_decode/${id}_input.yaml")
        val uri = input.mapAt("test_config")["uri"] as String?
        assertBytes(vectorImage(id), encodeInput(spec, input, uri).image)
    }

    @ParameterizedTest(name = "vector {0}")
    @ValueSource(strings = ["01", "02", "03", "04", "05"])
    fun decode(id: String) {
        val info = yamlFile("encode_decode/${id}_info.yaml")
        val record = OptRecord.parse(vectorImage(id), spec)
        val regions = info.mapAt("regions")
        fun region(name: String): RegionRef {
            val layout = regions.mapAt(name)
            return RegionRef(layout.getValue("absolute_offset") as Int, layout.getValue("size") as Int)
        }
        fun rounded(value: FieldValue): FieldValue {
            fun round3(n: Double) = round(n * 1000) / 1000
            return when (value) {
                is FieldValue.Num -> FieldValue.Num(round3(value.value))
                is FieldValue.Lab -> FieldValue.Lab(round3(value.l), round3(value.a), round3(value.b))
                else -> value
            }
        }
        val data = info.mapAt("data")
        val main = record.readMain().section
        val expected = sectionFromYaml(spec.main, data.mapAt("main"))
        assertEquals(expected.values, main.values.mapValues { rounded(it.value) })
        assertEquals(sectionFromYaml(spec.aux, data.mapAt("aux")).values,
            record.readAux()!!.section.values.mapValues { rounded(it.value) })
        assertEquals(info["uri"], record.uri)
        assertEquals(region("meta").absoluteOffset, record.payloadOffset)
        assertEquals(region("main"), record.main)
        assertEquals(region("aux"), record.aux)
    }

    @Test
    fun unknownConfigRoundTrip() {
        val custom = SpecConfig.fromConfigFile(specTests.resolve("specific/unknown_config.yaml"))
        val original = specTests.resolve("specific/unknown_data_1.bin").readBytes()
        assertBytes(original, encodeInput(custom, yamlFile("specific/unknown_data.yaml")).image)
        val record = OptRecord.parse(original, spec)
        val main = record.readMain().section
        val updated = main.copy(values = main.values + ("material_class" to FieldValue.EnumV(0)))
        assertBytes(specTests.resolve("specific/unknown_data_2.bin").readBytes(), record.withMain(updated).image)
    }

    @Test
    fun sanityCheckVector03() {
        val errors = yamlFile("encode_decode/03_info.yaml").mapAt("opt_check").getValue("errors") as List<*>
        val fields = Regex("""Fields (\w+) \(.*?\), (\w+) \(.*?\): a <= b""")
        val expected = errors.map {
            val (a, b) = fields.matchEntire(it as String)!!.destructured
            RelationError(a, b)
        }
        assertEquals(7, expected.size)
        fun check(id: String) = SanityCheck.check(OptRecord.parse(vectorImage(id), spec).readMain().section)
        assertEquals(expected, check("03"))
        for (id in listOf("01", "02", "04", "05")) assertEquals(emptyList<RelationError>(), check(id), id)
        assertEquals(listOf("material_class"), SanityCheck.missingRequired(spec.main, sectionFromYaml(spec.main, emptyMap())))
        assertEquals(emptyList<String>(), SanityCheck.missingRequired(spec.main,
            OptRecord.parse(vectorImage("05"), spec).readMain().section))
    }

    private fun encodeInput(config: SpecConfig, input: Map<String, Any?>, uri: String? = null): OptRecord {
        val data = input.mapAt("data")
        val unknown = input.mapAt("unknown_fields")
        fun entries(name: String) = unknown.mapAt(name).map { (key, value) ->
            RawEntry(key.hexToByteArray(), (value as String).hexToByteArray())
        }
        val blank = OptRecord.parse(TagImage.initialize(config, 312, 32, 4, uri), config)
        val record = blank.withMain(sectionFromYaml(config.main, data.mapAt("main")).copy(unknown = entries("main")))
        return if ("aux" in data || "aux" in unknown) {
            record.withAux(sectionFromYaml(config.aux, data.mapAt("aux")).copy(unknown = entries("aux")))
        } else record
    }

    private fun assertBytes(expected: ByteArray, actual: ByteArray) {
        val offset = (0 until minOf(expected.size, actual.size)).firstOrNull { expected[it] != actual[it] }
        if (offset != null) fail(
            "First difference at byte $offset: expected ${expected[offset].toHexString()}, actual ${actual[offset].toHexString()}",
        )
        assertEquals(expected.size, actual.size, "Image length")
    }

    private fun yamlFile(path: String) = specTests.resolve(path).inputStream().use {
        asMap(Load(LoadSettings.builder().build()).loadFromInputStream(it))
    }

    private fun Map<String, Any?>.mapAt(key: String) = this[key]?.let(::asMap).orEmpty()

    @Suppress("UNCHECKED_CAST")
    private fun asMap(value: Any?) = value as Map<String, Any?>
}
