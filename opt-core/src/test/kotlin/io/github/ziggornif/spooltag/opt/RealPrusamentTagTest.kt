package io.github.ziggornif.spooltag.opt

import io.github.ziggornif.spooltag.opt.container.OptRecord
import io.github.ziggornif.spooltag.opt.container.RegionRef
import io.github.ziggornif.spooltag.opt.container.diffBlocks
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.util.UUID
import kotlin.math.round
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RealPrusamentTagTest {
    private val image = checkNotNull(javaClass.getResourceAsStream("/real-tags/prusament-petg-prusa-orange.bin"))
        .use { it.readBytes() }
    private val record = OptRecord.parse(image, SpecConfig.bundled())

    @Test
    fun parsesFactoryLayout() {
        assertEquals("https://3dtag.org/s/31dec1beab", record.uri)
        assertEquals(RegionRef(70, 206), record.main)
        assertEquals(RegionRef(276, 35), record.aux)
    }

    @Test
    fun decodesMainFields() {
        val decoded = record.readMain()
        val values = decoded.section.values
        val expected = mapOf(
            "material_name" to FieldValue.Str("PETG Prusa Orange"),
            "brand_name" to FieldValue.Str("Prusament"),
            "material_class" to FieldValue.EnumV(0),
            "material_type" to FieldValue.EnumV(1),
            "gtin" to FieldValue.IntV(8594173675094),
            "primary_color" to FieldValue.Rgba("eb5405".hexToByteArray()),
            "min_print_temperature" to FieldValue.IntV(240),
            "max_print_temperature" to FieldValue.IntV(260),
            "preheat_temperature" to FieldValue.IntV(170),
            "min_bed_temperature" to FieldValue.IntV(70),
            "max_bed_temperature" to FieldValue.IntV(90),
            "min_chamber_temperature" to FieldValue.IntV(18),
            "chamber_temperature" to FieldValue.IntV(35),
            "max_chamber_temperature" to FieldValue.IntV(60),
            "nominal_netto_full_weight" to FieldValue.Num(1000.0),
            "actual_netto_full_weight" to FieldValue.Num(1022.0),
            "empty_container_weight" to FieldValue.Num(277.0),
            "nominal_full_length" to FieldValue.Num(328947.0),
            "actual_full_length" to FieldValue.Num(336320.0),
            "tags" to FieldValue.EnumArr(emptyList()),
        )
        for ((name, value) in expected) assertEquals(value, values[name], name)
        val density = (values.getValue("density") as FieldValue.Num).value
        assertEquals(1.27, round(density * 1000) / 1000)
        assertNull(values["write_protection"])
        assertTrue(decoded.section.unknown.isEmpty())
        assertTrue(decoded.invalidKeys.isEmpty())
        assertFalse(decoded.corrupt)
    }

    @Test
    fun mainRoundTripsByteExact() {
        assertArrayEquals(image, record.withMain(record.readMain().section).image)
    }

    @Test
    fun auxEmptyAndUpdateTouchesOnlyAuxBlocks() {
        val originalAux = checkNotNull(record.readAux())
        assertFalse(originalAux.corrupt)
        assertTrue(originalAux.section.values.isEmpty())
        assertTrue(originalAux.section.unknown.isEmpty())
        val consumed = mapOf("consumed_weight" to FieldValue.Num(120.0))
        val updated = record.withAux(originalAux.section.copy(values = consumed))
        val changed = diffBlocks(image, updated.image, 4)
        assertTrue(changed.isNotEmpty())
        assertTrue(changed.all { it in 69..77 }, "Changed blocks: $changed")
        assertArrayEquals(image.copyOf(276), updated.image.copyOf(276))
        assertEquals(consumed, updated.readAux()!!.section.values)
    }

    @Test
    fun reusedKeepsHeaderUriAndMeta() {
        val pla = Section(
            mapOf(
                "material_class" to FieldValue.EnumV(0),
                "material_type" to FieldValue.EnumV(0),
                "material_name" to FieldValue.Str("Generic PLA"),
            ),
            emptyList(), emptyMap(),
        )
        val reused = record.reused(pla)
        assertArrayEquals(image.copyOf(70), reused.image.copyOf(70))
        assertEquals(record.uri, reused.uri)
        val aux = checkNotNull(reused.readAux())
        assertFalse(aux.corrupt)
        assertTrue(aux.section.values.isEmpty())
        assertTrue(aux.section.unknown.isEmpty())
        assertEquals(pla.values, reused.readMain().section.values)
    }

    @Test
    fun sanityCheckClean() {
        assertEquals(emptyList<RelationError>(), SanityCheck.check(record.readMain().section))
        assertEquals(UUID.fromString("ae5ff34e-298e-50c9-8f77-92a97fb30b09"), Uuids.brand("Prusament"))
    }
}
