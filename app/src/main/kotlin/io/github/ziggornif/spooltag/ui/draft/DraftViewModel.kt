package io.github.ziggornif.spooltag.ui.draft

import androidx.lifecycle.ViewModel
import io.github.ziggornif.spooltag.data.DraftMapper
import io.github.ziggornif.spooltag.data.MaterialRepository
import io.github.ziggornif.spooltag.draft.DraftSection
import io.github.ziggornif.spooltag.draft.TagDraft
import io.github.ziggornif.spooltag.opt.SanityCheck
import io.github.ziggornif.spooltag.opt.section.FieldValidationException
import io.github.ziggornif.spooltag.opt.section.SectionCodec
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

const val MAIN_REGION_SIZE = 206

data class DraftReview(
    val draft: TagDraft,
    val size: Int?,
    internal val issues: List<DraftIssue>,
    val fieldErrors: Map<String, String>,
    val inputs: Map<String, String>,
) {
    val problems: List<String> get() = issues.map { it.message }

    val canWrite: Boolean
        get() = size != null && size <= MAIN_REGION_SIZE && issues.isEmpty() && fieldErrors.isEmpty()

    internal val firstWriteProblem: String?
        get() = when {
            size != null && size > MAIN_REGION_SIZE -> "Trop de données pour le tag : retire des champs"
            else -> issues.firstOrNull()?.message ?: fieldErrors.entries.firstOrNull()?.let { (field, error) ->
                "${fieldLabel(field).name} : $error"
            }
        }
}

data class DraftIssue(val fields: Set<String>, val message: String)

class DraftViewModel(
    initial: TagDraft,
    val config: SpecConfig,
    internal val manual: Boolean = false,
) : ViewModel() {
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

    fun editText(name: String, text: String, locale: Locale) {
        val field = checkNotNull(config.main.byName(name))
        inputs = inputs + (name to text)
        val value = parseField(field.type, text, locale)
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
                    found + (name to "Valeur hors limites")
                }
            }
            null
        }
        // TagDraft lists required fields first, followed by the relations from SanityCheck.
        val issueFields = SanityCheck.missingRequired(config.main, current.current).map { setOf(it) } +
            SanityCheck.check(current.current).map { setOf(it.fieldA, it.fieldB) }
        val issues = issueFields.zip(current.problems(config)) { fields, message ->
            DraftIssue(fields, localizeFieldNames(message))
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
    return TagDraft(baseline, baseline)
}
