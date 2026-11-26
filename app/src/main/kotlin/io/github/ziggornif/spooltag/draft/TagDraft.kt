package io.github.ziggornif.spooltag.draft

import io.github.ziggornif.spooltag.opt.SanityCheck
import io.github.ziggornif.spooltag.opt.cbor.CompactNumber
import io.github.ziggornif.spooltag.opt.cbor.compactNumber
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.section.SectionCodec
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig

data class TagDraft(val baseline: Section, val current: Section) {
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

    fun problems(config: SpecConfig): List<String> =
        SanityCheck.missingRequired(config.main, current).map { "Champ obligatoire manquant : $it" } +
            SanityCheck.check(current).map { (a, b) ->
                "$a (${relationValue(a)}) doit être ≤ $b (${relationValue(b)})"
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
