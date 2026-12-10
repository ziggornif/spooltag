package io.github.ziggornif.spooltag.ui.library

import io.github.ziggornif.spooltag.data.MaterialRow
import io.github.ziggornif.spooltag.data.folded
import io.github.ziggornif.spooltag.data.searchTokens

internal class MaterialSearchRelevance(query: String, brandNames: Map<String, String>) {
    private val query = query.normalized()
    private val tokens = searchTokens(this.query)
    private val brands = brandNames.mapValues { (_, name) -> name.normalized() }
    // A dash joins compound names such as PC-ABS, so ABS starts inside the compound.
    private val nameMatch = Regex("(?<![\\p{L}\\p{N}\\p{Co}\\p{Pd}])" + Regex.escape(this.query))

    fun rank(material: MaterialRow): Int {
        if (tokens.isEmpty()) return 5

        val abbreviation = material.abbreviation.orEmpty().normalized()
        val type = material.type.orEmpty().normalized()
        if (query == abbreviation || query == type) return 1

        val brand = brands[material.brandSlug].orEmpty()
        if (brand.isNotEmpty() && listOf(abbreviation, type).any { value ->
                value.isNotEmpty() && (query == "$brand $value" || query == "$value $brand")
            }
        ) return 2

        val name = material.name.normalized()
        if (nameMatch.containsMatchIn(name)) return 3

        val words = searchTokens(name) + searchTokens(abbreviation) + searchTokens(type) + searchTokens(brand)
        return if (tokens.all { it in words }) 4 else 5
    }
}

private val whitespace = Regex("[\\p{Z}\\s]+")
private fun String.normalized(): String = folded().replace(whitespace, " ").trim()
