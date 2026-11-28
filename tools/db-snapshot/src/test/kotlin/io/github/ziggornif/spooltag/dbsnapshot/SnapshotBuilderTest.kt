package io.github.ziggornif.spooltag.dbsnapshot

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager

class SnapshotBuilderTest {
    @TempDir
    lateinit var tempDir: Path
    private lateinit var database: Path

    @BeforeEach
    fun buildSnapshot() {
        database = tempDir.resolve("materials.db")
        val fixture = Path.of(javaClass.getResource("/mini-db")!!.toURI())
        SnapshotBuilder.build(fixture, Path.of(System.getProperty("spec.dir")), database)
    }

    @Test
    fun brandsAndCounts() {
        assertEquals("4", query("SELECT count(*) FROM brand").single())
        assertEquals("6", query("SELECT count(*) FROM material WHERE brand_slug <> 'spooltag-generic'").single())
        assertEquals("3", query("SELECT count(*) FROM package").single())
    }

    @Test
    fun materialFieldsUseSpecNames() {
        val fields = fields("material", "prusament-asa-jet-black")
        assertEquals(250, fields["min_print_temperature"].asInt)
        assertEquals("#292824ff", fields["primary_color"].asString)
        assertEquals(0.4, fields["transmission_distance"].asDouble)
        assertTrue(fields["tags"].asJsonArray.any { it.asString == "uv_resistant" })
        assertFalse(fields.has("photos"))
    }

    @Test
    fun packageMergesContainer() {
        val slug = "prusament-asa-jet-black-800-spool"
        assertEquals("8594173675216", query("SELECT gtin FROM package WHERE slug = '$slug'").single())
        val fields = fields("package", slug)
        assertEquals(8594173675216L, fields["gtin"].asLong)
        assertEquals(800, fields["nominal_netto_full_weight"].asInt)
        assertEquals(277, fields["empty_container_weight"].asInt)
        assertEquals(200, fields["container_outer_diameter"].asInt)
    }

    @Test
    fun ftsFindsWithoutAccents() {
        assertEquals(
            listOf("prusament-asa-jet-black"),
            query("SELECT material.slug FROM material_fts JOIN material ON material.rowid = material_fts.rowid WHERE material_fts MATCH 'asa jet*'"),
        )
        assertTrue("PLA générique" in query("SELECT name FROM material_fts WHERE material_fts MATCH 'generique'"))
    }

    @Test
    fun genericTemplatesFromSpec() {
        assertEquals("43", query("SELECT count(*) FROM material WHERE brand_slug = 'spooltag-generic'").single())
        val json = query("SELECT fields_json FROM material WHERE brand_slug = 'spooltag-generic' AND type = 'PLA'").single()
        val fields = JsonParser.parseString(json).asJsonObject
        assertEquals(1.24, fields["density"].asDouble)
        assertEquals(220, fields["max_print_temperature"].asInt)
        assertEquals("PLA", fields["material_type"].asString)
    }

    @Test
    fun userVersionIs1() {
        assertEquals("1", query("PRAGMA user_version").single())
    }

    @Test
    fun snapshotManifestIncludesLastModified() {
        val fixture = Path.of(javaClass.getResource("/mini-db")!!.toURI())
        val manifest = tempDir.resolve("snapshot.json")
        main(arrayOf(
            "--db", fixture.toString(),
            "--spec", System.getProperty("spec.dir"),
            "--out", database.toString(),
            "--manifest-out", manifest.toString(),
        ))
        val metadata = Files.newBufferedReader(manifest).use { JsonParser.parseReader(it).asJsonObject }
        val expected = "2026-11-19T11:06:11Z"
        assertEquals(expected, metadata["last_modified"].asString)
        assertEquals(expected, query("SELECT value FROM meta WHERE key = 'last_modified'").single())
        assertEquals(1, metadata["schema_version"].asInt)
    }

    private fun fields(table: String, slug: String) =
        JsonParser.parseString(query("SELECT fields_json FROM $table WHERE slug = '$slug'").single()).asJsonObject

    private fun query(sql: String): List<String> =
        DriverManager.getConnection("jdbc:sqlite:$database").use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery(sql).use { rows ->
                    buildList { while (rows.next()) add(rows.getString(1)) }
                }
            }
        }
}
