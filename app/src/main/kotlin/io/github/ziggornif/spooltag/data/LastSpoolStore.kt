package io.github.ziggornif.spooltag.data

import android.content.Context
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class LastSpool(
    val materialName: String?,
    val brand: String?,
    val color: String?,
    val remainingGrams: Double?,
    val totalGrams: Double?,
    val readAtMillis: Long,
    val uidMsbHex: String,
)

internal class LastSpoolStore(context: Context) {
    private val preferences = context.getSharedPreferences("last_spool", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(load())
    val spool = current.asStateFlow()

    @Synchronized
    fun save(content: TagContent, auxPatch: Map<String, FieldValue> = emptyMap()) {
        val record = content.record ?: return
        val main = record.readMain()
        val aux = record.readAux()
        val values = main.section.values.takeUnless { main.corrupt }.orEmpty()
        val total = (values["actual_netto_full_weight"].grams() ?: values["nominal_netto_full_weight"].grams())
            ?.takeIf { it > 0 }
        val consumed = (aux?.section?.values.orEmpty() + auxPatch)["consumed_weight"].grams()
        val snapshot = LastSpool(
            materialName = (values["material_name"] as? FieldValue.Str)?.value?.takeIf { it.isNotBlank() },
            brand = (values["brand_name"] as? FieldValue.Str)?.value?.takeIf { it.isNotBlank() },
            color = (values["primary_color"] as? FieldValue.Rgba)?.value?.toHexString(),
            remainingGrams = if (aux?.corrupt == true) null else total?.minus(consumed ?: 0.0),
            totalGrams = total,
            readAtMillis = System.currentTimeMillis(),
            uidMsbHex = content.uidMsbFirst.toHexString(),
        )
        preferences.edit()
            .putString("material", snapshot.materialName)
            .putString("brand", snapshot.brand)
            .putString("color", snapshot.color)
            .putString("remaining_g", snapshot.remainingGrams?.toString())
            .putString("total_g", snapshot.totalGrams?.toString())
            .putLong("read_at", snapshot.readAtMillis)
            .putString("uid_msb", snapshot.uidMsbHex)
            .apply()
        current.value = snapshot
    }

    private fun load(): LastSpool? {
        val uid = preferences.getString("uid_msb", null) ?: return null
        return LastSpool(
            materialName = preferences.getString("material", null),
            brand = preferences.getString("brand", null),
            color = preferences.getString("color", null),
            remainingGrams = preferences.getString("remaining_g", null)?.toDoubleOrNull(),
            totalGrams = preferences.getString("total_g", null)?.toDoubleOrNull(),
            readAtMillis = preferences.getLong("read_at", 0),
            uidMsbHex = uid,
        )
    }
}

private fun FieldValue?.grams(): Double? = when (this) {
    is FieldValue.Num -> value.takeIf { it.isFinite() }
    is FieldValue.IntV -> value.toDouble()
    else -> null
}
