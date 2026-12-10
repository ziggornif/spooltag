package io.github.ziggornif.spooltag.ui.draft

import androidx.lifecycle.ViewModel
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.data.DraftMapper
import io.github.ziggornif.spooltag.data.MaterialRepository
import io.github.ziggornif.spooltag.draft.DraftProblem
import io.github.ziggornif.spooltag.draft.DraftSection
import io.github.ziggornif.spooltag.draft.EXPIRATION_DATE
import io.github.ziggornif.spooltag.draft.MANUFACTURED_DATE
import io.github.ziggornif.spooltag.draft.PRIMARY_COLOR_LAB
import io.github.ziggornif.spooltag.draft.TagDraft
import io.github.ziggornif.spooltag.draft.filterGtinInput
import io.github.ziggornif.spooltag.draft.labChromaticBounds
import io.github.ziggornif.spooltag.draft.labLightnessBounds
import io.github.ziggornif.spooltag.draft.takeUtf8Bytes
import io.github.ziggornif.spooltag.draft.textByteLimit
import io.github.ziggornif.spooltag.opt.section.FieldValidationException
import io.github.ziggornif.spooltag.opt.section.SectionCodec
import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.UiText
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

const val MAIN_REGION_SIZE = 206

internal data class DraftReview(
    val draft: TagDraft,
    val size: Int?,
    internal val issues: List<DraftIssue>,
    val fieldErrors: Map<String, UiText>,
    val inputs: Map<String, String>,
) {
    val canWrite: Boolean
        get() = size != null && size <= MAIN_REGION_SIZE && issues.isEmpty() && fieldErrors.isEmpty()

    internal val firstWriteProblem: UiText?
        get() = when {
            size != null && size > MAIN_REGION_SIZE -> UiText.Res(R.string.draft_too_large)
            else -> issues.firstOrNull()?.message ?: fieldErrors.entries.firstOrNull()?.let { (field, error) ->
                UiText.Res(R.string.draft_field_error, fieldNameText(field), error)
            }
        }
}

internal data class DraftIssue(val fields: Set<String>, val message: UiText)

class DraftViewModel(
    initial: TagDraft,
    val config: SpecConfig,
    internal val manual: Boolean = false,
) : ViewModel() {
    private var inputs = emptyMap<String, String>()
    private var inputErrors = emptyMap<String, UiText>()
    private val mutableDraft = MutableStateFlow(initial)
    val draft = mutableDraft.asStateFlow()
    private val mutableReview = MutableStateFlow(review(initial))
    internal val review = mutableReview.asStateFlow()

    fun set(name: String, value: FieldValue?) {
        inputs = inputs - name
        inputErrors = inputErrors - name
        publish(draft.value.set(name, value))
    }

    fun editText(name: String, proposed: String, locale: Locale) {
        val field = checkNotNull(config.main.byName(name))
        val text = when {
            field.type == FieldType.COLOR_RGBA -> filterRgbaInput(proposed)
            name == "gtin" -> filterGtinInput(proposed)
            else -> field.textByteLimit?.let { proposed.takeUtf8Bytes(it) } ?: proposed
        }
        inputs = inputs + (name to text)
        val value = parseField(field.type, text, locale)
        if (value == null && text.isNotBlank()) {
            inputErrors = inputErrors + (name to UiText.Res(R.string.draft_invalid_value))
            publish(draft.value)
        } else {
            inputErrors = inputErrors - name
            publish(draft.value.set(name, value))
        }
    }

    fun reset(section: DraftSection) {
        inputs = inputs - section.fields
        inputErrors = inputErrors - section.fields
        publish(draft.value.resetSection(section))
    }

    private fun publish(updated: TagDraft) {
        mutableDraft.value = updated
        mutableReview.value = review(updated)
    }

    private fun review(current: TagDraft): DraftReview {
        var errors = inputErrors
        val size = try {
            current.encodedSize(config)
        } catch (_: FieldValidationException) {
            // Full encoding stops at the first invalid field. Find the others so each
            // editor can validate its own fields even if another section has errors.
            val section = current.current
            errors = section.values.entries.fold(errors) { found, (name, value) ->
                if (name in found) return@fold found
                val singleField = section.copy(
                    values = mapOf(name to value),
                    unknown = emptyList(),
                    untouchedRaw = section.untouchedRaw.filterKeys { it == name },
                )
                try {
                    SectionCodec.encode(config.main, singleField)
                    found
                } catch (_: FieldValidationException) {
                    found + (name to UiText.Res(R.string.draft_out_of_range))
                }
            }
            null
        }
        val issues = current.problems(config).mapNotNull { problem ->
            when (problem) {
                DraftProblem.FutureManufacture -> {
                    errors = errors + (MANUFACTURED_DATE to UiText.Res(R.string.draft_future_manufacture))
                    null
                }
                DraftProblem.ExpirationBeforeManufacture -> DraftIssue(
                    setOf(MANUFACTURED_DATE, EXPIRATION_DATE),
                    UiText.Res(R.string.draft_date_relation),
                )
                is DraftProblem.OutsideBounds -> {
                    val min = UiText.UngroupedNumber(problem.range.start)
                    val max = UiText.UngroupedNumber(problem.range.endInclusive)
                    val unit = fieldUnit(problem.field)
                    val message = if (unit == null) UiText.Res(R.string.draft_field_bounds_unitless, min, max)
                    else UiText.Res(R.string.draft_field_bounds, min, max, unit)
                    if (problem.field !in inputErrors) errors = errors + (problem.field to message)
                    null
                }
                DraftProblem.OutsideLabBounds -> {
                    if (PRIMARY_COLOR_LAB !in inputErrors) {
                        errors = errors + (PRIMARY_COLOR_LAB to UiText.Res(
                            R.string.draft_lab_bounds,
                            UiText.UngroupedNumber(labLightnessBounds.start),
                            UiText.UngroupedNumber(labLightnessBounds.endInclusive),
                            UiText.UngroupedNumber(labChromaticBounds.start),
                            UiText.UngroupedNumber(labChromaticBounds.endInclusive),
                        ))
                    }
                    null
                }
                is DraftProblem.MissingRequired -> DraftIssue(
                    setOf(problem.field),
                    UiText.Res(R.string.draft_required_field, fieldNameText(problem.field)),
                )
                is DraftProblem.InvalidRange -> DraftIssue(
                    setOf(problem.min, problem.max),
                    UiText.Res(
                        R.string.draft_range_relation,
                        fieldNameText(problem.min), problem.minValue,
                        fieldNameText(problem.max), problem.maxValue,
                    ),
                )
            }
        }
        return DraftReview(current, size, issues, errors, inputs)
    }
}

internal fun loadDraft(
    repository: MaterialRepository,
    config: SpecConfig,
    materialSlug: String,
    packageSlug: String?,
): TagDraft {
    val material = repository.material(materialSlug).let { it.copy(name = it.name.trim()) }
    val brand = repository.brands("").firstOrNull { it.slug == material.brandSlug }
    val pkg = packageSlug?.let { slug -> repository.packages(materialSlug).first { it.slug == slug } }
    val baseline = DraftMapper.toSection(material, pkg, brand?.name.orEmpty(), config)
    return TagDraft(baseline, baseline, sourceMaterialSlug = material.slug, sourceBrandSlug = material.brandSlug)
}
