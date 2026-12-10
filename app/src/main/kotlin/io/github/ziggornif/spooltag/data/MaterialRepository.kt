package io.github.ziggornif.spooltag.data

import android.database.Cursor
import java.text.Normalizer
import java.util.Locale

internal const val GENERIC_BRAND_SLUG = "spooltag-generic"
internal const val GENERIC_MATERIAL_PREFIX = "$GENERIC_BRAND_SLUG-"

data class BrandRow(val slug: String, val uuid: String?, val name: String)

data class MaterialRow(
    val slug: String,
    val uuid: String?,
    val brandSlug: String,
    val name: String,
    val materialClass: String?,
    val type: String?,
    val abbreviation: String?,
    val primaryColor: String?,
    val fieldsJson: String,
)

data class PackageRow(
    val slug: String,
    val uuid: String?,
    val materialSlug: String,
    val gtin: Long?,
    val fieldsJson: String,
)

class MaterialRepository(private val holder: DatabaseHolder) {
    fun brands(query: String): List<BrandRow> {
        val tokens = searchTokens(query.folded())
        if (query.isNotBlank() && tokens.isEmpty()) return emptyList()
        return queryRows(
            """
            SELECT slug, uuid, name FROM brand
            ORDER BY CASE WHEN slug = '$GENERIC_BRAND_SLUG' THEN 0 ELSE 1 END, name COLLATE NOCASE, slug
            """.trimIndent(),
        ) { BrandRow(getString(0), getString(1), getString(2)) }.filter { brand ->
            val words = searchTokens(brand.name.folded()) +
                if (brand.slug == GENERIC_BRAND_SLUG) listOf("generic", "generique") else emptyList()
            tokens.all { token -> words.any { it.startsWith(token) } }
        }
    }

    fun materials(brandSlug: String?, query: String, limit: Int = 100): List<MaterialRow> {
        require(limit >= 0) { "Limit must be non-negative" }
        val tokens = searchTokens(query)
        if (query.isNotBlank() && tokens.isEmpty()) return emptyList()

        val conditions = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (tokens.isNotEmpty()) {
            val match = "m.rowid IN (SELECT rowid FROM material_fts WHERE material_fts MATCH ?)"
            val aliases = tokens.map { if (it.folded() == "generic") "generique" else it }
            args += ftsPrefixQuery(tokens)
            if (aliases != tokens) {
                conditions += "($match OR (substr(m.slug, 1, ?) = ? AND $match))"
                args += GENERIC_MATERIAL_PREFIX.length.toString()
                args += GENERIC_MATERIAL_PREFIX
                args += ftsPrefixQuery(aliases)
            } else {
                conditions += match
            }
        }
        if (brandSlug != null) {
            conditions += "m.brand_slug = ?"
            args += brandSlug
        }
        val where = if (conditions.isEmpty()) "" else conditions.joinToString(" AND ", " WHERE ")
        return queryRows(
            "SELECT $MATERIAL_COLUMNS FROM material m$where ORDER BY m.name COLLATE NOCASE, m.slug LIMIT ?",
            (args + limit.toString()).toTypedArray(),
            Cursor::materialRow,
        )
    }

    fun packages(materialSlug: String): List<PackageRow> = queryRows(
        "SELECT slug, uuid, material_slug, gtin, fields_json FROM package WHERE material_slug = ? ORDER BY slug",
        arrayOf(materialSlug),
    ) {
        PackageRow(getString(0), getString(1), getString(2), if (isNull(3)) null else getLong(3), getString(4))
    }

    internal fun packageFields(materialSlugs: List<String>): Map<String, List<String>> {
        if (materialSlugs.isEmpty()) return emptyMap()
        val placeholders = materialSlugs.joinToString { "?" }
        return queryRows(
            "SELECT material_slug, fields_json FROM package WHERE material_slug IN ($placeholders)",
            materialSlugs.toTypedArray(),
        ) { getString(0) to getString(1) }.groupBy({ it.first }, { it.second })
    }

    fun material(slug: String): MaterialRow = queryRows(
        "SELECT $MATERIAL_COLUMNS FROM material m WHERE m.slug = ?",
        arrayOf(slug),
        Cursor::materialRow,
    ).singleOrNull() ?: throw NoSuchElementException("Unknown material: $slug")

    private fun <T> queryRows(sql: String, args: Array<String> = emptyArray(), map: Cursor.() -> T): List<T> =
        holder.read { db ->
            db.rawQuery(sql, args).use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.map()) }
            }
        }
}

private const val MATERIAL_COLUMNS =
    "m.slug, m.uuid, m.brand_slug, m.name, m.class, m.type, m.abbreviation, m.primary_color, m.fields_json"

private fun Cursor.materialRow() = MaterialRow(
    getString(0), getString(1), getString(2), getString(3), getString(4),
    getString(5), getString(6), getString(7), getString(8),
)

private val word = Regex("[\\p{L}\\p{N}\\p{Co}]+")
private fun ftsPrefixQuery(tokens: List<String>): String = tokens.joinToString(" ") { "\"$it*\"" }
private val combiningMark = Regex("\\p{M}+")
internal fun searchTokens(query: String): List<String> = word.findAll(query).map { it.value }.toList()
internal fun String.folded(): String =
    Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(combiningMark, "")
