package io.github.ziggornif.spooltag.dbsnapshot

import java.sql.Connection

const val SNAPSHOT_SCHEMA_VERSION = 1

internal fun Connection.createSnapshotSchema() {
    createStatement().use { statement ->
        statement.executeUpdate("PRAGMA user_version = $SNAPSHOT_SCHEMA_VERSION")
        statement.executeUpdate("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
        statement.executeUpdate("CREATE TABLE brand(slug TEXT PRIMARY KEY, uuid TEXT, name TEXT NOT NULL)")
        statement.executeUpdate(
            """
            CREATE TABLE material(
                slug TEXT PRIMARY KEY, uuid TEXT, brand_slug TEXT NOT NULL, name TEXT NOT NULL,
                class TEXT, type TEXT, abbreviation TEXT, primary_color TEXT, fields_json TEXT NOT NULL
            )
            """.trimIndent(),
        )
        statement.executeUpdate(
            """
            CREATE TABLE package(
                slug TEXT PRIMARY KEY, uuid TEXT, material_slug TEXT NOT NULL, gtin INTEGER, fields_json TEXT NOT NULL
            )
            """.trimIndent(),
        )
        statement.executeUpdate(
            "CREATE VIRTUAL TABLE material_fts USING fts4(name, brand_name, type, tokenize=unicode61 'remove_diacritics=1')",
        )
    }
}
