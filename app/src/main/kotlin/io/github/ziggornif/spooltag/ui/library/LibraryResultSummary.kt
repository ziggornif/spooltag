package io.github.ziggornif.spooltag.ui.library

import io.github.ziggornif.spooltag.data.MaterialRow
import io.github.ziggornif.spooltag.ui.draft.fieldLabel
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import io.github.ziggornif.spooltag.ui.draft.withUnit
import org.json.JSONException
import org.json.JSONObject

private const val WEIGHT = "nominal_netto_full_weight"
private const val MIN_TEMPERATURE = "min_print_temperature"
private const val MAX_TEMPERATURE = "max_print_temperature"

internal fun resultSummary(material: MaterialRow, brand: String?, packages: List<String>): String {
    val fields = parseFields(material.fieldsJson)
    val min = fields?.number(MIN_TEMPERATURE)
    val max = fields?.number(MAX_TEMPERATURE)
    val temperature = if (min != null && max != null) {
        "${formatNumber(min)}–${formatNumber(max)}".withUnit(fieldLabel(MAX_TEMPERATURE).unit)
    } else null

    val materialWeight = fields?.number(WEIGHT)
    val weight = if (packages.isEmpty()) materialWeight else {
        packages.map { parseFields(it)?.number(WEIGHT) ?: materialWeight }.distinct().singleOrNull()
    }
    return listOfNotNull(brand, temperature, weight?.let { formatNumber(it).withUnit(fieldLabel(WEIGHT).unit) })
        .joinToString(" · ")
}

internal fun JSONObject.number(key: String): Double? =
    (opt(key) as? Number)?.toDouble()?.takeIf(Double::isFinite)

private fun parseFields(json: String): JSONObject? = try {
    JSONObject(json)
} catch (_: JSONException) {
    null
}
