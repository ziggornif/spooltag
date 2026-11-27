package io.github.ziggornif.spooltag.ui.draft

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.opt.spec.FieldDef
import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.components.SpoolSwatch
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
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

@Composable
internal fun FieldEditor(field: FieldDef, review: DraftReview, viewModel: DraftViewModel, shortTitle: String?) {
    val name = field.name
    val value = review.draft.current.values[name]
    val label = fieldLabel(name)
    val title = shortTitle ?: label.unit?.let { "${label.name} ($it)" } ?: label.name
    when (field.type) {
        FieldType.ENUM, FieldType.ENUM_ARRAY -> EnumEditor(field, value, title) { viewModel.set(name, it) }
        FieldType.TIMESTAMP -> TimestampEditor(value as? FieldValue.Timestamp, title) { viewModel.set(name, it) }
        else -> {
            val error = review.fieldErrors[name]
            val text = review.inputs[name] ?: value?.let(field::display).orEmpty()
            val colors = MaterialTheme.colorScheme
            val accent = SpoolTagTheme.colors.accentText
            OutlinedTextField(
                value = text,
                onValueChange = { viewModel.editText(name, it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(title) },
                singleLine = true,
                isError = error != null || review.issues.any { name in it.fields },
                shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    focusedLabelColor = accent,
                    unfocusedBorderColor = colors.outline,
                    focusedContainerColor = colors.surfaceVariant,
                    unfocusedContainerColor = colors.surfaceVariant,
                    errorContainerColor = colors.surfaceVariant,
                ),
                supportingText = when {
                    error != null -> ({ Text(error) })
                    field.type == FieldType.COLOR_LAB -> ({ Text("L* ; a* ; b*") })
                    else -> null
                },
                leadingIcon = if (field.type == FieldType.COLOR_RGBA) ({
                    val swatch = (parseField(field.type, text) as? FieldValue.Rgba)?.let(::draftSwatchColor)
                    SpoolSwatch(swatch, size = 24.dp, transparent = swatch != null && swatch.alpha < 1f)
                }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = when (field.type) {
                    FieldType.INT -> KeyboardType.Number
                    FieldType.NUMBER -> KeyboardType.Decimal
                    else -> KeyboardType.Text
                }),
            )
        }
    }
}

internal fun draftSwatchColor(value: FieldValue.Rgba): Color? {
    val bytes = value.value
    if (bytes.size !in 3..4) return null
    fun channel(index: Int) = bytes[index].toUByte().toInt() / 255f
    return Color(channel(0), channel(1), channel(2), if (bytes.size == 4) channel(3) else 1f)
}

@Composable
private fun EnumEditor(field: FieldDef, value: FieldValue?, title: String, change: (FieldValue?) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val multi = field.type == FieldType.ENUM_ARRAY
    val selected = (value as? FieldValue.EnumArr)?.values.orEmpty()
    Column {
        Text(title)
        OutlinedButton(
            onClick = { expanded = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = SpoolTagTheme.colors.accentText),
        ) {
            Text(if (value.isPresent()) field.display(value) else "Choisir")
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
    val accent = SpoolTagTheme.colors.accentText
    val textButtonColors = ButtonDefaults.textButtonColors(contentColor = accent)
    Column {
        Text(title)
        Row {
            OutlinedButton(
                onClick = { expanded = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
            ) {
                Text(value?.let { dateFormat.format(Instant.ofEpochSecond(it.value)) } ?: "Choisir")
            }
            if (value != null && clearable) {
                TextButton(onClick = { change(null) }, colors = textButtonColors) { Text("Effacer") }
            }
        }
    }
    if (expanded) {
        val state = rememberDatePickerState(initialSelectedDateMillis = value?.value?.times(1000))
        DatePickerDialog(
            onDismissRequest = { expanded = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedDateMillis != null,
                    colors = textButtonColors,
                    onClick = {
                        state.selectedDateMillis?.let { change(FieldValue.Timestamp(it / 1000)) }
                        expanded = false
                    },
                ) { Text("Valider") }
            },
            dismissButton = {
                TextButton(onClick = { expanded = false }, colors = textButtonColors) { Text("Annuler") }
            },
        ) { DatePicker(state) }
    }
}
