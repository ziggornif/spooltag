package io.github.ziggornif.spooltag.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.util.Log
import kotlinx.coroutines.sync.Mutex
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.Instant
import java.time.format.DateTimeParseException

internal const val SNAPSHOT_SCHEMA_VERSION = 1
private const val DATABASE_NAME = "materials.db"
private const val BUILT_AT_ASSET = "materials.built_at"

data class SnapshotInfo(val builtAt: Instant, val dataHash: String, val materialCount: Int)

class DatabaseHolder internal constructor(
    context: Context,
    private val bundledBuiltAt: () -> Instant,
    private val openAsset: () -> InputStream,
) : Closeable {
    constructor(context: Context) : this(
        context,
        {
            context.applicationContext.assets.open(BUILT_AT_ASSET).bufferedReader().use {
                Instant.parse(it.readText().trim())
            }
        },
        { context.applicationContext.assets.open(DATABASE_NAME) },
    )

    internal val context: Context = context.applicationContext
    internal val syncMutex = Mutex()
    private val installed get() = File(context.filesDir, DATABASE_NAME)
    private var database: SQLiteDatabase? = null

    val db: SQLiteDatabase
        @Synchronized get() = database ?: installAssetIfNeeded().also { database = it }

    internal inline fun <T> read(query: (SQLiteDatabase) -> T): T = synchronized(this) { query(db) }

    fun info(): SnapshotInfo = read { it.snapshotInfo() }

    fun swap(newFile: File) = swap(newFile, expectedHash = null)

    @Synchronized
    internal fun swap(newFile: File, expectedHash: String?) {
        // Stage on the same filesystem so the replacement is one atomic rename.
        val staged = File.createTempFile("incoming-", ".db", context.filesDir)
        try {
            newFile.copyTo(staged, overwrite = true)
            val info = open(staged).use { it.snapshotInfo() }
            require(expectedHash == null || expectedHash == info.dataHash) { "Snapshot data hash mismatch" }
            replace(staged)
        } finally {
            staged.delete()
        }
    }

    private fun installAssetIfNeeded(): SQLiteDatabase {
        if (installed.isFile) openCurrentIfRecent(bundledBuiltAt())?.let { return it }

        val staged = File.createTempFile("bundled-", ".db", context.filesDir)
        try {
            openAsset().use { input -> staged.outputStream().use { input.copyTo(it) } }
            open(staged).use { it.snapshotInfo() }
            replace(staged)
            return checkNotNull(database)
        } finally {
            staged.delete()
        }
    }

    private fun openCurrentIfRecent(builtAt: Instant): SQLiteDatabase? {
        var local: SQLiteDatabase? = null
        try {
            val candidate = open(installed).also { local = it }
            if (candidate.snapshotInfo().builtAt >= builtAt) {
                local = null
                return candidate
            }
        } catch (failure: SQLiteException) {
            Log.w("DatabaseHolder", "Reinstalling unreadable snapshot", failure)
        } catch (failure: InvalidSnapshotException) {
            Log.w("DatabaseHolder", "Reinstalling invalid snapshot", failure)
        } finally {
            local?.close()
        }
        return null
    }

    private fun replace(staged: File) {
        val backupDir = Files.createTempDirectory(context.filesDir.toPath(), "snapshot-backup-")
        val backup = backupDir.resolve(DATABASE_NAME)
        val live = installed.toPath()
        try {
            if (installed.exists()) Files.createLink(backup, live)
            Files.move(staged.toPath(), live, ATOMIC_MOVE, REPLACE_EXISTING)
            val candidate = try {
                open(installed)
            } catch (failure: Exception) {
                if (Files.exists(backup)) {
                    Files.move(backup, live, ATOMIC_MOVE, REPLACE_EXISTING)
                } else {
                    Files.deleteIfExists(live)
                }
                throw failure
            }
            val previous = database
            database = candidate
            previous?.close()
        } finally {
            backup.toFile().delete()
            backupDir.toFile().delete()
        }
    }

    @Synchronized
    override fun close() {
        database?.close()
        database = null
    }

    private fun open(file: File): SQLiteDatabase =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
}

private class InvalidSnapshotException(message: String, cause: Throwable? = null) : Exception(message, cause)

private fun SQLiteDatabase.snapshotInfo(): SnapshotInfo {
    val schema = version
    if (schema != SNAPSHOT_SCHEMA_VERSION) throw InvalidSnapshotException("Unsupported SQLite schema version $schema")
    val metadata = rawQuery("SELECT key, value FROM meta WHERE key IN ('built_at', 'data_hash')", null).use {
        buildMap { while (it.moveToNext()) put(it.getString(0), it.getString(1)) }
    }
    val count = rawQuery("SELECT COUNT(*) FROM material", null).use {
        check(it.moveToFirst())
        it.getInt(0)
    }
    val builtAt = try {
        Instant.parse(metadata["built_at"] ?: throw InvalidSnapshotException("Missing snapshot built_at"))
    } catch (failure: DateTimeParseException) {
        throw InvalidSnapshotException("Invalid snapshot built_at", failure)
    }
    val hash = metadata["data_hash"]?.takeIf { it.isNotBlank() }
        ?: throw InvalidSnapshotException("Missing snapshot data_hash")
    return SnapshotInfo(builtAt, hash, count)
}
