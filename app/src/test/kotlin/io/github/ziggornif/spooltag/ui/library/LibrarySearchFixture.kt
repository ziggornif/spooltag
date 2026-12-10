package io.github.ziggornif.spooltag.ui.library

import android.database.sqlite.SQLiteDatabase
import io.github.ziggornif.spooltag.data.DatabaseHolder

internal data class SearchMaterial(
    val slug: String,
    val name: String,
    val type: String,
    val abbreviation: String = type,
    val brand: String = "sunlu",
)

internal fun DatabaseHolder.addSearchMaterials(materials: List<SearchMaterial>) {
    val path = db.path
    close()
    SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { database ->
        materials.forEach { material ->
            database.execSQL(
                "INSERT INTO material (slug, brand_slug, name, type, abbreviation, fields_json) VALUES (?, ?, ?, ?, ?, '{}')",
                arrayOf(material.slug, material.brand, material.name, material.type, material.abbreviation),
            )
            database.execSQL(
                """
                INSERT INTO material_fts (rowid, name, brand_name, type)
                SELECT m.rowid, m.name, b.name, m.type FROM material m JOIN brand b ON b.slug = m.brand_slug
                WHERE m.slug = ?
                """.trimIndent(),
                arrayOf(material.slug),
            )
        }
    }
}
