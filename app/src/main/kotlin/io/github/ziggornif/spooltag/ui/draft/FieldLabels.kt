package io.github.ziggornif.spooltag.ui.draft

import io.github.ziggornif.spooltag.opt.spec.FieldDef
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import java.math.BigDecimal
import java.math.RoundingMode

data class FieldLabel(val name: String, val unit: String? = null)

private val labels = mapOf(
    "brand_name" to FieldLabel("Marque"),
    "material_name" to FieldLabel("Nom du matériau"),
    "material_class" to FieldLabel("Classe de matériau"),
    "material_type" to FieldLabel("Type de matériau"),
    "material_abbreviation" to FieldLabel("Abréviation"),
    "gtin" to FieldLabel("Code GTIN"),
    "brand_specific_instance_id" to FieldLabel("Identifiant de la bobine"),
    "brand_specific_package_id" to FieldLabel("Identifiant du conditionnement"),
    "brand_specific_material_id" to FieldLabel("Identifiant du matériau"),
    "country_of_origin" to FieldLabel("Pays d’origine"),
    "primary_color" to FieldLabel("Couleur principale"),
    "primary_color_lab" to FieldLabel("Couleur principale (L*, a*, b*)"),
    "primary_color_ral" to FieldLabel("Couleur principale", "RAL"),
    "secondary_color_0" to FieldLabel("Couleur secondaire 1"),
    "secondary_color_1" to FieldLabel("Couleur secondaire 2"),
    "secondary_color_2" to FieldLabel("Couleur secondaire 3"),
    "secondary_color_3" to FieldLabel("Couleur secondaire 4"),
    "secondary_color_4" to FieldLabel("Couleur secondaire 5"),
    "transmission_distance" to FieldLabel("Distance de transmission", "HueForge TD"),
    "min_print_temperature" to FieldLabel("Température buse min", "°C"),
    "max_print_temperature" to FieldLabel("Température buse max", "°C"),
    "preheat_temperature" to FieldLabel("Température de préchauffage", "°C"),
    "min_bed_temperature" to FieldLabel("Température plateau min", "°C"),
    "max_bed_temperature" to FieldLabel("Température plateau max", "°C"),
    "chamber_temperature" to FieldLabel("Température caisson", "°C"),
    "min_chamber_temperature" to FieldLabel("Température caisson min", "°C"),
    "max_chamber_temperature" to FieldLabel("Température caisson max", "°C"),
    "density" to FieldLabel("Densité", "g/cm³"),
    "filament_diameter" to FieldLabel("Diamètre du filament", "mm"),
    "hardness_shore_a" to FieldLabel("Dureté Shore A"),
    "hardness_shore_d" to FieldLabel("Dureté Shore D"),
    "min_nozzle_diameter" to FieldLabel("Diamètre de buse min", "mm"),
    "nominal_netto_full_weight" to FieldLabel("Poids net nominal", "g"),
    "actual_netto_full_weight" to FieldLabel("Poids net réel", "g"),
    "nominal_full_length" to FieldLabel("Longueur nominale", "mm"),
    "actual_full_length" to FieldLabel("Longueur réelle", "mm"),
    "empty_container_weight" to FieldLabel("Poids de la bobine vide", "g"),
    "container_width" to FieldLabel("Largeur de la bobine", "mm"),
    "container_outer_diameter" to FieldLabel("Diamètre extérieur de la bobine", "mm"),
    "container_inner_diameter" to FieldLabel("Diamètre intérieur de la bobine", "mm"),
    "container_hole_diameter" to FieldLabel("Diamètre de l’alésage", "mm"),
    "drying_temperature" to FieldLabel("Température de séchage", "°C"),
    "drying_time" to FieldLabel("Durée de séchage", "min"),
    "tags" to FieldLabel("Propriétés"),
    "certifications" to FieldLabel("Certifications"),
    "manufactured_date" to FieldLabel("Date de fabrication"),
    "expiration_date" to FieldLabel("Date de péremption"),
    "write_protection" to FieldLabel("Protection en écriture"),
    "consumed_weight" to FieldLabel("Poids consommé", "g"),
    "remaining_weight" to FieldLabel("Poids restant", "g"),
    "workgroup" to FieldLabel("Groupe de travail"),
    "storage_location" to FieldLabel("Emplacement"),
    "purchase_time" to FieldLabel("Date d’achat"),
    "purchase_price" to FieldLabel("Prix d’achat"),
    "purchase_currency" to FieldLabel("Devise d’achat"),
    "last_stir_time" to FieldLabel("Dernier brassage"),
    "general_purpose_range_user" to FieldLabel("Fournisseur des champs personnalisés"),
    "instance_uuid" to FieldLabel("UUID de la bobine"),
    "material_uuid" to FieldLabel("UUID du matériau"),
    "package_uuid" to FieldLabel("UUID du conditionnement"),
    "brand_uuid" to FieldLabel("UUID de la marque"),
    "viscosity_18c" to FieldLabel("Viscosité à 18 °C", "mPa·s"),
    "viscosity_25c" to FieldLabel("Viscosité à 25 °C", "mPa·s"),
    "viscosity_40c" to FieldLabel("Viscosité à 40 °C", "mPa·s"),
    "viscosity_60c" to FieldLabel("Viscosité à 60 °C", "mPa·s"),
    "container_volumetric_capacity" to FieldLabel("Capacité du contenant", "ml"),
    "cure_wavelength" to FieldLabel("Longueur d’onde de polymérisation", "nm"),
)

fun fieldLabel(field: String): FieldLabel = labels[field] ?: FieldLabel(field)

// A locale-independent decimal point matches the reference representation and is accepted in editors.
internal fun formatNumber(value: Double): String =
    if (value.isFinite()) BigDecimal(value).setScale(3, RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString()
    else "—"

internal fun FieldDef.displayWithUnit(value: FieldValue?): String {
    val text = display(value)
    val unit = fieldLabel(name).unit
    return if (value != null && unit != null) "$text $unit" else text
}

private val identifiers = Regex("\\b[a-z][a-z0-9]*(?:_[a-z0-9]+)+\\b")

internal fun localizeFieldNames(problem: String): String =
    identifiers.replace(problem) { fieldLabel(it.value).name }
