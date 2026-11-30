package io.github.ziggornif.spooltag.draft

import androidx.annotation.StringRes
import io.github.ziggornif.spooltag.R
enum class DraftSection(@StringRes val title: Int, val fields: List<String>) {
    IDENTITE(
        R.string.field_section_identity,
        listOf(
            "brand_name", "material_name", "material_class", "material_type",
            "material_abbreviation", "gtin", "brand_specific_instance_id",
            "brand_specific_package_id", "brand_specific_material_id", "country_of_origin",
        ),
    ),
    COULEURS(
        R.string.field_section_colors,
        listOf(
            "primary_color", "primary_color_lab", "primary_color_ral", "secondary_color_0",
            "secondary_color_1", "secondary_color_2", "secondary_color_3", "secondary_color_4",
            "transmission_distance",
        ),
    ),
    TEMPERATURES(
        R.string.field_section_temperatures,
        listOf(
            "min_print_temperature", "max_print_temperature", "preheat_temperature",
            "min_bed_temperature", "max_bed_temperature", "chamber_temperature",
            "min_chamber_temperature", "max_chamber_temperature",
        ),
    ),
    PHYSIQUE(
        R.string.field_section_physical,
        listOf("density", "filament_diameter", "hardness_shore_a", "hardness_shore_d", "min_nozzle_diameter"),
    ),
    BOBINE(
        R.string.field_section_spool,
        listOf(
            "nominal_netto_full_weight", "actual_netto_full_weight", "nominal_full_length",
            "actual_full_length", "empty_container_weight", "container_width",
            "container_outer_diameter", "container_inner_diameter", "container_hole_diameter",
        ),
    ),
    SECHAGE(R.string.field_section_drying, listOf("drying_temperature", "drying_time")),
    TAGS(R.string.field_section_tags, listOf("tags", "certifications")),
    DATES(R.string.field_section_dates, listOf("manufactured_date", "expiration_date")),
}
