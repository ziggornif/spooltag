package io.github.ziggornif.spooltag.draft

import io.github.ziggornif.spooltag.opt.SanityCheck
import io.github.ziggornif.spooltag.opt.cbor.CompactNumber
import io.github.ziggornif.spooltag.opt.cbor.compactNumber
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.section.SectionCodec
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.time.LocalDate
import java.time.ZoneId

data class TagDraft(
    val baseline: Section,
    val current: Section,
    val sourceMaterialSlug: String? = null,
    val sourceBrandSlug: String? = null,
) {
    fun deviations(): Set<String> = (baseline.values.keys + current.values.keys).filterTo(mutableSetOf()) { name ->
        val base = baseline.values[name]
        val edited = current.values[name]
        when {
            base is FieldValue.Num && edited is FieldValue.Num ->
                compactNumber(base.value) != compactNumber(edited.value)
            base is FieldValue.Lab && edited is FieldValue.Lab ->
                compactNumber(base.l) != compactNumber(edited.l) ||
                    compactNumber(base.a) != compactNumber(edited.a) ||
                    compactNumber(base.b) != compactNumber(edited.b)
            else -> base != edited
        }
    }

    fun set(name: String, value: FieldValue?): TagDraft {
        if (current.values[name] == value) return this

        val values = if (value == null) current.values - name else current.values + (name to value)
        val baselineRaw = baseline.untouchedRaw[name]
        val untouchedRaw = if (value != null && value == baseline.values[name] && baselineRaw != null) {
            current.untouchedRaw + (name to baselineRaw)
        } else {
            current.untouchedRaw - name
        }
        return copy(current = current.copy(values = values, untouchedRaw = untouchedRaw))
    }

    fun resetSection(s: DraftSection): TagDraft {
        val values = current.values - s.fields + baseline.values.filterKeys { it in s.fields }
        val untouchedRaw = current.untouchedRaw - s.fields + baseline.untouchedRaw.filterKeys { it in s.fields }
        return copy(current = current.copy(values = values, untouchedRaw = untouchedRaw))
    }

    fun encodedSize(config: SpecConfig): Int = SectionCodec.encode(config.main, current).size

    fun fits(regionSize: Int, config: SpecConfig): Boolean = encodedSize(config) <= regionSize

    internal fun problems(
        config: SpecConfig,
        today: LocalDate = LocalDate.now(ZoneId.systemDefault()),
    ): List<DraftProblem> =
        SanityCheck.missingRequired(config.main, current).map(DraftProblem::MissingRequired) +
            SanityCheck.check(current).map { (min, max) ->
                DraftProblem.InvalidRange(min, relationValue(min), max, relationValue(max))
            } + draftFieldBounds.mapNotNull { (name, range) ->
                val value = when (val field = current.values[name]) {
                    is FieldValue.IntV -> field.value.toDouble()
                    is FieldValue.Num -> field.value
                    else -> null
                }
                if (value != null && value !in range) DraftProblem.OutsideBounds(name, range) else null
            } + listOfNotNull(labProblem()) + dateProblems(today)

    private fun labProblem(): DraftProblem? {
        val lab = current.values[PRIMARY_COLOR_LAB] as? FieldValue.Lab ?: return null
        return DraftProblem.OutsideLabBounds.takeIf {
            lab.l !in labLightnessBounds || lab.a !in labChromaticBounds || lab.b !in labChromaticBounds
        }
    }

    internal fun utcDay(name: String): LocalDate? =
        (current.values[name] as? FieldValue.Timestamp)?.utcDay()

    private fun dateProblems(today: LocalDate): List<DraftProblem> {
        val manufactured = utcDay(MANUFACTURED_DATE) ?: return emptyList()
        val expiration = utcDay(EXPIRATION_DATE)
        return buildList {
            if (manufactured > today) add(DraftProblem.FutureManufacture)
            if (expiration != null && expiration < manufactured) add(DraftProblem.ExpirationBeforeManufacture)
        }
    }

    private fun relationValue(name: String): String = when (val value = current.values.getValue(name)) {
        is FieldValue.IntV -> value.value.toString()
        is FieldValue.Num -> when (val number = compactNumber(value.value)) {
            is CompactNumber.IntNum -> number.value.toString()
            else -> value.value.toString()
        }
        else -> error("Expected a numeric relation field: $name")
    }
}

internal sealed interface DraftProblem {
    data object FutureManufacture : DraftProblem
    data object ExpirationBeforeManufacture : DraftProblem
    data object OutsideLabBounds : DraftProblem
    data class OutsideBounds(val field: String, val range: ClosedFloatingPointRange<Double>) : DraftProblem
    data class MissingRequired(val field: String) : DraftProblem
    data class InvalidRange(val min: String, val minValue: String, val max: String, val maxValue: String) : DraftProblem
}
