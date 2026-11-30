package io.github.ziggornif.spooltag.ui.library

import io.github.ziggornif.spooltag.data.MaterialRow
import io.github.ziggornif.spooltag.ui.draft.fieldUnit
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import io.github.ziggornif.spooltag.ui.draft.withUnit
import java.util.Locale
import org.json.JSONException
import org.json.JSONObject

private const val WEIGHT = "nominal_netto_full_weight"
private const val MIN_TEMPERATURE = "min_print_temperature"
private const val MAX_TEMPERATURE = "max_print_temperature"

data class LibraryResultSummary(
    val brand: String?,
    val minTemperature: Double?,
    val maxTemperature: Double?,
    val weight: Double?,
) {
    internal fun display(locale: Locale, brandLabel: String? = null): String {
        val temperature = if (minTemperature != null && maxTemperature != null) {
            "${formatNumber(minTemperature, locale)}–${formatNumber(maxTemperature, locale)}"
                .withUnit(fieldUnit(MAX_TEMPERATURE))
        } else null
        val formattedWeight = weight?.let { formatNumber(it, locale).withUnit(fieldUnit(WEIGHT)) }
        return listOfNotNull(brandLabel ?: brand, temperature, formattedWeight).joinToString(" · ")
    }
}

internal fun resultSummary(material: MaterialRow, brand: String?, packages: List<String>): LibraryResultSummary {
    val fields = parseFields(material.fieldsJson)
    val min = fields?.number(MIN_TEMPERATURE)
    val max = fields?.number(MAX_TEMPERATURE)
    val materialWeight = fields?.number(WEIGHT)
    val weight = if (packages.isEmpty()) materialWeight else {
        packages.map { parseFields(it)?.number(WEIGHT) ?: materialWeight }.distinct().singleOrNull()
    }
    return LibraryResultSummary(brand, min, max, weight)
}

internal fun JSONObject.number(key: String): Double? =
    (opt(key) as? Number)?.toDouble()?.takeIf(Double::isFinite)

private fun parseFields(json: String): JSONObject? = try {
    JSONObject(json)
} catch (_: JSONException) {
    null
}
