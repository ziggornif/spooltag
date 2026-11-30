package io.github.ziggornif.spooltag.ui.draft

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.draft.DraftSection
import io.github.ziggornif.spooltag.draft.TagDraft
import io.github.ziggornif.spooltag.opt.spec.FieldDef
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.components.*
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import java.util.Locale

@Composable
fun DraftScreen(
    viewModel: DraftViewModel,
    onBack: () -> Unit,
    onEdit: (DraftSection) -> Unit,
    onWrite: (TagDraft) -> Unit,
) {
    val locale = currentUiLocale()
    val review by viewModel.review.collectAsState()
    val values = review.draft.current.values
    val deviations = remember(review.draft) { review.draft.deviations() }
    fun display(name: String, withUnit: Boolean = true): String? {
        val value = values[name]?.takeIf { it.isPresent() } ?: return null
        val field = viewModel.config.main.byName(name) ?: return null
        return (if (withUnit) field.displayWithUnit(value, locale) else field.display(value, locale)).takeIf(String::isNotBlank)
    }
    fun temperatureRange(min: String, max: String): String? {
        val bounds = listOfNotNull(display(min, withUnit = false), display(max, withUnit = false))
        return bounds.distinct().joinToString("–").takeIf(String::isNotEmpty)?.withUnit(fieldLabel(min).unit)
    }

    val weight = display("actual_netto_full_weight") ?: display("nominal_netto_full_weight")
    val packageWeight = display("nominal_netto_full_weight") ?: weight
    val drying = listOfNotNull(display("drying_temperature"), display("drying_time"))
    val nozzle = temperatureRange("min_print_temperature", "max_print_temperature")
    val bed = temperatureRange("min_bed_temperature", "max_bed_temperature")
    val primaryColor = (values["primary_color"] as? FieldValue.Rgba)?.toSwatchColor()
    val stats = listOfNotNull(
        nozzle?.let { "Buse" to it },
        bed?.let { "Plateau" to it },
        weight?.let { "Filament" to it },
        drying.takeIf { it.isNotEmpty() }?.let { "Séchage" to it.joinToString(" · ") },
    )

    Scaffold(
        topBar = { TopBar("Vérifier la bobine", onBack) },
        bottomBar = {
            DraftFooter {
                val size = review.size
                if (size != null) {
                    FillMeter(size, MAIN_REGION_SIZE)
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
                val subtitle = listOfNotNull(
                    display("brand_name"), display("material_type"), packageWeight,
                ).filter(String::isNotBlank).joinToString(" · ")
                Surface(shape = MaterialTheme.shapes.extraLarge) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SpoolSwatch(primaryColor, size = 64.dp)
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
                val parts = when (section) {
                    DraftSection.IDENTITE -> listOfNotNull(display("brand_name"), display("material_type"))
                    DraftSection.COULEURS -> listOfNotNull(
                        display("primary_color"),
                        display("transmission_distance", withUnit = false)?.let { "TD $it" },
                    )
                    DraftSection.TEMPERATURES -> listOfNotNull(
                        nozzle?.let { "Buse $it" },
                        bed?.let { "Plateau $it" },
                    )
                    DraftSection.PHYSIQUE -> listOfNotNull(
                        display("density", withUnit = false)?.let { "Densité $it" },
                        display("filament_diameter")?.let { "Ø $it" },
                    )
                    DraftSection.BOBINE -> listOfNotNull(
                        packageWeight,
                        display("empty_container_weight")?.let { "vide $it" },
                        display("container_outer_diameter")?.let { "Ø $it" },
                    )
                    DraftSection.SECHAGE -> drying
                    DraftSection.TAGS -> listOf(tagSummary(values["tags"], viewModel.config.main.byName("tags"), locale))
                    DraftSection.DATES -> listOfNotNull(
                        display("manufactured_date")?.let { "Fabriquée le $it" }
                            ?: display("expiration_date")?.let { "Expire le $it" },
                    )
                }
                SectionRow(
                    title = section.title,
                    summary = parts.joinToString(" · ").ifEmpty { "Non renseigné" },
                    modifiedCount = section.fields.count { it in deviations },
                    swatch = primaryColor.takeIf { section == DraftSection.COULEURS },
                ) { onEdit(section) }
            }
        }
    }
}

private fun tagSummary(value: FieldValue?, field: FieldDef?, locale: Locale): String {
    val tags = (value as? FieldValue.EnumArr)?.values.orEmpty()
    if (tags.isEmpty() || field == null) return "Aucune"
    val labels = tags.take(2).joinToString(" · ", transform = { field.enumText(it, locale) })
    val extra = tags.size - 2
    return if (extra > 0) "$labels +${formatNumber(extra, locale)}" else labels
}
