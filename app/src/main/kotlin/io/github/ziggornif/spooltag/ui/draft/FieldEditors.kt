package io.github.ziggornif.spooltag.ui.draft

import android.content.res.Resources
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.draft.EXPIRATION_DATE
import io.github.ziggornif.spooltag.draft.MANUFACTURED_DATE
import io.github.ziggornif.spooltag.draft.PRIMARY_COLOR_LAB
import io.github.ziggornif.spooltag.draft.draftFieldBounds
import io.github.ziggornif.spooltag.draft.labChromaticBounds
import io.github.ziggornif.spooltag.draft.labLightnessBounds
import io.github.ziggornif.spooltag.draft.textByteLimit
import io.github.ziggornif.spooltag.draft.utcDay
import io.github.ziggornif.spooltag.draft.utf8Length
import io.github.ziggornif.spooltag.opt.spec.FieldDef
import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.components.SpoolSwatch
import io.github.ziggornif.spooltag.ui.components.toSwatchColor
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.draftTemplateLabel
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val rgba = Regex("#?(?:[a-fA-F0-9]{6}|[a-fA-F0-9]{8})")
private val englishGroupedNumber = Regex("""[+-]?[0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]*)?(?:[eE][+-]?[0-9]+)?""")

internal fun filterRgbaInput(text: String): String =
    (if (text.startsWith('#')) "#" else "") +
        text.asSequence().filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
            .take(8).joinToString("")

private fun acceptsMeasurementInput(
    previous: String,
    proposed: String,
    limit: Int,
    decimal: Boolean,
    decimalSeparator: Char,
): Boolean {
    fun integerDigits(text: String): Int {
        val integer = if (decimal) text.substringBefore(decimalSeparator).substringBefore('.')
            .substringBefore('e').substringBefore('E') else text
        return integer.count(Char::isDigit)
    }

    val digits = integerDigits(proposed)
    // Keep existing values editable, including tags with longer numbers.
    return digits <= limit || digits <= integerDigits(previous)
}

private val labDigitLimits = listOf(labLightnessBounds, labChromaticBounds, labChromaticBounds)
    .map { it.endInclusive.toInt().toString().length }

internal fun dateFormat(locale: Locale, zone: ZoneId = ZoneOffset.UTC): DateTimeFormatter {
    val formatter = if (locale.language == "fr") DateTimeFormatter.ofPattern("dd/MM/uuuu", locale)
    else DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    return formatter.withZone(zone)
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
            ?.hexToByteArray()?.toDraftRgba()
        FieldType.COLOR_LAB -> {
            val parts = text.split(';').mapNotNull(::number)
            if (parts.size == 3 && text.count { it == ';' } == 2) {
                FieldValue.Lab(parts[0], parts[1], parts[2])
            } else null
        }
        else -> null
    }
}

internal fun FieldDef.display(value: FieldValue?, locale: Locale, resources: Resources): String = when (value) {
    null -> "—"
    is FieldValue.Str -> value.value
    is FieldValue.IntV -> if (name == "gtin") value.value.toString() else formatNumber(value.value, locale)
    is FieldValue.Num -> formatNumber(value.value, locale)
    is FieldValue.Bool -> resources.getString(if (value.value) R.string.common_yes else R.string.common_no)
    is FieldValue.EnumV -> enumText(value.value, locale, resources)
    is FieldValue.EnumArr -> value.values.joinToString(", ", transform = { enumText(it, locale, resources) })
    is FieldValue.Timestamp -> dateFormat(locale).format(Instant.ofEpochSecond(value.value))
    is FieldValue.Rgba -> value.displayHex()
    is FieldValue.Lab -> "${formatNumber(value.l, locale)} ; ${formatNumber(value.a, locale)} ; ${formatNumber(value.b, locale)}"
    is FieldValue.UuidV -> value.value.toString()
}

@Composable
internal fun FieldEditor(field: FieldDef, review: DraftReview, viewModel: DraftViewModel, shortTitle: String?) {
    val locale = currentUiLocale()
    val resources = LocalResources.current
    val name = field.name
    val value = review.draft.current.values[name]
    val unit = fieldUnit(name)
    val nameLabel = fieldName(name)
    val title = shortTitle ?: unit?.let { stringResource(R.string.field_label_with_unit, nameLabel, it) } ?: nameLabel
    if (name == "country_of_origin") {
        CountryEditor(value as? FieldValue.Str, title) { viewModel.set(name, it) }
        review.fieldErrors[name]?.let { DraftError(it.asString()) }
        return
    }
    when (field.type) {
        FieldType.ENUM, FieldType.ENUM_ARRAY -> EnumEditor(field, value, title) { viewModel.set(name, it) }
        FieldType.TIMESTAMP -> {
            val fieldError = review.fieldErrors[name]?.asString()
            val relationError = review.issues.firstOrNull { name in it.fields }?.message?.asString()
            TimestampEditor(
                value as? FieldValue.Timestamp,
                title,
                earliest = if (name == EXPIRATION_DATE) review.draft.utcDay(MANUFACTURED_DATE) else null,
                latest = if (name == MANUFACTURED_DATE) LocalDate.now(ZoneId.systemDefault()) else null,
                errorMessage = fieldError ?: relationError,
            ) { viewModel.set(name, it) }
            fieldError?.let { DraftError(it) }
        }
        else -> {
            val error = review.fieldErrors[name]
            val text = review.inputs[name] ?: resources.draftTemplateLabel(review.draft, name)
                ?: value?.let { field.display(it, locale, resources) }.orEmpty()
            val colors = MaterialTheme.colorScheme
            val accent = SpoolTagTheme.colors.accentText
            val digitLimit = draftFieldBounds[name]?.endInclusive?.toInt()?.toString()?.length
            val byteLimit = field.textByteLimit
            var pickerOpen by rememberSaveable { mutableStateOf(false) }
            OutlinedTextField(
                value = text,
                onValueChange = { proposed ->
                    val decimalSeparator = if (locale.language == "fr") ',' else '.'
                    val accepted = when {
                        name == PRIMARY_COLOR_LAB -> {
                            val before = text.split(';')
                            proposed.split(';').take(labDigitLimits.size).withIndex().all { (index, part) ->
                                acceptsMeasurementInput(
                                    before.getOrElse(index) { "" }, part, labDigitLimits[index], true, decimalSeparator,
                                )
                            }
                        }
                        digitLimit != null -> acceptsMeasurementInput(
                            text, proposed, digitLimit, field.type == FieldType.NUMBER, decimalSeparator,
                        )
                        else -> true
                    }
                    if (accepted) viewModel.editText(name, proposed, locale)
                },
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
                    byteLimit != null -> ({
                        Column {
                            if (error != null) Text(error.asString())
                            Text(stringResource(R.string.field_byte_counter, text.utf8Length(), byteLimit))
                        }
                    })
                    error != null -> ({ Text(error.asString()) })
                    field.type == FieldType.COLOR_LAB -> ({ Text(stringResource(R.string.field_lab_hint)) })
                    else -> null
                },
                leadingIcon = if (field.type == FieldType.COLOR_RGBA) ({
                    val swatch = (parseField(field.type, text, locale) as? FieldValue.Rgba)?.toSwatchColor()
                    val pickLabel = stringResource(R.string.color_pick, nameLabel)
                    IconButton(
                        onClick = { pickerOpen = true },
                        modifier = Modifier.semantics { contentDescription = pickLabel },
                    ) {
                        SpoolSwatch(swatch, size = 24.dp)
                    }
                }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = when (field.type) {
                    FieldType.INT -> KeyboardType.Number
                    FieldType.NUMBER -> KeyboardType.Decimal
                    else -> KeyboardType.Text
                }),
            )
            if (pickerOpen) {
                ColorPickerDialog(
                    title = nameLabel,
                    initial = value as? FieldValue.Rgba,
                    onDismiss = { pickerOpen = false },
                    onChange = {
                        viewModel.set(name, it)
                        pickerOpen = false
                    },
                )
            }
        }
    }
}

@Composable
private fun EnumEditor(field: FieldDef, value: FieldValue?, title: String, change: (FieldValue?) -> Unit) {
    val locale = currentUiLocale()
    val resources = LocalResources.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val multi = field.type == FieldType.ENUM_ARRAY
    val selected = (value as? FieldValue.EnumArr)?.values.orEmpty()
    Column {
        Text(title)
        OutlinedButton(
            onClick = { expanded = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = SpoolTagTheme.colors.accentText),
        ) {
            Text(if (value.isPresent()) field.display(value, locale, resources) else stringResource(R.string.common_choose))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.common_clear)) }, onClick = {
                change(null)
                expanded = false
            })
            field.enumItems.orEmpty().forEach { (key, _) ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (multi) Checkbox(checked = key in selected, onCheckedChange = null)
                            Text(field.enumText(key, locale, resources))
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
    earliest: LocalDate? = null,
    latest: LocalDate? = null,
    errorMessage: String? = null,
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
                modifier = Modifier.semantics { errorMessage?.let { error(it) } },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (errorMessage != null) MaterialTheme.colorScheme.error else accent,
                ),
            ) {
                Text(value?.let { dateFormat(locale).format(Instant.ofEpochSecond(it.value)) }
                    ?: stringResource(R.string.common_choose))
            }
            if (value != null && clearable) {
                TextButton(onClick = { change(null) }, colors = textButtonColors) { Text(stringResource(R.string.common_clear)) }
            }
        }
    }
    if (expanded) {
        val selectableDates = remember(earliest, latest) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val day = utcTimeMillis.pickerDay()
                    return (earliest == null || day >= earliest) && (latest == null || day <= latest)
                }

                override fun isSelectableYear(year: Int): Boolean =
                    (earliest == null || year >= earliest.year) && (latest == null || year <= latest.year)
            }
        }
        val currentDay = value?.utcDay()?.takeIf { it.year in DatePickerDefaults.YearRange }
        val currentMillis = currentDay?.pickerMillis()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = currentMillis?.takeIf(selectableDates::isSelectableDate),
            initialDisplayedMonthMillis = currentMillis ?: (latest ?: LocalDate.now(ZoneOffset.UTC)).let { today ->
                if (earliest != null) maxOf(earliest, today) else today
            }
                .takeIf { it.year in DatePickerDefaults.YearRange }?.pickerMillis(),
            selectableDates = selectableDates,
        )
        val selected = state.selectedDateMillis?.takeIf(selectableDates::isSelectableDate)
        DatePickerDialog(
            onDismissRequest = { expanded = false },
            confirmButton = {
                TextButton(
                    enabled = selected != null,
                    colors = textButtonColors,
                    onClick = {
                        selected?.let { change(FieldValue.Timestamp(it / 1000)) }
                        expanded = false
                    },
                ) { Text(stringResource(R.string.common_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { expanded = false }, colors = textButtonColors) { Text(stringResource(R.string.common_cancel)) }
            },
        ) { DatePicker(state) }
    }
}

// Material's picker represents a calendar day as UTC midnight, independent of the phone's zone.
private fun LocalDate.pickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.pickerDay(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
