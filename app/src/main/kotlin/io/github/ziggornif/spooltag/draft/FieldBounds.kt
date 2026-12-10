package io.github.ziggornif.spooltag.draft

private val temperatures = 0..500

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
    "drying_time" to 1..1440,
)
