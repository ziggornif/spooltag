package io.github.ziggornif.spooltag.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.data.MaterialRow
import io.github.ziggornif.spooltag.data.PackageRow
import io.github.ziggornif.spooltag.ui.ColorSwatch
import io.github.ziggornif.spooltag.ui.draft.fieldLabel
import org.json.JSONObject

@Composable
fun LibraryScreen(viewModel: LibraryViewModel, openDraft: (String, String?) -> Unit) {
    val state by viewModel.state.collectAsState()
    BackHandler(enabled = state.manual) { viewModel.manualEntry(false) }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        TextButton(onClick = { viewModel.manualEntry(!state.manual) }) {
            Text(if (state.manual) "Retour à la bibliothèque" else "Saisie manuelle")
        }
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::search,
            label = { Text(if (state.manual) "Rechercher un modèle générique" else "Rechercher une marque ou un matériau") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!state.manual) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = state.brandSlug == null,
                        onClick = { viewModel.filter(null) },
                        label = { Text("Toutes les marques") },
                    )
                }
                items(state.brands, key = { it.slug }) { brand ->
                    FilterChip(
                        selected = state.brandSlug == brand.slug,
                        onClick = {
                            viewModel.filter(if (state.brandSlug == brand.slug) null else brand.slug)
                        },
                        label = { Text(brand.name) },
                    )
                }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        when {
            state.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            state.materials.isEmpty() && state.error == null -> Text("Aucun matériau trouvé")
            else -> LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(state.materials, key = { it.slug }) { material ->
                    ListItem(
                        supportingContent = {
                            Text(listOfNotNull(state.brandNames[material.brandSlug], material.type).joinToString(" · "))
                        },
                        leadingContent = { ColorSwatch(material.primaryColor) },
                        modifier = Modifier.clickable { viewModel.select(material, openDraft) },
                    ) { Text(material.name) }
                    HorizontalDivider()
                }
            }
        }
    }
    val choice = state.packageChoice ?: return
    AlertDialog(
        onDismissRequest = viewModel::dismissPackages,
        title = { Text("Quel conditionnement ?") },
        text = {
            val labels = remember(choice) { choice.packages.associate { it.slug to packageLabel(choice.material, it) } }
            val counts = labels.values.groupingBy { it }.eachCount()
            LazyColumn {
                items(choice.packages, key = { it.slug }) { pkg ->
                    val label = labels.getValue(pkg.slug)
                    TextButton(
                        onClick = {
                            viewModel.dismissPackages()
                            openDraft(choice.material.slug, pkg.slug)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (counts.getValue(label) == 1) label else "$label · ${pkg.gtin ?: pkg.slug}") }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = viewModel::dismissPackages) { Text("Annuler") } },
    )
}

private fun packageLabel(material: MaterialRow, pkg: PackageRow): String {
    val materialFields = JSONObject(material.fieldsJson)
    val packageFields = JSONObject(pkg.fieldsJson)
    fun measurement(name: String, fields: JSONObject): String? =
        (fields.opt(name) as? Number)?.let { value ->
            "${value.toString().toBigDecimal().stripTrailingZeros().toPlainString()} ${fieldLabel(name).unit}"
        }
    val details = listOfNotNull(
        measurement("nominal_netto_full_weight", packageFields),
        measurement("filament_diameter", packageFields) ?: measurement("filament_diameter", materialFields),
        measurement("container_outer_diameter", packageFields)?.let { "Bobine Ø $it" },
    )
    return details.joinToString(" · ").ifBlank { pkg.slug }
}
