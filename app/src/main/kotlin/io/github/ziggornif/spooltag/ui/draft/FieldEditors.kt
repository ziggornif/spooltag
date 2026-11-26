package io.github.ziggornif.spooltag.ui.draft

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import io.github.ziggornif.spooltag.opt.spec.FieldDef
import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.ColorSwatch
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val rgba = Regex("#?(?:[a-fA-F0-9]{6}|[a-fA-F0-9]{8})")
private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.FRANCE).withZone(ZoneOffset.UTC)

internal fun parseField(type: FieldType, text: String): FieldValue? {
    if (text.isBlank()) return null
    fun number(part: String) = part.trim().replace(',', '.').toDoubleOrNull()?.takeIf(Double::isFinite)
    return when (type) {
        FieldType.STRING -> FieldValue.Str(text)
        FieldType.INT -> text.trim().toLongOrNull()?.let(FieldValue::IntV)
        FieldType.NUMBER -> number(text)?.let(FieldValue::Num)
        FieldType.COLOR_RGBA -> text.trim().takeIf(rgba::matches)?.removePrefix("#")
            ?.let { FieldValue.Rgba(it.hexToByteArray()) }
        FieldType.COLOR_LAB -> {
            val parts = text.split(';').mapNotNull(::number)
            if (parts.size == 3 && text.count { it == ';' } == 2) {
                FieldValue.Lab(parts[0], parts[1], parts[2])
            } else null
        }
        else -> null
    }
}

internal fun FieldDef.display(value: FieldValue?): String = when (value) {
    null -> "—"
    is FieldValue.Str -> value.value
    is FieldValue.IntV -> value.value.toString()
    is FieldValue.Num -> formatNumber(value.value)
    is FieldValue.Bool -> if (value.value) "Oui" else "Non"
    is FieldValue.EnumV -> enumText(value.value)
    is FieldValue.EnumArr -> value.values.joinToString(", ", transform = ::enumText)
    is FieldValue.Timestamp -> dateFormat.format(Instant.ofEpochSecond(value.value))
    is FieldValue.Rgba -> "#" + value.value.toHexString()
    is FieldValue.Lab -> "${value.l} ; ${value.a} ; ${value.b}"
    is FieldValue.UuidV -> value.value.toString()
}

private fun FieldDef.enumText(key: Int): String = enumItems?.get(key)?.replace('_', ' ') ?: key.toString()

@Composable
internal fun FieldEditor(field: FieldDef, review: DraftReview, viewModel: DraftViewModel) {
    val name = field.name
    val value = review.draft.current.values[name]
    val label = fieldLabel(name)
    val title = label.unit?.let { "${label.name} ($it)" } ?: label.name
    when (field.type) {
        FieldType.ENUM, FieldType.ENUM_ARRAY -> EnumEditor(field, value, title) { viewModel.set(name, it) }
        FieldType.TIMESTAMP -> TimestampEditor(value as? FieldValue.Timestamp, title) { viewModel.set(name, it) }
        else -> {
            val error = review.fieldErrors[name]
            val text = review.inputs[name] ?: value?.let(field::display).orEmpty()
            OutlinedTextField(
                value = text,
                onValueChange = { viewModel.editText(name, it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(title) },
                singleLine = true,
                isError = error != null,
                supportingText = when {
                    error != null -> ({ Text(error) })
                    field.type == FieldType.COLOR_LAB -> ({ Text("L* ; a* ; b*") })
                    else -> null
                },
                leadingIcon = if (field.type == FieldType.COLOR_RGBA) ({ ColorSwatch(text) }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = when (field.type) {
                    FieldType.INT -> KeyboardType.Number
                    FieldType.NUMBER -> KeyboardType.Decimal
                    else -> KeyboardType.Text
                }),
            )
        }
    }
}

@Composable
private fun EnumEditor(field: FieldDef, value: FieldValue?, title: String, change: (FieldValue?) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val multi = field.type == FieldType.ENUM_ARRAY
    val selected = (value as? FieldValue.EnumArr)?.values.orEmpty()
    Column {
        Text(title)
        OutlinedButton(onClick = { expanded = true }) {
            Text(if (value == null) "Choisir" else field.display(value))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("Effacer") }, onClick = {
                change(null)
                expanded = false
            })
            field.enumItems.orEmpty().forEach { (key, _) ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (multi) Checkbox(checked = key in selected, onCheckedChange = null)
                            Text(field.enumText(key))
                        }
                    },
                    onClick = {
                        if (multi) {
                            val keys = if (key in selected) selected - key else selected + key
                            change(keys.takeIf { it.isNotEmpty() }?.let(FieldValue::EnumArr))
                        } else {
                            change(FieldValue.EnumV(key))
                            expanded = false
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimestampEditor(
    value: FieldValue.Timestamp?,
    title: String,
    clearable: Boolean = true,
    change: (FieldValue?) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        Text(title)
        Row {
            OutlinedButton(onClick = { expanded = true }) {
                Text(value?.let { dateFormat.format(Instant.ofEpochSecond(it.value)) } ?: "Choisir")
            }
            if (value != null && clearable) TextButton(onClick = { change(null) }) { Text("Effacer") }
        }
    }
    if (expanded) {
        val state = rememberDatePickerState(initialSelectedDateMillis = value?.value?.times(1000))
        DatePickerDialog(
            onDismissRequest = { expanded = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedDateMillis != null,
                    onClick = {
                        state.selectedDateMillis?.let { change(FieldValue.Timestamp(it / 1000)) }
                        expanded = false
                    },
                ) { Text("Valider") }
            },
            dismissButton = { TextButton(onClick = { expanded = false }) { Text("Annuler") } },
        ) { DatePicker(state) }
    }
}
