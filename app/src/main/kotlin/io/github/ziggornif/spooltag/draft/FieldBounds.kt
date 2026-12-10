package io.github.ziggornif.spooltag.draft

private val temperatures = 0.0..500.0

internal val draftFieldBounds = mapOf(
    "min_print_temperature" to temperatures,
    "max_print_temperature" to temperatures,
    "preheat_temperature" to temperatures,
    "min_bed_temperature" to temperatures,
    "max_bed_temperature" to temperatures,
    "min_chamber_temperature" to temperatures,
    "max_chamber_temperature" to temperatures,
    "chamber_temperature" to temperatures,
    "drying_temperature" to temperatures,
    "drying_time" to 1.0..1440.0,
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

internal const val PRIMARY_COLOR_LAB = "primary_color_lab"
internal val labLightnessBounds = 0.0..100.0
internal val labChromaticBounds = -150.0..150.0

internal enum class ConsumedWeightProblem { NEGATIVE, ABOVE_FULL_WEIGHT, NON_FINITE }

internal fun consumedWeightProblem(consumed: Double, fullWeight: Double?): ConsumedWeightProblem? = when {
    !consumed.isFinite() -> ConsumedWeightProblem.NON_FINITE
    consumed < 0 -> ConsumedWeightProblem.NEGATIVE
    fullWeight != null && consumed > fullWeight -> ConsumedWeightProblem.ABOVE_FULL_WEIGHT
    else -> null
}
