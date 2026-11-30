package io.github.ziggornif.spooltag.ui.tag

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.nfc.Protection
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.opt.spec.FieldSet
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.components.PillButton
import io.github.ziggornif.spooltag.ui.components.ProgressBar
import io.github.ziggornif.spooltag.ui.components.SpoolSwatch
import io.github.ziggornif.spooltag.ui.components.StatTile
import io.github.ziggornif.spooltag.ui.components.toSwatchColor
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.draft.displayWithUnit
import io.github.ziggornif.spooltag.ui.draft.fieldName
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import io.github.ziggornif.spooltag.ui.draft.isPresent
import io.github.ziggornif.spooltag.ui.draft.withUnit
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToLong

@Composable
internal fun TagDetailsScreen(content: TagContent, spec: SpecConfig, onAux: () -> Unit, onReuse: () -> Unit) {
    val locale = currentUiLocale()
    val resources = LocalResources.current
    val record = checkNotNull(content.record)
    val main = record.readMain()
    val aux = record.readAux()
    val values = main.section.values
    val total = totalWeight(values)
    val remaining = total?.takeUnless { main.corrupt || aux?.corrupt == true }
        ?.minus(weight(aux?.section?.values?.get("consumed_weight")) ?: 0.0)
    val unknown = main.section.unknown.size + (aux?.section?.unknown?.size ?: 0)
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TagCard {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                TagSwatch(values["primary_color"], 64, Modifier.testTag("tag-primary-swatch"))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text((values["material_name"] as? FieldValue.Str)?.value.orEmpty()
                        .ifBlank { stringResource(R.string.tag_scanned_spool) }, style = MaterialTheme.typography.headlineLarge)
                    val identity = listOfNotNull(
                        (values["brand_name"] as? FieldValue.Str)?.value,
                        values["material_type"]?.let { spec.main.byName("material_type")?.displayWithUnit(it, locale, resources) },
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    if (identity.isNotEmpty()) Text(identity, color = colors.onSurfaceVariant)
                }
            }
            Surface(shape = CircleShape, color = colors.surfaceVariant) {
                Text(protectionBadge(content.protection), Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium, color = SpoolTagTheme.colors.accentText)
            }
        }

        TagCard {
            if (remaining != null) {
                Text(formatNumber(remaining, locale).withUnit("g"), style = MaterialTheme.typography.displaySmall)
                Text(stringResource(R.string.tag_remaining_of, formatNumber(total, locale).withUnit("g")), color = colors.onSurfaceVariant)
                if (total > 0) {
                    ProgressBar(progress = { (remaining / total).toFloat().coerceIn(0f, 1f) })
                }
                estimatedMeters(values, remaining)?.let {
                    Text(stringResource(R.string.tag_estimated_length, formatNumber(it, locale).withUnit("m")), color = colors.onSurfaceVariant)
                }
            }
            if (main.corrupt) Text(stringResource(R.string.tag_material_unreadable))
            if (aux == null) Text(stringResource(R.string.tag_no_tracking))
            if (aux?.corrupt == true) Text(stringResource(R.string.tag_tracking_unreadable))
            PillButton(stringResource(R.string.tag_update_weight), Modifier.fillMaxWidth(), aux != null && !aux.corrupt, onAux)
        }

        val stats = listOfNotNull(
            temperatureRange(values, "print", locale)?.let { stringResource(R.string.field_nozzle) to it },
            temperatureRange(values, "bed", locale)?.let { stringResource(R.string.field_bed) to it },
            values["manufactured_date"]?.let { value ->
                spec.main.byName("manufactured_date")?.let { stringResource(R.string.tag_manufactured_on) to it.displayWithUnit(value, locale, resources) }
            },
            values["density"]?.let { value ->
                spec.main.byName("density")?.let { fieldName("density") to it.displayWithUnit(value, locale, resources) }
            },
        )
        for (pair in stats.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((label, value) in pair) StatTile(label, value, Modifier.weight(1f))
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        when (content.protection) {
            Protection.IRREVERSIBLE -> Text(stringResource(R.string.error_irreversible), color = colors.onSurfaceVariant)
            Protection.UNKNOWN -> Text(stringResource(R.string.scan_unknown_protection), color = colors.onSurfaceVariant)
            else -> TagAction(stringResource(R.string.tag_reuse), onReuse)
        }
        TagAction(stringResource(R.string.tag_all_data), { expanded = !expanded }, expanded)
        if (expanded) {
            TagCard {
                Text(stringResource(R.string.tag_material), style = MaterialTheme.typography.titleMedium)
                TagFields(values, spec.main)
                if (aux != null && !aux.corrupt) {
                    Text(stringResource(R.string.tag_tracking), style = MaterialTheme.typography.titleMedium)
                    if (aux.section.values.values.none { it.isPresent() } && aux.section.unknown.isEmpty()) {
                        Text(stringResource(R.string.tag_no_tracking_data))
                    } else {
                        TagFields(aux.section.values, spec.aux)
                    }
                }
                Text(pluralStringResource(R.plurals.tag_unknown_fields, unknown, formatNumber(unknown, locale)),
                    color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TagCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun TagAction(title: String, onClick: () -> Unit, expanded: Boolean? = null) {
    val description = stringResource(if (expanded == true) R.string.tag_expanded else R.string.tag_collapsed)
    val modifier = if (expanded == null) Modifier else Modifier.semantics {
        stateDescription = description
    }
    Surface(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TagActionIcon(reuse = expanded == null)
            Text(
                title,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when (expanded) {
                    true -> "⌃"
                    false -> "⌄"
                    null -> "›"
                },
                modifier = Modifier.clearAndSetSemantics {},
                color = SpoolTagTheme.colors.accentText,
            )
        }
    }
}

@Composable
private fun TagActionIcon(reuse: Boolean) {
    val color = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(20.dp)) {
        val unit = size.width / 24
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(color, Offset(x1 * unit, y1 * unit), Offset(x2 * unit, y2 * unit), 2 * unit, StrokeCap.Round)
        }
        if (reuse) {
            fun arrow() {
                drawArc(
                    color, 194f, 152f, useCenter = false,
                    topLeft = Offset(4 * unit, 4 * unit),
                    size = Size(16 * unit, 16 * unit),
                    style = Stroke(2 * unit, cap = StrokeCap.Round),
                )
                line(20f, 10f, 20f, 5f)
                line(20f, 10f, 15f, 10f)
            }
            arrow()
            rotate(180f) { arrow() }
        } else {
            for (y in listOf(6f, 12f, 18f)) {
                drawCircle(color, unit, Offset(4 * unit, y * unit))
                line(9f, y, 20f, y)
            }
        }
    }
}

@Composable
private fun TagFields(values: Map<String, FieldValue>, fields: FieldSet) {
    val locale = currentUiLocale()
    val resources = LocalResources.current
    for ((name, value) in values) {
        if (!value.isPresent()) continue
        val field = fields.byName(name) ?: continue
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (value is FieldValue.Rgba) TagSwatch(value, 24)
            Text(stringResource(R.string.field_value_row, fieldName(name), field.displayWithUnit(value, locale, resources)))
        }
    }
}

@Composable
private fun TagSwatch(value: FieldValue?, size: Int, modifier: Modifier = Modifier) {
    val color = (value as? FieldValue.Rgba)?.toSwatchColor()
    SpoolSwatch(color, size.dp, modifier)
}

@Composable
private fun protectionBadge(protection: Protection): String = when (protection) {
    Protection.NONE -> stringResource(R.string.tag_reusable)
    Protection.PROTECT_PAGE_UNLOCKABLE -> stringResource(R.string.tag_password_protected)
    Protection.IRREVERSIBLE -> stringResource(R.string.tag_locked)
    Protection.UNKNOWN -> stringResource(R.string.tag_unknown_protection)
}

private fun temperatureRange(main: Map<String, FieldValue>, kind: String, locale: Locale): String? =
    listOfNotNull(weight(main["min_${kind}_temperature"]), weight(main["max_${kind}_temperature"]))
        .distinct().joinToString("–", transform = { formatNumber(it, locale) }).takeIf { it.isNotEmpty() }?.let { it.withUnit("°C") }

internal fun estimatedMeters(main: Map<String, FieldValue>, remaining: Double): Long? {
    if (!remaining.isFinite() || remaining < 0) return null
    val length = weight(main["actual_full_length"])?.takeIf { it > 0 }
    val actualWeight = weight(main["actual_netto_full_weight"])?.takeIf { it > 0 }
    val meters = if (length != null && actualWeight != null) {
        remaining * length / actualWeight / 1000
    } else {
        val density = weight(main["density"])?.takeIf { it > 0 } ?: return null
        // OpenPrintTag specifies 1.75 mm when filament diameter is absent.
        val diameter = (weight(main["filament_diameter"]) ?: 1.75).takeIf { it > 0 } ?: return null
        val radius = diameter / 2
        remaining / (density * PI * radius * radius)
    }
    return meters.takeIf { it.isFinite() }?.roundToLong()
}

internal fun totalWeight(main: Map<String, FieldValue>): Double? =
    weight(main["actual_netto_full_weight"]) ?: weight(main["nominal_netto_full_weight"])

internal fun weight(value: FieldValue?): Double? = when (value) {
    is FieldValue.Num -> value.value
    is FieldValue.IntV -> value.value.toDouble()
    else -> null
}
