package io.github.ziggornif.spooltag.ui.draft

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.draft.DraftSection
import io.github.ziggornif.spooltag.draft.TagDraft
import io.github.ziggornif.spooltag.opt.spec.FieldDef
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.ColorSwatch

@Composable
fun DraftScreen(viewModel: DraftViewModel, onWrite: (TagDraft) -> Unit) {
    val review by viewModel.review.collectAsState()
    var editing by rememberSaveable { mutableStateOf<DraftSection?>(null) }
    val changed = remember(review.draft) { review.draft.deviations() }
    val sections = DraftSection.entries.filter { section ->
        section == editing || section.fields.any {
            it in review.draft.baseline.values || it in review.draft.current.values || it in review.fieldErrors
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(sections, key = { it.name }) { section ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val active = section == editing
                    Text(section.title, style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { editing = if (active) null else section }) {
                            Text(if (active) "Terminer" else "Modifier")
                        }
                        TextButton(onClick = { viewModel.reset(section) }) { Text("Rétablir") }
                    }
                    section.fields.forEach { name ->
                        val field = viewModel.config.main.byName(name) ?: return@forEach
                        val value = review.draft.current.values[name]
                        if (active) {
                            FieldEditor(field, review, viewModel)
                        } else if (value.isPresent()) {
                            FieldSummary(field, value)
                        }
                        if (name in changed && (active || value.isPresent())) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    Modifier.size(8.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                                        .semantics { contentDescription = "Modifié" },
                                )
                                Text(
                                    "Base : ${field.displayWithUnit(review.draft.baseline.values[name])}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${review.size ?: "—"} / $MAIN_REGION_SIZE o")
                val errors = buildList {
                    if ((review.size ?: 0) > MAIN_REGION_SIZE) {
                        add("Trop de données pour le tag : retire des champs")
                    }
                    addAll(review.problems)
                    review.fieldErrors.forEach { (field, error) -> add("${fieldLabel(field).name} : $error") }
                }
                errors.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    onClick = { viewModel.review.value.takeIf { it.canWrite }?.let { onWrite(it.draft) } },
                    enabled = review.canWrite,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Écrire sur un tag") }
            }
        }
    }
}

@Composable
private fun FieldSummary(field: FieldDef, value: FieldValue?) {
    val label = fieldLabel(field.name)
    val displayed = field.display(value)
    Column {
        Text(label.name, style = MaterialTheme.typography.labelMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (value is FieldValue.Rgba) ColorSwatch(displayed)
            Text(if (value != null && label.unit != null) "$displayed ${label.unit}" else displayed)
        }
    }
}
