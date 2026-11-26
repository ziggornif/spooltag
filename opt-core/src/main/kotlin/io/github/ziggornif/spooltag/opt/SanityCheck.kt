package io.github.ziggornif.spooltag.opt

import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.spec.FieldSet
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.Required
import kotlin.math.round

data class RelationError(val fieldA: String, val fieldB: String)

object SanityCheck {
    private val groups = listOf(
        listOf("nominal_netto_full_weight", "actual_netto_full_weight"),
        listOf("nominal_full_length", "actual_full_length"),
        listOf("preheat_temperature", "min_print_temperature", "max_print_temperature"),
        listOf("min_bed_temperature", "max_bed_temperature"),
        listOf("min_chamber_temperature", "chamber_temperature", "max_chamber_temperature"),
        listOf("container_hole_diameter", "container_inner_diameter", "container_outer_diameter"),
    )

    fun check(main: Section): List<RelationError> = buildList {
        fun number(field: String): Number? = when (val value = main.values[field]) {
            is FieldValue.IntV -> value.value
            is FieldValue.Num -> round(value.value * 1000) / 1000
            else -> null
        }
        for (group in groups) {
            val present = group.mapNotNull { name -> number(name)?.let { name to it } }
            for ((index, fieldA) in present.withIndex()) {
                for (fieldB in present.drop(index + 1)) {
                    val a = fieldA.second
                    val b = fieldB.second
                    val inOrder = if (a is Long && b is Long) a <= b else a.toDouble() <= b.toDouble()
                    if (!inOrder) add(RelationError(fieldA.first, fieldB.first))
                }
            }
        }
    }

    fun missingRequired(fields: FieldSet, main: Section): List<String> =
        fields.fields.filter { it.required == Required.YES && it.name !in main.values }.map { it.name }
}
