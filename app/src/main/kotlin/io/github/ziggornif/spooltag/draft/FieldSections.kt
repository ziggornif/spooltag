package io.github.ziggornif.spooltag.draft

enum class DraftSection(val title: String, val fields: List<String>) {
    IDENTITE(
        "Identité",
        listOf(
            "brand_name", "material_name", "material_class", "material_type",
            "material_abbreviation", "gtin", "brand_specific_instance_id",
            "brand_specific_package_id", "brand_specific_material_id", "country_of_origin",
        ),
    ),
    COULEURS(
        "Couleurs",
        listOf(
            "primary_color", "primary_color_lab", "primary_color_ral", "secondary_color_0",
            "secondary_color_1", "secondary_color_2", "secondary_color_3", "secondary_color_4",
            "transmission_distance",
        ),
    ),
    TEMPERATURES(
        "Températures",
        listOf(
            "min_print_temperature", "max_print_temperature", "preheat_temperature",
            "min_bed_temperature", "max_bed_temperature", "chamber_temperature",
            "min_chamber_temperature", "max_chamber_temperature",
        ),
    ),
    PHYSIQUE(
        "Physique",
        listOf("density", "filament_diameter", "hardness_shore_a", "hardness_shore_d", "min_nozzle_diameter"),
    ),
    BOBINE(
        "Bobine",
        listOf(
            "nominal_netto_full_weight", "actual_netto_full_weight", "nominal_full_length",
            "actual_full_length", "empty_container_weight", "container_width",
            "container_outer_diameter", "container_inner_diameter", "container_hole_diameter",
        ),
    ),
    SECHAGE("Séchage", listOf("drying_temperature", "drying_time")),
    TAGS("Tags", listOf("tags", "certifications")),
    DATES("Dates", listOf("manufactured_date", "expiration_date")),
}
