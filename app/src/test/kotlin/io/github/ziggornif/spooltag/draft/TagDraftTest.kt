package io.github.ziggornif.spooltag.draft

import io.github.ziggornif.spooltag.opt.container.OptRecord
import io.github.ziggornif.spooltag.opt.container.TagImage
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagDraftTest {
    @Test
    fun temperatureBoundsAreInclusive() {
        val fields = listOf(
            "min_print_temperature", "max_print_temperature", "preheat_temperature",
            "min_bed_temperature", "max_bed_temperature", "min_chamber_temperature",
            "max_chamber_temperature", "chamber_temperature", "drying_temperature",
        )
        for (field in fields) {
            for (value in listOf(0L, 500L)) assertBounds(field, value, null)
            for (value in listOf(-1L, 501L)) assertBounds(field, value, 0..500)
        }
    }

    @Test
    fun dryingTimeBoundsAreInclusive() {
        for (value in listOf(1L, 1440L)) assertBounds("drying_time", value, null)
        for (value in listOf(0L, 1441L)) assertBounds("drying_time", value, 1..1440)
    }

    @Test
    fun otherIntegersRemainUnbounded() {
        assertBounds("gtin", 1234567890123, null)
    }

    @Test
    fun measurementBoundsAreInclusive() {
        val spec = SpecConfig.bundled()
        val ranges = mapOf(
            "nominal_netto_full_weight" to 1.0..20_000.0,
            "actual_netto_full_weight" to 1.0..20_000.0,
            "empty_container_weight" to 1.0..5_000.0,
            "nominal_full_length" to 1.0..10_000_000.0,
            "actual_full_length" to 1.0..10_000_000.0,
            "container_width" to 1.0..1_000.0,
            "container_outer_diameter" to 1.0..1_000.0,
            "container_inner_diameter" to 1.0..1_000.0,
            "container_hole_diameter" to 1.0..1_000.0,
            "density" to 0.1..10.0,
            "filament_diameter" to 1.0..5.0,
            "min_nozzle_diameter" to 0.1..5.0,
            "hardness_shore_a" to 0.0..100.0,
            "hardness_shore_d" to 0.0..100.0,
            "transmission_distance" to 0.1..100.0,
        )
        for ((field, range) in ranges) {
            val integer = spec.main.byName(field)?.type == FieldType.INT
            val step = if (integer) 1.0 else 0.01
            for (value in listOf(range.start, range.endInclusive, range.start - step, range.endInclusive + step)) {
                val fieldValue = if (integer) FieldValue.IntV(value.toLong()) else FieldValue.Num(value)
                val problems = draft("material_class" to FieldValue.EnumV(0), field to fieldValue).problems(spec)
                val expected = if (value in range) emptyList() else listOf(DraftProblem.OutsideBounds(field, range))
                assertEquals("$field = $value", expected, problems)
            }
        }
    }

    @Test
    fun labComponentsHaveIndependentInclusiveBounds() {
        val spec = SpecConfig.bundled()
        val cases = listOf(
            (0.0..100.0) to { v: Double -> FieldValue.Lab(v, 0.0, 0.0) },
            (-150.0..150.0) to { v: Double -> FieldValue.Lab(50.0, v, 0.0) },
            (-150.0..150.0) to { v: Double -> FieldValue.Lab(50.0, 0.0, v) },
        )
        for ((range, makeLab) in cases) {
            for (value in listOf(range.start, range.endInclusive, range.start - 0.01, range.endInclusive + 0.01)) {
                val lab = makeLab(value)
                val problems = draft("material_class" to FieldValue.EnumV(0), PRIMARY_COLOR_LAB to lab).problems(spec)
                val expected = if (value in range) emptyList() else listOf(DraftProblem.OutsideLabBounds)
                assertEquals(lab.toString(), expected, problems)
            }
        }
    }

    @Test
    fun consumedWeightMustBeNonnegativeAndAtMostFullWeightIfKnown() {
        assertEquals(ConsumedWeightProblem.NEGATIVE, consumedWeightProblem(-0.01, 1022.0))
        assertEquals(ConsumedWeightProblem.ABOVE_FULL_WEIGHT, consumedWeightProblem(1022.01, 1022.0))
        assertEquals(null, consumedWeightProblem(1022.0, 1022.0))
        assertEquals(null, consumedWeightProblem(0.0, 1022.0))
        assertEquals(ConsumedWeightProblem.NEGATIVE, consumedWeightProblem(-0.01, null))
        assertEquals(null, consumedWeightProblem(1022.01, null))
    }

    @Test
    fun tagOutsideDraftBoundsStillDecodes() {
        val spec = SpecConfig.bundled()
        val section = draft(
            "material_class" to FieldValue.EnumV(0),
            "max_print_temperature" to FieldValue.IntV(600),
            "density" to FieldValue.Num(11.0),
        ).current
        val blank = OptRecord.parse(TagImage.initialize(spec, 312, 32), spec)
        val decoded = OptRecord.parse(blank.withMain(section).image, spec).readMain().section
        assertEquals(FieldValue.IntV(600), decoded.values["max_print_temperature"])
        assertEquals(FieldValue.Num(11.0), decoded.values["density"])
    }

    @Test
    fun utcManufactureDayIsComparedWithLocalToday() {
        val now = Instant.parse("2026-12-11T07:59:59Z")
        val today = now.atZone(ZoneId.of("America/Los_Angeles")).toLocalDate()
        val spec = SpecConfig.bundled()
        val original = draft(
            "material_class" to FieldValue.EnumV(0),
            "manufactured_date" to timestamp("2026-12-10T23:59:59Z"),
        )
        assertTrue(original.problems(spec, today).isEmpty())
        val future = original.set("manufactured_date", FieldValue.Timestamp(now.epochSecond))
        assertEquals(listOf(DraftProblem.FutureManufacture), future.problems(spec, today))
    }

    @Test
    fun expirationMayBeOnTheSameUtcDayEvenWhenBothDatesAreInThePast() {
        val today = LocalDate.of(2026, 12, 11)
        val spec = SpecConfig.bundled()
        val sameDay = draft(
            "material_class" to FieldValue.EnumV(0),
            "manufactured_date" to timestamp("2026-12-10T23:59:59Z"),
            "expiration_date" to timestamp("2026-12-10T00:00:00Z"),
        )
        assertTrue(sameDay.problems(spec, today).isEmpty())
        val dayBefore = sameDay.set("expiration_date", timestamp("2026-12-09T23:59:59Z"))
        assertEquals(listOf(DraftProblem.ExpirationBeforeManufacture), dayBefore.problems(spec, today))
        assertTrue(dayBefore.set("manufactured_date", null).problems(spec, today).isEmpty())
        assertTrue(dayBefore.set("expiration_date", null).problems(spec, today).isEmpty())
    }

    @Test
    fun tagWithFutureManufactureStillDecodes() {
        val spec = SpecConfig.bundled()
        val future = timestamp("2099-12-31T12:00:00Z")
        val section = draft(
            "material_class" to FieldValue.EnumV(0),
            "manufactured_date" to future,
        ).current
        val blank = OptRecord.parse(TagImage.initialize(spec, 312, 32), spec)
        val decoded = OptRecord.parse(blank.withMain(section).image, spec).readMain().section
        assertEquals(future, decoded.values["manufactured_date"])
    }

    private fun timestamp(iso: String) = FieldValue.Timestamp(Instant.parse(iso).epochSecond)

    private fun assertBounds(field: String, value: Long, expected: IntRange?) {
        val draft = draft("material_class" to FieldValue.EnumV(0), field to FieldValue.IntV(value))
        assertEquals(
            "$field = $value",
            listOfNotNull(expected?.let { DraftProblem.OutsideBounds(field, it.first.toDouble()..it.last.toDouble()) }),
            draft.problems(SpecConfig.bundled()),
        )
    }

    @Test
    fun noDeviationInitially() {
        assertTrue(draft("material_name" to FieldValue.Str("PLA")).deviations().isEmpty())
    }

    @Test
    fun editTemperatureDeviates() {
        val original = draft("max_print_temperature" to FieldValue.IntV(220))
        val edited = original.set("max_print_temperature", FieldValue.IntV(230))

        assertEquals(setOf("max_print_temperature"), edited.deviations())
        assertEquals(original.current, edited.baseline)
        assertTrue(original.deviations().isEmpty())
    }

    @Test
    fun sameValueAfterCompactIsNotDeviation() {
        val original = draft("density" to FieldValue.Num(1.24))

        assertTrue(original.set("density", FieldValue.Num(1.2402)).deviations().isEmpty())
    }

    @Test
    fun removeFieldDeviates() {
        val original = draft("material_name" to FieldValue.Str("PLA"))
        val edited = original.set("material_name", null)

        assertEquals(setOf("material_name"), edited.deviations())
        assertFalse("material_name" in edited.current.values)
    }

    @Test
    fun resetSectionClears() {
        val original = draft("max_print_temperature" to FieldValue.IntV(220))
        val reset = original
            .set("max_print_temperature", null)
            .set("min_print_temperature", FieldValue.IntV(190))
            .set("material_name", FieldValue.Str("PLA"))
            .resetSection(DraftSection.TEMPERATURES)

        assertEquals(setOf("material_name"), reset.deviations())
        assertEquals(FieldValue.IntV(220), reset.current.values["max_print_temperature"])
        assertFalse("min_print_temperature" in reset.current.values)
    }

    @Test
    fun oversizedDraftDoesNotFit206() {
        var draft = draft(
            "material_class" to FieldValue.EnumV(0),
            "material_name" to FieldValue.Str("A".repeat(63)),
            "brand_name" to FieldValue.Str("B".repeat(31)),
            "tags" to FieldValue.EnumArr((0..15).toList()),
            "primary_color_lab" to FieldValue.Lab(40.0, 20.0, -20.0),
            "primary_color_ral" to FieldValue.Str("9005"),
            "brand_specific_material_id" to FieldValue.Str("C".repeat(16)),
            "brand_specific_package_id" to FieldValue.Str("D".repeat(16)),
            "min_print_temperature" to FieldValue.IntV(190),
            "max_print_temperature" to FieldValue.IntV(220),
            "min_bed_temperature" to FieldValue.IntV(50),
            "max_bed_temperature" to FieldValue.IntV(60),
            "preheat_temperature" to FieldValue.IntV(170),
            "min_chamber_temperature" to FieldValue.IntV(20),
            "max_chamber_temperature" to FieldValue.IntV(40),
            "chamber_temperature" to FieldValue.IntV(30),
        )
        for (index in 0..4) {
            draft = draft.set("secondary_color_$index", FieldValue.Rgba(byteArrayOf(1, 2, 3, -1)))
        }
        val config = SpecConfig.bundled()

        assertTrue(draft.encodedSize(config) > 206)
        assertFalse(draft.fits(206, config))
        assertTrue(draft.fits(draft.encodedSize(config), config))
    }

    @Test
    fun minAboveMaxIsProblem() {
        val draft = draft(
            "material_class" to FieldValue.EnumV(0),
            "min_print_temperature" to FieldValue.IntV(240),
            "max_print_temperature" to FieldValue.IntV(210),
        )

        assertEquals(
            listOf(DraftProblem.InvalidRange("min_print_temperature", "240", "max_print_temperature", "210")),
            draft.problems(SpecConfig.bundled()),
        )
    }

    @Test
    fun missingMaterialClassIsProblem() {
        assertEquals(
            listOf(DraftProblem.MissingRequired("material_class")),
            draft().problems(SpecConfig.bundled()),
        )
    }

    private fun draft(vararg values: Pair<String, FieldValue>): TagDraft {
        val section = Section(mapOf(*values), emptyList(), emptyMap())
        return TagDraft(section, section)
    }
}
