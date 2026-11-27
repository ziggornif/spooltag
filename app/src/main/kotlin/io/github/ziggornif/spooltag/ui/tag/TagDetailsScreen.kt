package io.github.ziggornif.spooltag.ui.tag

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.nfc.Protection
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.opt.spec.FieldSet
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.ColorSwatch
import io.github.ziggornif.spooltag.ui.draft.displayWithUnit
import io.github.ziggornif.spooltag.ui.draft.fieldLabel
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import io.github.ziggornif.spooltag.ui.draft.isPresent
import io.github.ziggornif.spooltag.ui.nfc.IRREVERSIBLE_MESSAGE
import io.github.ziggornif.spooltag.ui.nfc.UNKNOWN_PROTECTION_MESSAGE

@Composable
internal fun TagDetailsScreen(content: TagContent, spec: SpecConfig, onAux: () -> Unit, onReuse: () -> Unit) {
    val record = checkNotNull(content.record)
    val main = record.readMain()
    val aux = record.readAux()
    val remaining = totalWeight(main.section.values)?.minus(
        weight(aux?.section?.values?.get("consumed_weight")) ?: 0.0,
    )
    val unknown = main.section.unknown.size + (aux?.section?.unknown?.size ?: 0)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Matériau", style = MaterialTheme.typography.titleLarge)
        if (main.corrupt) Text("Les données du matériau sont illisibles.")
        val identity = listOf("brand_name", "material_name", "primary_color")
        val mainValues = main.section.values - "write_protection"
        TagFields(mainValues, spec.main, identity + (mainValues.keys - identity.toSet()))
        val protection = when (content.protection) {
            Protection.NONE -> "Aucune"
            Protection.IRREVERSIBLE -> "Irréversible"
            Protection.PROTECT_PAGE_UNLOCKABLE -> "Mot de passe requis"
            Protection.UNKNOWN -> "Inconnue"
        }
        if (main.section.values["write_protection"].isPresent()) {
            Text("${fieldLabel("write_protection").name} · $protection")
        }

        Text("Suivi de la bobine", style = MaterialTheme.typography.titleLarge)
        when {
            aux == null -> Text("Ce tag n’a pas de zone auxiliaire")
            aux.corrupt -> Text("Les données de suivi sont illisibles.")
            aux.section.values.values.none { it.isPresent() } && aux.section.unknown.isEmpty() ->
                Text("Aucune donnée de suivi")
            else -> TagFields(aux.section.values, spec.aux)
        }
        if (remaining != null && !main.corrupt && aux?.corrupt != true) {
            val label = fieldLabel("remaining_weight")
            Text("${label.name} · ${formatNumber(remaining)} ${label.unit}")
        }
        Text(if (unknown == 1) "1 champ inconnu conservé" else "$unknown champs inconnus conservés")
        Button(onClick = onAux, enabled = aux != null && !aux.corrupt) { Text("Mettre à jour le suivi") }
        when (content.protection) {
            Protection.IRREVERSIBLE -> Text(IRREVERSIBLE_MESSAGE)
            Protection.UNKNOWN -> Text(UNKNOWN_PROTECTION_MESSAGE)
            else -> OutlinedButton(onClick = onReuse) { Text("Réutiliser pour un autre matériau") }
        }
    }
}

@Composable
private fun TagFields(values: Map<String, FieldValue>, fields: FieldSet, order: Iterable<String> = values.keys) {
    for (name in order) {
        val value = values[name] ?: continue
        if (!value.isPresent()) continue
        val field = fields.byName(name) ?: continue
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (value is FieldValue.Rgba) ColorSwatch("#" + value.value.toHexString())
            Text("${fieldLabel(name).name} · ${field.displayWithUnit(value)}")
        }
    }
}

internal fun totalWeight(main: Map<String, FieldValue>): Double? =
    weight(main["actual_netto_full_weight"]) ?: weight(main["nominal_netto_full_weight"])

internal fun weight(value: FieldValue?): Double? = when (value) {
    is FieldValue.Num -> value.value
    is FieldValue.IntV -> value.value.toDouble()
    else -> null
}
