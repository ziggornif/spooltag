package io.github.ziggornif.spooltag.ui.draft

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.draft.DraftSection
import io.github.ziggornif.spooltag.ui.components.DashedAddButton
import io.github.ziggornif.spooltag.ui.components.PillButton
import io.github.ziggornif.spooltag.ui.components.TopBar
import io.github.ziggornif.spooltag.ui.baselineTemplateLabel
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme

private data class TemperaturePair(@StringRes val title: Int, val min: String, val max: String, @StringRes val addLabel: Int) {
    val fields = setOf(min, max)
}

private val temperaturePairs = listOf(
    TemperaturePair(R.string.field_nozzle, "min_print_temperature", "max_print_temperature", R.string.draft_add_nozzle_temp),
    TemperaturePair(R.string.field_bed, "min_bed_temperature", "max_bed_temperature", R.string.draft_add_bed_temp),
    TemperaturePair(R.string.field_chamber, "min_chamber_temperature", "max_chamber_temperature", R.string.draft_add_chamber_temp),
)

@Composable
internal fun SectionEditScreen(viewModel: DraftViewModel, section: DraftSection, onClose: () -> Unit) {
    val locale = currentUiLocale()
    val resources = LocalResources.current
    val review by viewModel.review.collectAsState()
    fun presentFields(state: DraftReview) = ArrayList(section.fields.filter {
        state.draft.current.values[it].isPresent() || it in state.fieldErrors
    })
    var revealed by rememberSaveable(section) { mutableStateOf(presentFields(review)) }
    val modified = remember(review.draft) { review.draft.deviations() }
    val sectionIssues = review.issues.filter { issue -> issue.fields.any { it in section.fields } }
    val fieldErrors = review.fieldErrors.filterKeys { it in section.fields }
    val pairs = if (section == DraftSection.TEMPERATURES) temperaturePairs else emptyList()
    val firstProblem = fieldErrors.values.firstOrNull()?.asString() ?: sectionIssues.firstOrNull()?.let {
        val pair = pairs.firstOrNull { pair -> pair.fields == it.fields }
        if (pair != null) stringResource(R.string.draft_min_exceeds_max, stringResource(pair.title)) else it.message.asString()
    }
    val singleFields = section.fields.filterNot { field -> pairs.any { field in it.fields } }
    val issuesByField = sectionIssues.groupBy { issue -> singleFields.lastOrNull { it in issue.fields } }

    fun visible(name: String): Boolean = name in revealed ||
        name in fieldErrors || review.draft.current.values[name].isPresent()

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopBar(stringResource(section.title), onBack = onClose, close = true) {
                TextButton(
                    colors = ButtonDefaults.textButtonColors(contentColor = SpoolTagTheme.colors.accentText),
                    onClick = {
                        viewModel.reset(section)
                        revealed = presentFields(viewModel.review.value)
                    },
                ) { Text(stringResource(R.string.draft_reset)) }
            }
        },
        bottomBar = {
            DraftFooter {
                firstProblem?.let { DraftError(it, singleLine = true) }
                PillButton(stringResource(R.string.common_confirm), Modifier.fillMaxWidth(), enabled = firstProblem == null, onClick = onClose)
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            for (pair in pairs) {
                if (pair.fields.any { visible(it) || it in modified }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(pair.title), style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (name in pair.fields) {
                                val bound = if (name == pair.min) stringResource(R.string.field_min) else stringResource(R.string.field_max)
                                val unit = fieldUnit(name)
                                if (visible(name)) {
                                    viewModel.config.main.byName(name)?.let { field ->
                                        Box(Modifier.weight(1f)) {
                                            FieldEditor(field, review, viewModel, stringResource(R.string.field_label_with_unit, bound, checkNotNull(unit)))
                                        }
                                    }
                                } else {
                                    Box(Modifier.weight(1f)) {
                                        DashedAddButton(stringResource(R.string.draft_add_field, bound)) { revealed = ArrayList(revealed + name) }
                                    }
                                }
                            }
                        }
                        if (pair.fields.any { it in modified }) {
                            val baseline = pair.fields.mapNotNull { name ->
                                review.draft.baseline.values[name]?.let { value ->
                                    viewModel.config.main.byName(name)?.display(value, locale, resources)
                                }
                            }
                            val range = if (baseline.isEmpty()) "—" else {
                                baseline.joinToString("–").withUnit(fieldUnit(pair.min))
                            }
                            BaseHint(range, Modifier.fillMaxWidth())
                        }
                        if (sectionIssues.any { it.fields == pair.fields }) {
                            DraftError(stringResource(R.string.draft_invalid_range))
                        }
                    }
                } else {
                    DashedAddButton(stringResource(pair.addLabel)) { revealed = ArrayList(revealed + pair.fields) }
                }
            }
            for (name in singleFields) {
                if (visible(name)) {
                    SectionField(name, review, viewModel, modified)
                } else {
                    DashedAddButton(stringResource(R.string.draft_add_field, fieldName(name))) {
                        revealed = ArrayList(revealed + name)
                    }
                }
                issuesByField[name].orEmpty().forEach { DraftError(it.message.asString()) }
            }
        }
    }
}

@Composable
private fun SectionField(
    name: String,
    review: DraftReview,
    viewModel: DraftViewModel,
    modified: Set<String>,
) {
    val locale = currentUiLocale()
    val resources = LocalResources.current
    val field = viewModel.config.main.byName(name) ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldEditor(field, review, viewModel, null)
        if (name in modified) {
            BaseHint(resources.baselineTemplateLabel(review.draft, name)
                ?: field.displayWithUnit(review.draft.baseline.values[name], locale, resources))
        }
    }
}

@Composable
private fun BaseHint(value: String, modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.draft_baseline, value),
        modifier = modifier,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
internal fun DraftFooter(content: @Composable ColumnScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
internal fun DraftError(message: String, singleLine: Boolean = false) {
    Text(
        message,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
        overflow = TextOverflow.Ellipsis,
    )
}
