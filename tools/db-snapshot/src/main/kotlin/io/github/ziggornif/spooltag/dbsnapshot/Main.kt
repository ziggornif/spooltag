package io.github.ziggornif.spooltag.dbsnapshot

import com.google.gson.Gson
import java.nio.file.Files
import java.nio.file.Path
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.HexFormat
import java.util.zip.GZIPOutputStream
import kotlin.system.measureTimeMillis

fun main(args: Array<String>) {
    val required = setOf("--db", "--spec", "--out")
    val known = required + "--manifest-out"
    val options = args.toList().chunked(2)
        .filter { it.size == 2 && it.first() in known && !it.last().startsWith("--") }
        .associate { it.first() to Path.of(it.last()) }
    require(options.keys.containsAll(required) && options.size * 2 == args.size) {
        "Usage: db-snapshot --db <database directory> --spec <spec directory> --out <file.db> [--manifest-out <snapshot.json>]"
    }

    val output = options.getValue("--out")
    val manifest = options["--manifest-out"]
    if (manifest != null) {
        val database = output.toAbsolutePath().normalize()
        val metadata = manifest.toAbsolutePath().normalize()
        val gzip = metadata.resolveSibling("materials.db.gz")
        require(database != metadata && database != gzip && metadata != gzip) {
            "The database, manifest, and materials.db.gz must have distinct paths"
        }
    }

    val elapsed = measureTimeMillis {
        val result = SnapshotBuilder.build(options.getValue("--db"), options.getValue("--spec"), output)
        println("Brands: ${result.brands}; materials: ${result.materials}; packages: ${result.packages}; generic: ${result.generic}")
        println("Database: ${Files.size(output)} bytes")
        if (manifest != null) writePublication(output, manifest, result)
    }
    println("Snapshot built in ${elapsed} ms")
}

private fun writePublication(database: Path, manifest: Path, result: SnapshotBuilder.Result) {
    val directory = manifest.toAbsolutePath().parent
    Files.createDirectories(directory)
    val gzip = directory.resolve("materials.db.gz")
    val digest = MessageDigest.getInstance("SHA-256")
    GZIPOutputStream(DigestOutputStream(Files.newOutputStream(gzip).buffered(), digest)).use {
        Files.copy(database, it)
    }
    val size = Files.size(gzip)
    val metadata = linkedMapOf(
        "schema_version" to SNAPSHOT_SCHEMA_VERSION,
        "data_hash" to result.dataHash,
        "last_modified" to result.lastModified,
        "built_at" to result.builtAt.toString(),
        "sha256" to HexFormat.of().formatHex(digest.digest()),
        "size" to size,
        "file" to gzip.fileName.toString(),
    )
    Files.writeString(manifest, Gson().toJson(metadata) + "\n")
    println("Gzip: $size bytes")
}
