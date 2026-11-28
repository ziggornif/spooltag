package io.github.ziggornif.spooltag.dbsnapshot

import com.google.gson.GsonBuilder
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.sql.Connection
import java.sql.DriverManager
import java.time.Instant
import kotlin.io.path.isRegularFile

private typealias Row = Map<String, Any?>

private const val GENERIC_BRAND = "spooltag-generic"
private val json = GsonBuilder().disableHtmlEscaping().create()
private val packageFields = listOf("gtin", "nominal_netto_full_weight", "filament_diameter", "nominal_full_length")
private val containerFields = mapOf(
    "empty_weight" to "empty_container_weight",
    "width" to "container_width",
    "outer_diameter" to "container_outer_diameter",
    "inner_diameter" to "container_inner_diameter",
    "hole_diameter" to "container_hole_diameter",
)

object SnapshotBuilder {
    data class Result(
        val dataHash: String,
        val builtAt: Instant,
        val lastModified: String,
        val brands: Int,
        val materials: Int,
        val packages: Int,
        val generic: Int,
    )

    fun build(dbDir: Path, specDir: Path, output: Path): Result {
        val builtAt = Instant.now()
        val database = dbDir.resolve("data")
        val spec = specDir.resolve("data")
        val manifest = readRow(database.resolve("manifest.yaml"))
        val dataHash = manifest.getValue("data_hash").toString()
        val lastModified = manifest.getValue("last_modified").toString()
        val metadata = mapOf(
            "data_hash" to dataHash,
            "last_modified" to lastModified,
            "built_at" to builtAt.toString(),
            "spec_commit" to gitCommit(specDir),
            "db_commit" to gitCommit(dbDir),
        )
        val mainFields = readRows(spec.resolve("main_fields.yaml"))
            .filter { it["deprecated"] != true }
            .mapNotNull { it["name"] as? String }
            .toSet()
        val genericTypes = readRows(spec.resolve("material_type_enum.yaml"))
        val brands = yamlFiles(database.resolve("brands"))
        val materials = yamlFiles(database.resolve("materials"))
        val packages = yamlFiles(database.resolve("material-packages"))
        val containers = yamlFiles(database.resolve("material-containers"))
            .map(::readRow)
            .associateBy { it.getValue("slug") }

        val outputDir = output.toAbsolutePath().parent
        Files.createDirectories(outputDir)
        val temporaryDb = Files.createTempFile(outputDir, "materials-", ".db")
        try {
            DriverManager.getConnection("jdbc:sqlite:$temporaryDb").use { connection ->
                connection.autoCommit = false
                connection.createSnapshotSchema()
                connection.insert("INSERT INTO meta VALUES (?, ?)", metadata.entries.asSequence().map { listOf(it.key, it.value) })
                connection.insert(
                    "INSERT INTO brand VALUES (?, ?, ?)",
                    brands.asSequence().map(::readRow).map { listOf(it["slug"], it["uuid"], it["name"]) } +
                        sequenceOf(listOf(GENERIC_BRAND, null, "Générique")),
                )
                connection.insert(
                    "INSERT INTO material VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    materials.asSequence().map(::readRow).map { materialValues(it, mainFields) } +
                        genericTypes.asSequence().map { genericValues(it, mainFields) },
                )
                connection.insert(
                    "INSERT INTO package VALUES (?, ?, ?, ?, ?)",
                    packages.asSequence().map(::readRow).map { packageValues(it, containers) },
                )
                connection.createStatement().use { statement ->
                    statement.executeUpdate(
                        """
                        INSERT INTO material_fts(rowid, name, brand_name, type)
                        SELECT material.rowid, material.name, brand.name, material.type
                        FROM material JOIN brand ON material.brand_slug = brand.slug
                        """.trimIndent(),
                    )
                    statement.executeUpdate("INSERT INTO material_fts(material_fts) VALUES ('optimize')")
                }
                connection.commit()
            }
            Files.move(temporaryDb, output, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporaryDb)
        }
        return Result(
            dataHash, builtAt, lastModified, brands.size + 1,
            materials.size + genericTypes.size, packages.size, genericTypes.size,
        )
    }

    private fun materialValues(row: Row, mainFields: Set<String>): List<Any?> {
        val primary = row["primary_color"] as? Map<*, *>
        val fields = row.fields("properties").toMutableMap()
        for (key in listOf("transmission_distance", "tags", "certifications")) {
            row[key]?.let { fields[key] = it }
        }
        val primaryFields = mapOf("color_rgba" to "primary_color", "color_lab" to "primary_color_lab", "color_ral" to "primary_color_ral")
        for ((source, target) in primaryFields) {
            primary?.get(source)?.let { fields[target] = it }
        }
        val secondary = row["secondary_colors"] as? List<*>
        secondary?.take(5)?.forEachIndexed { index, color ->
            (color as? Map<*, *>)?.get("color_rgba")?.let { fields["secondary_color_$index"] = it }
        }
        row["brand_specific_id"]?.let { fields["brand_specific_material_id"] = it }
        return listOf(
            row["slug"], row["uuid"], row.fields("brand")["slug"], row["name"], row["class"],
            row["type"], row["abbreviation"], primary?.get("color_rgba"), fieldsJson(fields, mainFields),
        )
    }

    private fun genericValues(row: Row, mainFields: Set<String>): List<Any?> {
        val type = row.getValue("abbreviation") as String
        val fields = row.fields("default_properties") + ("material_type" to type)
        return listOf(
            "$GENERIC_BRAND-${type.lowercase()}", null, GENERIC_BRAND, "$type générique", "FFF",
            type, null, null, fieldsJson(fields, mainFields),
        )
    }

    private fun packageValues(row: Row, containers: Map<Any?, Row>): List<Any?> {
        val fields = mutableMapOf<String, Any?>()
        for (key in packageFields) {
            row[key]?.let { fields[key] = it }
        }
        row["brand_specific_id"]?.let { fields["brand_specific_package_id"] = it }
        val container = containers[row.fields("container")["slug"]]
        for ((source, target) in containerFields) {
            container?.get(source)?.let { fields[target] = it }
        }
        return listOf(row["slug"], row["uuid"], row.fields("material")["slug"], row["gtin"], json.toJson(fields))
    }

    private fun fieldsJson(fields: Row, allowed: Set<String>): String =
        json.toJson(fields.filter { (name, value) -> name in allowed && value != null })

    private fun gitCommit(directory: Path): String? {
        if (!Files.exists(directory.resolve(".git"))) return null
        val process = ProcessBuilder("git", "-C", directory.toString(), "rev-parse", "HEAD")
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText().trim() }
        check(process.waitFor() == 0) { "Unable to read commit for $directory: $output" }
        return output
    }

    private fun yamlFiles(dir: Path): List<Path> =
        Files.walk(dir).use { paths ->
            paths.filter { it.isRegularFile() && it.fileName.toString().endsWith(".yaml") }.sorted().toList()
        }

    private fun readYaml(path: Path): Any? =
        Files.newInputStream(path).use { Load(LoadSettings.builder().setLabel(path.toString()).build()).loadFromInputStream(it) }

    @Suppress("UNCHECKED_CAST")
    private fun readRows(path: Path): List<Row> = readYaml(path) as List<Row>

    @Suppress("UNCHECKED_CAST")
    private fun readRow(path: Path): Row = readYaml(path) as Row

    @Suppress("UNCHECKED_CAST")
    private fun Row.fields(key: String): Row = this[key] as? Row ?: emptyMap()

    private fun Connection.insert(sql: String, rows: Sequence<List<Any?>>) {
        prepareStatement(sql).use { statement ->
            for (row in rows) {
                row.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
                statement.executeUpdate()
            }
        }
    }
}
