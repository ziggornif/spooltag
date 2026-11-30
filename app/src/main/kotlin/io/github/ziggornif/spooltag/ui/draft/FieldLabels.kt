package io.github.ziggornif.spooltag.ui.draft

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.opt.spec.FieldDef
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.UiText
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private data class FieldLabel(@StringRes val nameRes: Int, val unit: String? = null)

private val labels = mapOf(
    "brand_name" to FieldLabel(R.string.field_brand_name),
    "material_name" to FieldLabel(R.string.field_material_name),
    "material_class" to FieldLabel(R.string.field_material_class),
    "material_type" to FieldLabel(R.string.field_material_type),
    "material_abbreviation" to FieldLabel(R.string.field_material_abbreviation),
    "gtin" to FieldLabel(R.string.field_gtin),
    "brand_specific_instance_id" to FieldLabel(R.string.field_brand_specific_instance_id),
    "brand_specific_package_id" to FieldLabel(R.string.field_brand_specific_package_id),
    "brand_specific_material_id" to FieldLabel(R.string.field_brand_specific_material_id),
    "country_of_origin" to FieldLabel(R.string.field_country_of_origin),
    "primary_color" to FieldLabel(R.string.field_primary_color),
    "primary_color_lab" to FieldLabel(R.string.field_primary_color_lab),
    "primary_color_ral" to FieldLabel(R.string.field_primary_color_ral, "RAL"),
    "secondary_color_0" to FieldLabel(R.string.field_secondary_color_0),
    "secondary_color_1" to FieldLabel(R.string.field_secondary_color_1),
    "secondary_color_2" to FieldLabel(R.string.field_secondary_color_2),
    "secondary_color_3" to FieldLabel(R.string.field_secondary_color_3),
    "secondary_color_4" to FieldLabel(R.string.field_secondary_color_4),
    "transmission_distance" to FieldLabel(R.string.field_transmission_distance, "HueForge TD"),
    "min_print_temperature" to FieldLabel(R.string.field_min_print_temperature, "°C"),
    "max_print_temperature" to FieldLabel(R.string.field_max_print_temperature, "°C"),
    "preheat_temperature" to FieldLabel(R.string.field_preheat_temperature, "°C"),
    "min_bed_temperature" to FieldLabel(R.string.field_min_bed_temperature, "°C"),
    "max_bed_temperature" to FieldLabel(R.string.field_max_bed_temperature, "°C"),
    "chamber_temperature" to FieldLabel(R.string.field_chamber_temperature, "°C"),
    "min_chamber_temperature" to FieldLabel(R.string.field_min_chamber_temperature, "°C"),
    "max_chamber_temperature" to FieldLabel(R.string.field_max_chamber_temperature, "°C"),
    "density" to FieldLabel(R.string.field_density, "g/cm³"),
    "filament_diameter" to FieldLabel(R.string.field_filament_diameter, "mm"),
    "hardness_shore_a" to FieldLabel(R.string.field_hardness_shore_a),
    "hardness_shore_d" to FieldLabel(R.string.field_hardness_shore_d),
    "min_nozzle_diameter" to FieldLabel(R.string.field_min_nozzle_diameter, "mm"),
    "nominal_netto_full_weight" to FieldLabel(R.string.field_nominal_netto_full_weight, "g"),
    "actual_netto_full_weight" to FieldLabel(R.string.field_actual_netto_full_weight, "g"),
    "nominal_full_length" to FieldLabel(R.string.field_nominal_full_length, "mm"),
    "actual_full_length" to FieldLabel(R.string.field_actual_full_length, "mm"),
    "empty_container_weight" to FieldLabel(R.string.field_empty_container_weight, "g"),
    "container_width" to FieldLabel(R.string.field_container_width, "mm"),
    "container_outer_diameter" to FieldLabel(R.string.field_container_outer_diameter, "mm"),
    "container_inner_diameter" to FieldLabel(R.string.field_container_inner_diameter, "mm"),
    "container_hole_diameter" to FieldLabel(R.string.field_container_hole_diameter, "mm"),
    "drying_temperature" to FieldLabel(R.string.field_drying_temperature, "°C"),
    "drying_time" to FieldLabel(R.string.field_drying_time, "min"),
    "tags" to FieldLabel(R.string.field_tags),
    "certifications" to FieldLabel(R.string.field_certifications),
    "manufactured_date" to FieldLabel(R.string.field_manufactured_date),
    "expiration_date" to FieldLabel(R.string.field_expiration_date),
    "write_protection" to FieldLabel(R.string.field_write_protection),
    "consumed_weight" to FieldLabel(R.string.field_consumed_weight, "g"),
    "remaining_weight" to FieldLabel(R.string.field_remaining_weight, "g"),
    "workgroup" to FieldLabel(R.string.field_workgroup),
    "storage_location" to FieldLabel(R.string.field_storage_location),
    "purchase_time" to FieldLabel(R.string.field_purchase_time),
    "purchase_price" to FieldLabel(R.string.field_purchase_price),
    "purchase_currency" to FieldLabel(R.string.field_purchase_currency),
    "last_stir_time" to FieldLabel(R.string.field_last_stir_time),
    "general_purpose_range_user" to FieldLabel(R.string.field_general_purpose_range_user),
    "instance_uuid" to FieldLabel(R.string.field_instance_uuid),
    "material_uuid" to FieldLabel(R.string.field_material_uuid),
    "package_uuid" to FieldLabel(R.string.field_package_uuid),
    "brand_uuid" to FieldLabel(R.string.field_brand_uuid),
    "viscosity_18c" to FieldLabel(R.string.field_viscosity_18c, "mPa·s"),
    "viscosity_25c" to FieldLabel(R.string.field_viscosity_25c, "mPa·s"),
    "viscosity_40c" to FieldLabel(R.string.field_viscosity_40c, "mPa·s"),
    "viscosity_60c" to FieldLabel(R.string.field_viscosity_60c, "mPa·s"),
    "container_volumetric_capacity" to FieldLabel(R.string.field_container_volumetric_capacity, "ml"),
    "cure_wavelength" to FieldLabel(R.string.field_cure_wavelength, "nm"),
)

internal fun fieldUnit(field: String): String? = labels[field]?.unit

internal fun fieldNameText(field: String): UiText =
    labels[field]?.let { UiText.Res(it.nameRes) } ?: UiText.Raw(field)

@Composable
internal fun fieldName(field: String): String = fieldNameText(field).asString()

private val enumLabels = mapOf(
    "filtration_recommended" to R.string.enum_filtration_recommended,
    "biocompatible" to R.string.enum_biocompatible,
    "home_compostable" to R.string.enum_home_compostable,
    "industrially_compostable" to R.string.enum_industrially_compostable,
    "bio_based" to R.string.enum_bio_based,
    "antibacterial" to R.string.enum_antibacterial,
    "air_filtering" to R.string.enum_air_filtering,
    "abrasive" to R.string.enum_abrasive,
    "foaming" to R.string.enum_foaming,
    "castable" to R.string.enum_castable,
    "self_extinguishing" to R.string.enum_self_extinguishing,
    "paramagnetic" to R.string.enum_paramagnetic,
    "radiation_shielding" to R.string.enum_radiation_shielding,
    "high_temperature" to R.string.enum_high_temperature,
    "high_speed" to R.string.enum_high_speed,
    "uv_resistant" to R.string.enum_uv_resistant,
    "esd_safe" to R.string.enum_esd_safe,
    "conductive" to R.string.enum_conductive,
    "emi_shielding" to R.string.enum_emi_shielding,
    "blend" to R.string.enum_blend,
    "water_soluble" to R.string.enum_water_soluble,
    "ipa_soluble" to R.string.enum_ipa_soluble,
    "limonene_soluble" to R.string.enum_limonene_soluble,
    "acetone_soluble" to R.string.enum_acetone_soluble,
    "low_outgassing" to R.string.enum_low_outgassing,
    "matte" to R.string.enum_matte,
    "silk" to R.string.enum_silk,
    "translucent" to R.string.enum_translucent,
    "transparent" to R.string.enum_transparent,
    "without_pigments" to R.string.enum_without_pigments,
    "iridescent" to R.string.enum_iridescent,
    "pearlescent" to R.string.enum_pearlescent,
    "glitter" to R.string.enum_glitter,
    "glow_in_the_dark" to R.string.enum_glow_in_the_dark,
    "neon" to R.string.enum_neon,
    "illuminescent_color_change" to R.string.enum_illuminescent_color_change,
    "temperature_color_change" to R.string.enum_temperature_color_change,
    "gradual_color_change" to R.string.enum_gradual_color_change,
    "coextruded" to R.string.enum_coextruded,
    "contains_carbon" to R.string.enum_contains_carbon,
    "contains_carbon_fiber" to R.string.enum_contains_carbon_fiber,
    "contains_carbon_nano_tubes" to R.string.enum_contains_carbon_nano_tubes,
    "contains_graphene" to R.string.enum_contains_graphene,
    "contains_glass" to R.string.enum_contains_glass,
    "contains_glass_fiber" to R.string.enum_contains_glass_fiber,
    "contains_kevlar" to R.string.enum_contains_kevlar,
    "contains_ptfe" to R.string.enum_contains_ptfe,
    "contains_stone" to R.string.enum_contains_stone,
    "contains_magnetite" to R.string.enum_contains_magnetite,
    "contains_organic_material" to R.string.enum_contains_organic_material,
    "contains_cork" to R.string.enum_contains_cork,
    "contains_wax" to R.string.enum_contains_wax,
    "contains_wood" to R.string.enum_contains_wood,
    "contains_algae" to R.string.enum_contains_algae,
    "contains_bamboo" to R.string.enum_contains_bamboo,
    "contains_pine" to R.string.enum_contains_pine,
    "contains_ceramic" to R.string.enum_contains_ceramic,
    "contains_boron_carbide" to R.string.enum_contains_boron_carbide,
    "contains_metal" to R.string.enum_contains_metal,
    "contains_bronze" to R.string.enum_contains_bronze,
    "contains_iron" to R.string.enum_contains_iron,
    "contains_steel" to R.string.enum_contains_steel,
    "contains_silver" to R.string.enum_contains_silver,
    "contains_copper" to R.string.enum_contains_copper,
    "contains_aluminium" to R.string.enum_contains_aluminium,
    "contains_brass" to R.string.enum_contains_brass,
    "contains_tungsten" to R.string.enum_contains_tungsten,
    "imitates_wood" to R.string.enum_imitates_wood,
    "imitates_metal" to R.string.enum_imitates_metal,
    "imitates_marble" to R.string.enum_imitates_marble,
    "imitates_stone" to R.string.enum_imitates_stone,
    "lithophane" to R.string.enum_lithophane,
    "recycled" to R.string.enum_recycled,
    "limited_edition" to R.string.enum_limited_edition,
    "ul_2818" to R.string.enum_ul_2818,
    "ul_94_v0" to R.string.enum_ul_94_v0,
    "ul_2904" to R.string.enum_ul_2904,
)

private val protectionLabels = mapOf(
    "no" to R.string.enum_write_protection_none,
    "irreversible" to R.string.enum_write_protection_irreversible,
    "protect_page_unlockable" to R.string.enum_write_protection_password,
)

internal fun FieldDef.enumText(key: Int, locale: Locale, resources: Resources): String {
    val specName = enumItems?.get(key) ?: return formatNumber(key, locale)
    val label = when (name) {
        "tags", "certifications" -> enumLabels[specName]
        "write_protection" -> protectionLabels[specName]
        else -> null
    }
    return label?.let(resources::getString) ?: specName.replace('_', ' ')
}

internal fun FieldValue?.isPresent(): Boolean = when (this) {
    null -> false
    is FieldValue.EnumArr -> values.isNotEmpty()
    else -> true
}

private fun numberFormat(locale: Locale) = DecimalFormat("#,##0.###", DecimalFormatSymbols(locale).apply {
    if (locale.language == "fr") groupingSeparator = '\u202f'
})

internal fun formatNumber(value: Double, locale: Locale): String =
    if (value.isFinite()) numberFormat(locale).format(BigDecimal(value).setScale(3, RoundingMode.HALF_EVEN))
    else "—"

internal fun formatNumber(value: Long, locale: Locale): String = numberFormat(locale).format(value)

internal fun formatNumber(value: Int, locale: Locale): String = formatNumber(value.toLong(), locale)

internal fun FieldDef.displayWithUnit(value: FieldValue?, locale: Locale, resources: Resources): String {
    if (name == "drying_time" && value is FieldValue.IntV) return formatDuration(value.value, locale)
    return display(value, locale, resources).withUnit(fieldUnit(name).takeIf { value != null })
}

private fun formatDuration(minutes: Long, locale: Locale): String {
    val hours = minutes / 60
    val remainder = minutes % 60
    if (hours <= 0) return formatNumber(minutes, locale).withUnit("min")
    val hourText = formatNumber(hours, locale).withUnit("h")
    return if (remainder == 0L) hourText else "$hourText\u00a0${formatNumber(remainder, locale).withUnit("min")}"
}

internal fun FieldValue.Rgba.displayHex(): String {
    val end = if (value.size == 4 && value[3] == 0xff.toByte()) 3 else value.size
    return "#${value.toHexString(endIndex = end, format = HexFormat.UpperCase)}"
}

internal fun String.withUnit(unit: String?): String = if (unit == null) this else "$this\u00a0$unit"
