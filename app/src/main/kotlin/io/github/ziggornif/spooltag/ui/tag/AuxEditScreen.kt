package io.github.ziggornif.spooltag.ui.tag

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.draft.TimestampEditor
import io.github.ziggornif.spooltag.ui.draft.fieldLabel
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import io.github.ziggornif.spooltag.ui.draft.parseField
import io.github.ziggornif.spooltag.ui.nfc.auxPatch

@Composable
internal fun AuxEditScreen(content: TagContent, spec: SpecConfig, onSave: (Section) -> Unit) {
    val record = checkNotNull(content.record)
    val original = checkNotNull(record.readAux()).section.values
    val total = totalWeight(record.readMain().section.values)
    var edits by remember(content) { mutableStateOf(emptyMap<String, FieldValue>()) }
    var errors by remember(content) { mutableStateOf(emptySet<String>()) }
    var showRemaining by remember(content) { mutableStateOf(false) }
    var weightInput by remember(content) { mutableStateOf<String?>(null) }
    val consumed = weight(edits["consumed_weight"] ?: original["consumed_weight"])
    val displayed = if (showRemaining) checkNotNull(total) - (consumed ?: 0.0) else consumed
    fun change(name: String, value: FieldValue?, valid: Boolean) {
        errors = if (valid) errors - name else errors + name
        if (valid) edits = if (value == null) edits - name else edits + (name to value)
    }
    val patch = auxPatch(original, edits)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AuxTextField(
            if (showRemaining) "remaining_weight" else "consumed_weight",
            weightInput ?: displayed?.let(::formatNumber).orEmpty(),
            if ("consumed_weight" in errors) "Saisis un poids valide" else null,
            KeyboardType.Decimal,
        ) { text ->
            weightInput = text
            val number = weight(parseField(FieldType.NUMBER, text))
            val converted = number?.let { if (showRemaining) checkNotNull(total) - it else it }
            if (text.isBlank() && original["consumed_weight"] == null) change("consumed_weight", null, true)
            else change("consumed_weight", converted?.let(FieldValue::Num),
                converted != null && converted >= 0 && (!showRemaining || number >= 0))
        }
        if (total != null) {
            TextButton(enabled = "consumed_weight" !in errors, onClick = {
                showRemaining = !showRemaining
                weightInput = null
            }) {
                Text("Saisir le ${fieldLabel(if (showRemaining) "consumed_weight" else "remaining_weight").name.lowercase()}")
            }
        }

        for (name in listOf("storage_location", "purchase_price", "purchase_currency")) {
            val field = checkNotNull(spec.aux.byName(name))
            val initial = original[name]
            var text by remember(content) {
                mutableStateOf(when (initial) {
                    is FieldValue.Str -> initial.value
                    else -> weight(initial)?.let(::formatNumber).orEmpty()
                })
            }
            val message = when (name) {
                "storage_location" -> "8 octets maximum"
                "purchase_currency" -> "Saisis un code de devise à trois lettres"
                else -> "Saisis un prix valide"
            }
            AuxTextField(name, text, message.takeIf { name in errors },
                if (field.type == FieldType.NUMBER) KeyboardType.Decimal else KeyboardType.Text) { newText ->
                text = newText
                when (name) {
                    "storage_location" -> change(name, FieldValue.Str(text), text.encodeToByteArray().size <= 8)
                    "purchase_currency" -> change(name, FieldValue.Str(text.uppercase()),
                        text.isEmpty() || text.matches(Regex("[A-Za-z]{3}")))
                    else -> {
                        val price = parseField(field.type, text)
                        change(name, price, text.isBlank() && initial == null || (weight(price) ?: -1.0) >= 0)
                    }
                }
            }
        }

        TimestampEditor(
            (edits["purchase_time"] ?: original["purchase_time"]) as? FieldValue.Timestamp,
            fieldLabel("purchase_time").name,
            clearable = false,
        ) { value ->
            if (value != null) change("purchase_time", value, true)
        }
        Button(enabled = patch.values.isNotEmpty() && errors.isEmpty(), onClick = { onSave(patch) }) {
            Text("Écrire le suivi")
        }
    }
}

@Composable
private fun AuxTextField(name: String, text: String, error: String?, keyboard: KeyboardType, edit: (String) -> Unit) {
    val label = fieldLabel(name)
    val title = label.unit?.let { "${label.name} ($it)" } ?: label.name
    OutlinedTextField(
        value = text,
        onValueChange = edit,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(title) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
    )
}
