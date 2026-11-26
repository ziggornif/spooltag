package io.github.ziggornif.spooltag.data

import android.util.Log
import io.github.ziggornif.spooltag.opt.section.FieldValidationException
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.section.SectionCodec
import io.github.ziggornif.spooltag.opt.spec.FieldDef
import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.UUID

object DraftMapper {
    fun toSection(material: MaterialRow, pkg: PackageRow?, brandName: String, config: SpecConfig): Section {
        val source = mutableMapOf<String, Any?>()
        readFields(material.fieldsJson, source)
        pkg?.let { readFields(it.fieldsJson, source) }

        fun set(name: String, value: Any?) {
            if (value != null) source[name] = value
        }
        set("material_class", material.materialClass)
        set("material_type", material.type ?: material.abbreviation)
        set("material_name", material.name)
        set("brand_name", brandName)
        set("material_abbreviation", material.abbreviation)
        set("primary_color", material.primaryColor)
        set("gtin", pkg?.gtin)
        set("actual_netto_full_weight", source["nominal_netto_full_weight"])

        val values = buildMap {
            for ((name, raw) in source) {
                if (name.endsWith("_uuid")) continue
                val field = config.main.byName(name)
                val value = field?.convert(raw)
                if (value == null) {
                    Log.w("DraftMapper", "Dropping invalid or unknown value for $name")
                    continue
                }
                try {
                    SectionCodec.encode(config.main, Section(mapOf(name to value), emptyList(), emptyMap()))
                    put(name, value)
                } catch (failure: FieldValidationException) {
                    Log.w("DraftMapper", "Dropping $name: ${failure.reason}")
                }
            }
        }
        return Section(values, emptyList(), emptyMap())
    }

    private fun readFields(json: String, into: MutableMap<String, Any?>) {
        try {
            val fields = JSONObject(json)
            for (key in fields.keys()) into[key] = fields.opt(key)
        } catch (failure: JSONException) {
            Log.w("DraftMapper", "Dropping malformed snapshot fields", failure)
        }
    }

    private fun FieldDef.convert(raw: Any?): FieldValue? = when (type) {
        FieldType.BOOL -> (raw as? Boolean)?.let(FieldValue::Bool)
        FieldType.INT -> raw.integer()?.let(FieldValue::IntV)
        FieldType.NUMBER -> raw.number()?.let(FieldValue::Num)
        FieldType.STRING -> (raw as? String)?.let(FieldValue::Str)
        FieldType.ENUM -> enumKey(raw)?.let(FieldValue::EnumV)
        FieldType.ENUM_ARRAY -> (raw as? JSONArray)?.let { array ->
            val keys = (0 until array.length()).mapNotNull { enumKey(array.opt(it)) }
            keys.takeIf { it.isNotEmpty() || array.length() == 0 }?.let(FieldValue::EnumArr)
        }
        FieldType.TIMESTAMP -> raw.integer()?.let(FieldValue::Timestamp)
        FieldType.COLOR_RGBA -> (raw as? String)?.takeIf { color.matches(it) }
            ?.let { FieldValue.Rgba(it.drop(1).hexToByteArray()) }
        FieldType.COLOR_LAB -> (raw as? JSONArray)?.takeIf { it.length() == 3 }?.let { array ->
            val l = array.opt(0).number() ?: return@let null
            val a = array.opt(1).number() ?: return@let null
            val b = array.opt(2).number() ?: return@let null
            FieldValue.Lab(l, a, b)
        }
        FieldType.UUID -> (raw as? String)?.let {
            try {
                FieldValue.UuidV(UUID.fromString(it))
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    private fun FieldDef.enumKey(raw: Any?): Int? {
        val key = enumItems?.entries?.firstOrNull { it.value == raw }?.key
        if (key == null) Log.w("DraftMapper", "Dropping unknown enum item for $name")
        return key
    }

    private fun Any?.integer(): Long? =
        (this as? Number)?.toString()?.toBigDecimalOrNull()?.let {
            try {
                it.longValueExact()
            } catch (_: ArithmeticException) {
                null
            }
        }

    private fun Any?.number(): Double? = (this as? Number)?.toDouble()?.takeIf(Double::isFinite)

    private val color = Regex("#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})")
}
