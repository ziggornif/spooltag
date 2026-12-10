package io.github.ziggornif.spooltag.ui.tag

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.draft.ConsumedWeightProblem
import io.github.ziggornif.spooltag.draft.consumedWeightProblem
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.components.DashedAddButton
import io.github.ziggornif.spooltag.ui.components.PillButton
import io.github.ziggornif.spooltag.ui.components.SegmentedTabs
import io.github.ziggornif.spooltag.ui.components.StatTile
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.draft.TimestampEditor
import io.github.ziggornif.spooltag.ui.draft.fieldName
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import io.github.ziggornif.spooltag.ui.draft.parseField
import io.github.ziggornif.spooltag.ui.draft.withUnit
import io.github.ziggornif.spooltag.ui.nfc.auxPatch
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import java.util.Locale

private enum class WeightMode(@StringRes val label: Int, @StringRes val field: Int) {
    WEIGH(R.string.tag_weigh_spool, R.string.tag_scale_weight),
    REMAINING(R.string.tag_remaining, R.string.tag_remaining_weight_input),
    CONSUMED(R.string.tag_consumed, R.string.tag_consumed_weight_input),
}

@Composable
internal fun AuxEditScreen(content: TagContent, spec: SpecConfig, onSave: (Section) -> Unit) {
    val locale = currentUiLocale()
    val record = checkNotNull(content.record)
    val original = checkNotNull(record.readAux()).section.values
    val main = record.readMain().section.values
    val total = totalWeight(main)?.takeIf { it.isFinite() && it >= 0 }
    val knownTare = weight(main["empty_container_weight"])?.takeIf { it.isFinite() && it > 0 }
    val brand = (main["brand_name"] as? FieldValue.Str)?.value.orEmpty()
    val originalConsumed = weight(original["consumed_weight"])
    var mode by remember(content) { mutableStateOf(WeightMode.WEIGH) }
    var weightInput by remember(content) { mutableStateOf<String?>(null) }
    var tareInput by remember(content) { mutableStateOf("") }
    var carriedConsumed by remember(content) { mutableStateOf(originalConsumed) }
    var edits by remember(content) { mutableStateOf(emptyMap<String, FieldValue>()) }
    var errors by remember(content) { mutableStateOf(emptySet<String>()) }
    var purchaseExpanded by remember(content) {
        mutableStateOf(listOf("purchase_time", "purchase_price", "purchase_currency").any { it in original })
    }

    val tare = knownTare ?: parseWeight(tareInput, locale)?.takeIf { it > 0 }
    val displayed = weightInput ?: when (mode) {
        WeightMode.WEIGH -> null
        WeightMode.REMAINING -> total?.minus(carriedConsumed ?: 0.0)
        WeightMode.CONSUMED -> carriedConsumed
    }?.let { formatNumber(it, locale) }.orEmpty()
    val activeInput = weightInput?.takeUnless { it.isBlank() && carriedConsumed == null }
    val input = activeInput?.let { parseWeight(it, locale) }
    val measuredRemaining = when (mode) {
        WeightMode.WEIGH -> if (tare != null && input != null) input - tare else null
        WeightMode.REMAINING -> input
        WeightMode.CONSUMED -> null
    }
    val consumed = when {
        activeInput == null -> carriedConsumed
        mode == WeightMode.CONSUMED -> input
        total != null && measuredRemaining != null -> total - measuredRemaining
        else -> null
    }
    val remaining = measuredRemaining ?: total?.minus(consumed ?: 0.0)
        ?.takeIf { consumed != null || activeInput == null }
    val tareError = mode == WeightMode.WEIGH && knownTare == null && tare == null &&
        (tareInput.isNotBlank() || !weightInput.isNullOrBlank())
    val consumedProblem = consumed?.let { consumedWeightProblem(it, total) }
    val weightError = when {
        activeInput != null && input == null || consumedProblem == ConsumedWeightProblem.NON_FINITE ->
            stringResource(R.string.tag_invalid_weight)
        mode != WeightMode.CONSUMED && remaining != null && remaining < 0 ->
            stringResource(R.string.tag_remaining_negative)
        mode != WeightMode.CONSUMED && remaining != null && total != null && remaining > total ->
            stringResource(R.string.tag_remaining_exceeds_total)
        consumedProblem == ConsumedWeightProblem.NEGATIVE -> stringResource(R.string.tag_consumed_negative)
        consumedProblem == ConsumedWeightProblem.ABOVE_FULL_WEIGHT ->
            stringResource(R.string.tag_consumed_exceeds_total)
        else -> null
    }

    fun change(name: String, value: FieldValue?, valid: Boolean) {
        errors = if (valid) errors - name else errors + name
        if (valid) edits = if (value == null) edits - name else edits + (name to value)
    }
    val weightEdit = if (consumed != null && consumed != originalConsumed) {
        mapOf("consumed_weight" to FieldValue.Num(consumed))
    } else emptyMap()
    val patch = auxPatch(original, edits + weightEdit)

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SegmentedTabs(WeightMode.entries.map { stringResource(it.label) }, mode.ordinal) { index ->
                if (index != mode.ordinal) {
                    if (weightError == null && !tareError) carriedConsumed = consumed
                    mode = WeightMode.entries[index]
                    weightInput = null
                }
            }
            if (total == null && mode != WeightMode.CONSUMED) {
                Text(stringResource(R.string.tag_total_unknown), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AuxTextField(stringResource(mode.field), displayed, weightError, KeyboardType.Decimal,
                enabled = total != null || mode == WeightMode.CONSUMED) { weightInput = it }
            if (mode == WeightMode.WEIGH) {
                if (knownTare != null) {
                    val tare = formatNumber(knownTare, locale).withUnit("g")
                    val label = if (brand.isBlank()) {
                        stringResource(R.string.tag_tare_read, tare)
                    } else {
                        stringResource(R.string.tag_tare_read_with_brand, brand, tare)
                    }
                    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val emptySpool = listOf(stringResource(R.string.tag_empty_spool), brand)
                        .filter { it.isNotBlank() }.joinToString(" ")
                    AuxTextField(stringResource(R.string.field_label_with_unit, emptySpool, "g"), tareInput,
                        stringResource(R.string.tag_tare_required).takeIf { tareError }, KeyboardType.Decimal) {
                        tareInput = it
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(stringResource(R.string.tag_remaining), grams(remaining, locale), Modifier.weight(1f))
                StatTile(stringResource(R.string.tag_consumed), grams(consumed ?: 0.0.takeIf { activeInput == null }, locale), Modifier.weight(1f))
            }

            for (name in if (purchaseExpanded) listOf("storage_location", "purchase_price", "purchase_currency")
                else listOf("storage_location")) {
                val field = checkNotNull(spec.aux.byName(name))
                val initial = original[name]
                var text by remember(content) {
                    mutableStateOf(when (initial) {
                        is FieldValue.Str -> initial.value
                        else -> weight(initial)?.let { formatNumber(it, locale) }.orEmpty()
                    })
                }
                val message = when (name) {
                    "storage_location" -> pluralStringResource(R.plurals.tag_location_limit_count, 8, formatNumber(8, locale))
                    "purchase_currency" -> stringResource(R.string.tag_invalid_currency)
                    else -> stringResource(R.string.tag_invalid_price)
                }
                AuxTextField(if (name == "storage_location") stringResource(R.string.tag_optional_location) else fieldName(name),
                    text, message.takeIf { name in errors },
                    if (field.type == FieldType.NUMBER) KeyboardType.Decimal else KeyboardType.Text,
                    counter = if (name == "storage_location") pluralStringResource(
                        R.plurals.tag_location_counter, text.encodeToByteArray().size,
                        formatNumber(text.encodeToByteArray().size, locale), formatNumber(8, locale),
                    ) else null,
                ) { newText ->
                    text = newText
                    when (name) {
                        "storage_location" -> change(name, FieldValue.Str(text), text.encodeToByteArray().size <= 8)
                        "purchase_currency" -> change(name, FieldValue.Str(text.uppercase()),
                            text.isEmpty() || text.matches(Regex("[A-Za-z]{3}")))
                        else -> {
                            val price = parseField(field.type, text, locale)
                            change(name, price, text.isBlank() && initial == null || (weight(price) ?: -1.0) >= 0)
                        }
                    }
                }
            }

            if (!purchaseExpanded) {
                DashedAddButton(stringResource(R.string.tag_add_purchase)) { purchaseExpanded = true }
            } else TimestampEditor(
                (edits["purchase_time"] ?: original["purchase_time"]) as? FieldValue.Timestamp,
                fieldName("purchase_time"),
                clearable = false,
            ) { value ->
                if (value != null) change("purchase_time", value, true)
            }
        }
        Surface {
            PillButton(
                stringResource(R.string.tag_write),
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                enabled = patch.values.isNotEmpty() && errors.isEmpty() && weightError == null && !tareError,
            ) { onSave(patch) }
        }
    }
}

private fun parseWeight(text: String, locale: Locale): Double? =
    weight(parseField(FieldType.NUMBER, text, locale))

private fun grams(value: Double?, locale: Locale): String = value?.let { formatNumber(it, locale).withUnit("g") } ?: "—"

@Composable
private fun AuxTextField(
    title: String,
    text: String,
    error: String?,
    keyboard: KeyboardType,
    counter: String? = null,
    enabled: Boolean = true,
    edit: (String) -> Unit,
) {
    val accent = SpoolTagTheme.colors.accentText
    val fieldColor = MaterialTheme.colorScheme.surfaceVariant
    OutlinedTextField(
        value = text,
        onValueChange = edit,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(title) },
        singleLine = true,
        enabled = enabled,
        isError = error != null,
        supportingText = if (error != null || counter != null) {
            {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(error.orEmpty(), Modifier.weight(1f))
                    if (counter != null) Text(counter)
                }
            }
        } else null,
        shape = MaterialTheme.shapes.small,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = fieldColor,
            unfocusedContainerColor = fieldColor,
            focusedLabelColor = accent,
            focusedBorderColor = accent,
            cursorColor = accent,
        ),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
    )
}
