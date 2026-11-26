package io.github.ziggornif.spooltag.ui.draft

import androidx.lifecycle.ViewModel
import io.github.ziggornif.spooltag.data.DraftMapper
import io.github.ziggornif.spooltag.data.MaterialRepository
import io.github.ziggornif.spooltag.draft.DraftSection
import io.github.ziggornif.spooltag.draft.TagDraft
import io.github.ziggornif.spooltag.opt.section.FieldValidationException
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

const val MAIN_REGION_SIZE = 206

data class DraftReview(
    val draft: TagDraft,
    val size: Int?,
    val problems: List<String>,
    val fieldErrors: Map<String, String>,
    val inputs: Map<String, String>,
) {
    val canWrite: Boolean
        get() = size != null && size <= MAIN_REGION_SIZE && problems.isEmpty() && fieldErrors.isEmpty()
}

class DraftViewModel(initial: TagDraft, val config: SpecConfig) : ViewModel() {
    private var inputs = emptyMap<String, String>()
    private var inputErrors = emptyMap<String, String>()
    private val mutableDraft = MutableStateFlow(initial)
    val draft = mutableDraft.asStateFlow()
    private val mutableReview = MutableStateFlow(review(initial))
    val review = mutableReview.asStateFlow()

    fun set(name: String, value: FieldValue?) {
        inputs = inputs - name
        inputErrors = inputErrors - name
        publish(draft.value.set(name, value))
    }

    fun editText(name: String, text: String) {
        val field = checkNotNull(config.main.byName(name))
        inputs = inputs + (name to text)
        val value = parseField(field.type, text)
        if (value == null && text.isNotBlank()) {
            inputErrors = inputErrors + (name to "Valeur invalide")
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
        } catch (failure: FieldValidationException) {
            errors = errors + (failure.fieldName to "Valeur hors limites")
            null
        }
        val problems = current.problems(config).map(::localizeFieldNames)
        return DraftReview(current, size, problems, errors, inputs)
    }
}

internal fun loadDraft(
    repository: MaterialRepository,
    config: SpecConfig,
    materialSlug: String,
    packageSlug: String?,
): TagDraft {
    val material = repository.material(materialSlug)
    val brand = repository.brands("").firstOrNull { it.slug == material.brandSlug }
    val pkg = packageSlug?.let { slug -> repository.packages(materialSlug).first { it.slug == slug } }
    val baseline = DraftMapper.toSection(material, pkg, brand?.name.orEmpty(), config)
    return TagDraft(baseline, baseline)
}
