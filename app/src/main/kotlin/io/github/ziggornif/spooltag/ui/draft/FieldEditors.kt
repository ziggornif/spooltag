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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.opt.spec.FieldDef
import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.components.SpoolSwatch
import io.github.ziggornif.spooltag.ui.components.toSwatchColor
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val rgba = Regex("#?(?:[a-fA-F0-9]{6}|[a-fA-F0-9]{8})")
private val englishGroupedNumber = Regex("""[+-]?[0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]*)?(?:[eE][+-]?[0-9]+)?""")

private fun dateFormat(locale: Locale): DateTimeFormatter {
    val formatter = if (locale.language == "fr") DateTimeFormatter.ofPattern("dd/MM/uuuu", locale)
    else DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale)
    return formatter.withZone(ZoneOffset.UTC)
}

private fun String.removeGrouping(locale: Locale): String? = when {
    locale.language == "fr" -> replace("\u202f", "").replace("\u00a0", "").replace(" ", "")
    ',' !in this -> this
    englishGroupedNumber.matches(this) -> replace(",", "")
    else -> null
}

internal fun parseField(type: FieldType, text: String, locale: Locale): FieldValue? {
    if (text.isBlank()) return null
    fun number(part: String) = part.trim().removeGrouping(locale)
        ?.let { if (locale.language == "fr") it.replace(',', '.') else it }
        ?.toDoubleOrNull()?.takeIf(Double::isFinite)
    return when (type) {
        FieldType.STRING -> FieldValue.Str(text)
        FieldType.INT -> text.trim().removeGrouping(locale)?.toLongOrNull()?.let(FieldValue::IntV)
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

internal fun FieldDef.display(value: FieldValue?, locale: Locale): String = when (value) {
    null -> "—"
    is FieldValue.Str -> value.value
    is FieldValue.IntV -> if (name == "gtin") value.value.toString() else formatNumber(value.value, locale)
    is FieldValue.Num -> formatNumber(value.value, locale)
    is FieldValue.Bool -> if (value.value) "Oui" else "Non"
    is FieldValue.EnumV -> enumText(value.value, locale)
    is FieldValue.EnumArr -> value.values.joinToString(", ", transform = { enumText(it, locale) })
    is FieldValue.Timestamp -> dateFormat(locale).format(Instant.ofEpochSecond(value.value))
    is FieldValue.Rgba -> value.displayHex()
    is FieldValue.Lab -> "${formatNumber(value.l, locale)} ; ${formatNumber(value.a, locale)} ; ${formatNumber(value.b, locale)}"
    is FieldValue.UuidV -> value.value.toString()
}

@Composable
internal fun FieldEditor(field: FieldDef, review: DraftReview, viewModel: DraftViewModel, shortTitle: String?) {
    val locale = currentUiLocale()
    val name = field.name
    val value = review.draft.current.values[name]
    val label = fieldLabel(name)
    val title = shortTitle ?: label.unit?.let { "${label.name} ($it)" } ?: label.name
    when (field.type) {
        FieldType.ENUM, FieldType.ENUM_ARRAY -> EnumEditor(field, value, title) { viewModel.set(name, it) }
        FieldType.TIMESTAMP -> TimestampEditor(value as? FieldValue.Timestamp, title) { viewModel.set(name, it) }
        else -> {
            val error = review.fieldErrors[name]
            val text = review.inputs[name] ?: value?.let { field.display(it, locale) }.orEmpty()
            val colors = MaterialTheme.colorScheme
            val accent = SpoolTagTheme.colors.accentText
            OutlinedTextField(
                value = text,
                onValueChange = { viewModel.editText(name, it, locale) },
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
                    val swatch = (parseField(field.type, text, locale) as? FieldValue.Rgba)?.toSwatchColor()
                    SpoolSwatch(swatch, size = 24.dp)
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

@Composable
private fun EnumEditor(field: FieldDef, value: FieldValue?, title: String, change: (FieldValue?) -> Unit) {
    val locale = currentUiLocale()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val multi = field.type == FieldType.ENUM_ARRAY
    val selected = (value as? FieldValue.EnumArr)?.values.orEmpty()
    Column {
        Text(title)
        OutlinedButton(
            onClick = { expanded = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = SpoolTagTheme.colors.accentText),
        ) {
            Text(if (value.isPresent()) field.display(value, locale) else "Choisir")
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
                            Text(field.enumText(key, locale))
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
    val locale = currentUiLocale()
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
                Text(value?.let { dateFormat(locale).format(Instant.ofEpochSecond(it.value)) } ?: "Choisir")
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
