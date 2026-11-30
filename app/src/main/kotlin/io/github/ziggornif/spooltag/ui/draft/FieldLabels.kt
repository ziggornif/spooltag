package io.github.ziggornif.spooltag.ui.draft

import io.github.ziggornif.spooltag.opt.spec.FieldDef
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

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
    "viscosity_18c" to FieldLabel("Viscosité à 18\u00a0°C", "mPa·s"),
    "viscosity_25c" to FieldLabel("Viscosité à 25\u00a0°C", "mPa·s"),
    "viscosity_40c" to FieldLabel("Viscosité à 40\u00a0°C", "mPa·s"),
    "viscosity_60c" to FieldLabel("Viscosité à 60\u00a0°C", "mPa·s"),
    "container_volumetric_capacity" to FieldLabel("Capacité du contenant", "ml"),
    "cure_wavelength" to FieldLabel("Longueur d’onde de polymérisation", "nm"),
)

fun fieldLabel(field: String): FieldLabel = labels[field] ?: FieldLabel(field)

private val enumLabels = mapOf(
    "filtration_recommended" to "Filtration recommandée",
    "biocompatible" to "Biocompatible",
    "home_compostable" to "Compostable à domicile",
    "industrially_compostable" to "Compostable industriellement",
    "bio_based" to "Biosourcé",
    "antibacterial" to "Antibactérien",
    "air_filtering" to "Filtre l’air",
    "abrasive" to "Abrasif",
    "foaming" to "Expansible à l’extrusion",
    "castable" to "Pour moulage à modèle perdu",
    "self_extinguishing" to "Auto-extinguible",
    "paramagnetic" to "Paramagnétique",
    "radiation_shielding" to "Protection contre les rayonnements",
    "high_temperature" to "Résistant aux hautes températures",
    "high_speed" to "Impression rapide",
    "uv_resistant" to "Résistant aux UV",
    "esd_safe" to "Dissipatif électrostatique (ESD)",
    "conductive" to "Conducteur électrique",
    "emi_shielding" to "Blindage électromagnétique",
    "blend" to "Mélange de polymères ou d’additifs",
    "water_soluble" to "Soluble dans l’eau",
    "ipa_soluble" to "Soluble dans l’alcool isopropylique",
    "limonene_soluble" to "Soluble dans le limonène",
    "acetone_soluble" to "Soluble dans l’acétone",
    "low_outgassing" to "Faible dégazage",
    "matte" to "Mat",
    "silk" to "Soyeux",
    "translucent" to "Translucide",
    "transparent" to "Transparent",
    "without_pigments" to "Sans pigments",
    "iridescent" to "Irisé",
    "pearlescent" to "Nacré",
    "glitter" to "Pailleté",
    "glow_in_the_dark" to "Phosphorescent",
    "neon" to "Fluorescent",
    "illuminescent_color_change" to "Luminescence de couleur différente",
    "temperature_color_change" to "Thermochromique",
    "gradual_color_change" to "Dégradé de couleurs",
    "coextruded" to "Couleurs coextrudées",
    "contains_carbon" to "Contient du carbone",
    "contains_carbon_fiber" to "Contient des fibres de carbone",
    "contains_carbon_nano_tubes" to "Contient des nanotubes de carbone",
    "contains_graphene" to "Contient du graphène",
    "contains_glass" to "Contient du verre",
    "contains_glass_fiber" to "Contient des fibres de verre",
    "contains_kevlar" to "Contient du Kevlar",
    "contains_ptfe" to "Contient du PTFE",
    "contains_stone" to "Contient de la pierre",
    "contains_magnetite" to "Contient de la magnétite",
    "contains_organic_material" to "Contient des matières organiques",
    "contains_cork" to "Contient du liège",
    "contains_wax" to "Contient de la cire",
    "contains_wood" to "Contient du bois",
    "contains_algae" to "Contient des algues",
    "contains_bamboo" to "Contient du bambou",
    "contains_pine" to "Contient du pin",
    "contains_ceramic" to "Contient de la céramique",
    "contains_boron_carbide" to "Contient du carbure de bore",
    "contains_metal" to "Contient du métal",
    "contains_bronze" to "Contient du bronze",
    "contains_iron" to "Contient du fer",
    "contains_steel" to "Contient de l’acier",
    "contains_silver" to "Contient de l’argent",
    "contains_copper" to "Contient du cuivre",
    "contains_aluminium" to "Contient de l’aluminium",
    "contains_brass" to "Contient du laiton",
    "contains_tungsten" to "Contient du tungstène",
    "imitates_wood" to "Imitation bois",
    "imitates_metal" to "Imitation métal",
    "imitates_marble" to "Imitation marbre",
    "imitates_stone" to "Imitation pierre",
    "lithophane" to "Pour lithophanie",
    "recycled" to "Contient des matières recyclées",
    "limited_edition" to "Édition limitée",
    "ul_2818" to "UL 2818",
    "ul_94_v0" to "UL 94 V-0",
    "ul_2904" to "UL 2904",
)

internal fun FieldDef.enumText(key: Int, locale: Locale): String {
    val specName = enumItems?.get(key) ?: return formatNumber(key, locale)
    val label = if (name == "tags" || name == "certifications") enumLabels[specName] else null
    return label ?: specName.replace('_', ' ')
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

internal fun FieldDef.displayWithUnit(value: FieldValue?, locale: Locale): String {
    if (name == "drying_time" && value is FieldValue.IntV) return formatDuration(value.value, locale)
    return display(value, locale).withUnit(fieldLabel(name).unit.takeIf { value != null })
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

private val identifiers = Regex("\\b[a-z][a-z0-9]*(?:_[a-z0-9]+)+\\b")

internal fun localizeFieldNames(problem: String): String =
    identifiers.replace(problem) { fieldLabel(it.value).name }
