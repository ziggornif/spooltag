package io.github.ziggornif.spooltag.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.data.MaterialRow
import io.github.ziggornif.spooltag.data.PackageRow
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.components.ProgressBar
import io.github.ziggornif.spooltag.ui.components.SpoolSwatch
import io.github.ziggornif.spooltag.ui.components.TopBar
import io.github.ziggornif.spooltag.ui.components.swatchColorFromHex
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.draft.enumText
import io.github.ziggornif.spooltag.ui.draft.fieldLabel
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import io.github.ziggornif.spooltag.ui.draft.withUnit
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import java.util.Locale
import org.json.JSONObject

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    openDraft: (String, String?) -> Unit,
) {
    val locale = currentUiLocale()
    val state by viewModel.state.collectAsState()
    BackHandler(enabled = state.manual) { viewModel.manualEntry(false) }
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxSize().imePadding()) {
        TopBar(
            title = if (state.manual) "Saisie manuelle" else "Bibliothèque",
            onBack = { if (state.manual) viewModel.manualEntry(false) else onBack() },
        )
        Column(
            Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::search,
                label = {
                    Text(if (state.manual) "Rechercher un modèle générique" else "Rechercher une marque ou un matériau")
                },
                trailingIcon = if (state.query.isEmpty()) null else {
                    {
                        IconButton(
                            onClick = { viewModel.search("") },
                            modifier = Modifier.semantics { contentDescription = "Effacer la recherche" },
                        ) { Text("×", style = MaterialTheme.typography.headlineMedium) }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surfaceVariant,
                    unfocusedContainerColor = colors.surfaceVariant,
                    focusedLabelColor = SpoolTagTheme.colors.accentText,
                ),
            )
            if (!state.manual) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        BrandChip("Toutes les marques", state.brandSlug == null) { viewModel.filter(null) }
                    }
                    items(state.brands, key = { it.slug }) { brand ->
                        val selected = state.brandSlug == brand.slug
                        BrandChip(brand.name, selected) { viewModel.filter(if (selected) null else brand.slug) }
                    }
                }
            }
            state.error?.let { Text(it, color = colors.error) }
            if (state.loading) {
                ProgressBar()
                Spacer(Modifier.weight(1f))
            } else {
                val count = state.materials.size
                val countLabel = when {
                    state.showsStartingTemplates -> "Tape une marque, un matériau ou une couleur"
                    state.hasMoreResults -> "${formatNumber(count, locale)}+ résultats"
                    count == 1 -> "1 résultat"
                    else -> "${formatNumber(count, locale)} résultats"
                }
                Text(countLabel, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                LazyColumn(
                    modifier = Modifier.testTag("library-results").weight(1f),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (count == 0 && state.error == null) {
                        item { Text("Aucun matériau trouvé", color = colors.onSurfaceVariant) }
                    }
                    items(state.materials, key = { it.slug }) { material ->
                        ResultCard(material, state.summaries[material.slug]?.display(locale).orEmpty()) {
                            viewModel.select(material, openDraft)
                        }
                    }
                    if (!state.manual) {
                        item {
                            GenericCard(
                                showQuickTypes = !state.showsStartingTemplates,
                                onType = { viewModel.selectGeneric(it, openDraft) },
                                onOther = { viewModel.manualEntry(true) },
                            )
                        }
                    }
                }
            }
        }
    }
    state.packageChoice?.let { choice ->
        PackageSheet(choice, onDismiss = viewModel::dismissPackages) { pkg ->
            viewModel.dismissPackages()
            openDraft(choice.material.slug, pkg.slug)
        }
    }
}

@Composable
private fun BrandChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) colors.primary else colors.surfaceVariant,
        contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        border = if (selected) null else BorderStroke(1.dp, colors.outline),
    ) {
        Row(
            Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selected) Text("✓", modifier = Modifier.clearAndSetSemantics {})
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ResultCard(material: MaterialRow, summary: String, onClick: () -> Unit) {
    val locale = currentUiLocale()
    val colors = MaterialTheme.colorScheme
    val swatch = remember(material.primaryColor) { swatchColorFromHex(material.primaryColor) }
    val type = remember(material.type, material.abbreviation, locale) {
        val field = SpecConfig.bundled().main.byName("material_type")
        val abbreviation = material.type ?: material.abbreviation
        field?.enumItems?.entries?.firstOrNull { it.value == abbreviation }?.let { field.enumText(it.key, locale) }
    }
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpoolSwatch(swatch, size = 40.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(material.displayName, style = MaterialTheme.typography.titleSmall)
                if (summary.isNotBlank()) {
                    Text(summary, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            type?.let {
                Surface(shape = CircleShape, color = colors.surfaceVariant, contentColor = colors.onSurfaceVariant) {
                    Text(it, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenericCard(showQuickTypes: Boolean, onType: (String) -> Unit, onOther: () -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    Column(
        Modifier.fillMaxWidth().drawBehind {
            val line = 1.dp.toPx()
            drawRoundRect(
                color = outline,
                topLeft = Offset(line / 2, line / 2),
                size = Size(size.width - line, size.height - line),
                cornerRadius = CornerRadius(20.dp.toPx()),
                style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
            )
        }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Pas dans la liste ?", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (showQuickTypes) genericTypes.forEach { type -> GenericChip(type) { onType(type) } }
            GenericChip("Autre…", onOther)
        }
    }
}

@Composable
private fun GenericChip(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = SpoolTagTheme.colors.accentText,
    ) {
        Box(
            Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PackageSheet(choice: PackageChoice, onDismiss: () -> Unit, onSelect: (PackageRow) -> Unit) {
    val locale = currentUiLocale()
    val options = remember(choice, locale) { packageOptions(choice, locale) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Text(
            "Quel conditionnement ?",
            modifier = Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(16.dp)) {
            items(options, key = { it.pkg.slug }) { option ->
                TextButton(
                    onClick = { onSelect(option.pkg) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = SpoolTagTheme.colors.accentText),
                ) { Text(option.label) }
            }
        }
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.align(Alignment.End).padding(horizontal = 16.dp).heightIn(min = 48.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = SpoolTagTheme.colors.accentText),
        ) { Text("Annuler") }
    }
}

internal data class PackageOption(
    val pkg: PackageRow,
    val label: String,
    val weight: Double?,
    val emptyWeight: Double?,
)

internal fun packageOptions(choice: PackageChoice, locale: Locale): List<PackageOption> {
    val materialFields = JSONObject(choice.material.fieldsJson)
    fun measurement(name: String, value: Double?): String? =
        value?.let { formatNumber(it, locale).withUnit(fieldLabel(name).unit) }
    return choice.packages.map { pkg ->
        val fields = JSONObject(pkg.fieldsJson)
        val weight = fields.number("nominal_netto_full_weight")
        val emptyWeight = fields.number("empty_container_weight")
        val diameter = fields.number("filament_diameter") ?: materialFields.number("filament_diameter")
        val label = listOfNotNull(
            measurement("nominal_netto_full_weight", weight),
            measurement("filament_diameter", diameter),
            measurement("container_outer_diameter", fields.number("container_outer_diameter"))?.let { "Bobine Ø $it" },
            measurement("empty_container_weight", emptyWeight)?.let { "vide $it" },
        ).joinToString(" · ").ifEmpty { "Conditionnement non renseigné" }
        PackageOption(pkg, label, weight, emptyWeight)
    }.sortedWith(
        compareBy<PackageOption, Double?>(nullsLast()) { it.weight }
            .thenByDescending { it.emptyWeight },
    ).distinctBy { it.label }
}
