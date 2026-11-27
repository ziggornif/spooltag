package io.github.ziggornif.spooltag.ui.draft

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.draft.DraftSection
import io.github.ziggornif.spooltag.draft.TagDraft
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.components.*
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme

@Composable
fun DraftScreen(
    viewModel: DraftViewModel,
    onBack: () -> Unit,
    onEdit: (DraftSection) -> Unit,
    onWrite: (TagDraft) -> Unit,
) {
    val review by viewModel.review.collectAsState()
    val values = review.draft.current.values
    val deviations = remember(review.draft) { review.draft.deviations() }
    fun display(name: String, withUnit: Boolean = true): String? {
        val value = values[name]?.takeIf { it.isPresent() } ?: return null
        val field = viewModel.config.main.byName(name) ?: return null
        return if (withUnit) field.displayWithUnit(value) else field.display(value)
    }
    fun temperatureRange(min: String, max: String): String? {
        val low = display(min, withUnit = false) ?: return null
        val high = display(max, withUnit = false) ?: return null
        return "$low–$high ${fieldLabel(min).unit}"
    }

    val weight = display("actual_netto_full_weight") ?: display("nominal_netto_full_weight")
    val packageWeight = display("nominal_netto_full_weight") ?: weight
    val drying = display("drying_temperature")?.let { temp ->
        display("drying_time")?.let { time -> "$temp · $time" }
    }
    val stats = listOfNotNull(
        temperatureRange("min_print_temperature", "max_print_temperature")?.let { "Buse" to it },
        temperatureRange("min_bed_temperature", "max_bed_temperature")?.let { "Plateau" to it },
        weight?.let { "Filament" to it },
        drying?.let { "Séchage" to it },
    )

    Scaffold(
        topBar = { TopBar("Vérifier la bobine", onBack) },
        bottomBar = {
            DraftFooter {
                val size = review.size
                if (size != null) {
                    FillMeter(size, MAIN_REGION_SIZE)
                } else {
                    Text("— / $MAIN_REGION_SIZE o", style = MaterialTheme.typography.bodySmall)
                }
                review.firstWriteProblem?.let { DraftError(it) }
                PillButton("Écrire sur un tag", Modifier.fillMaxWidth(), enabled = review.canWrite) {
                    viewModel.review.value.takeIf { it.canWrite }?.let { onWrite(it.draft) }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val color = (values["primary_color"] as? FieldValue.Rgba)?.let(::draftSwatchColor)
                val subtitle = listOfNotNull(
                    display("brand_name"), display("material_type"), packageWeight,
                ).filter(String::isNotBlank).joinToString(" · ")
                Surface(shape = MaterialTheme.shapes.extraLarge) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SpoolSwatch(color, size = 64.dp, transparent = color != null && color.alpha < 1f)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                display("material_name")?.takeIf(String::isNotBlank) ?: "Bobine",
                                style = MaterialTheme.typography.headlineLarge,
                            )
                            if (subtitle.isNotEmpty()) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                if (viewModel.manual) "Saisie manuelle" else "Rempli depuis la base OpenPrintTag",
                                color = SpoolTagTheme.colors.accentText,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            items(stats.chunked(2)) { tiles ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for ((label, value) in tiles) StatTile(label, value, Modifier.weight(1f))
                    if (tiles.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            items(DraftSection.entries, key = { it.name }) { section ->
                val summary = section.fields.mapNotNull { field ->
                    display(field)?.let { "${fieldLabel(field).name} : $it" }
                }.take(3).joinToString(" · ")
                val count = section.fields.count { it in deviations }
                if (count == 0) {
                    SectionRow(section.title, summary, modifiedCount = 0) { onEdit(section) }
                } else {
                    ModifiedSectionRow(section.title, summary, count) { onEdit(section) }
                }
            }
        }
    }
}

// The shared SectionRow uses its own count copy. Draft reviews also need a dot.
@Composable
private fun ModifiedSectionRow(title: String, summary: String, count: Int, onClick: () -> Unit) {
    val accent = SpoolTagTheme.colors.accentText
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (summary.isNotBlank()) Text(summary, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).background(accent, CircleShape))
                    Text(
                        if (count == 1) "1 valeur modifiée" else "$count valeurs modifiées",
                        color = accent,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Text("Modifier", color = accent, style = MaterialTheme.typography.labelLarge)
        }
    }
}
