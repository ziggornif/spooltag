package io.github.ziggornif.spooltag.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.util.Log
import kotlinx.coroutines.sync.Mutex
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.CopyOption
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.Instant
import java.time.format.DateTimeParseException

internal const val SNAPSHOT_SCHEMA_VERSION = 1
private const val DATABASE_NAME = "materials.db"
private const val BUILT_AT_ASSET = "materials.built_at"

data class SnapshotInfo(val builtAt: Instant, val dataHash: String, val materialCount: Int)

internal fun interface SnapshotMover {
    fun move(source: Path, target: Path, vararg options: CopyOption)
}

class DatabaseHolder internal constructor(
    context: Context,
    private val bundledBuiltAt: () -> Instant,
    private val openAsset: () -> InputStream,
    private val mover: SnapshotMover,
) : Closeable {
    internal constructor(context: Context, bundledBuiltAt: () -> Instant, openAsset: () -> InputStream) :
        this(context, bundledBuiltAt, openAsset, SnapshotMover { source, target, options ->
            Files.move(source, target, *options)
        })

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
    private val backup get() = File(context.filesDir, "$DATABASE_NAME.bak")
    private var database: SQLiteDatabase? = null
    private var fallbackAsset: File? = null

    val db: SQLiteDatabase
        @Synchronized get() = database ?: installAssetIfNeeded().also { database = it }

    internal inline fun <T> read(query: (SQLiteDatabase) -> T): T = synchronized(this) { query(db) }

    fun info(): SnapshotInfo = read { it.snapshotInfo() }

    fun swap(newFile: File) = swap(newFile, expectedHash = null)

    @Synchronized
    internal fun swap(newFile: File, expectedHash: String?) {
        // Keep the staged file on the same filesystem for the atomic move.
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
        database = openExisting(installed) ?: openExisting(backup)
        try {
            database?.let { if (it.snapshotInfo().builtAt >= bundledBuiltAt()) return it }
            val staged = copyBundledAsset(context.filesDir)
            try {
                replace(staged)
            } finally {
                staged.delete()
            }
        } catch (failure: IOException) {
            Log.w("DatabaseHolder", "Using bundled snapshot after installation failed", failure)
            try {
                val staged = copyBundledAsset(context.cacheDir)
                val candidate = try {
                    openValidated(staged)
                } catch (failure: Exception) {
                    staged.delete()
                    throw failure
                }
                database?.close()
                database = candidate
                fallbackAsset = staged
            } catch (fallbackFailure: IOException) {
                failure.addSuppressed(fallbackFailure)
                return database ?: throw failure
            }
        }
        return checkNotNull(database)
    }

    private fun copyBundledAsset(directory: File): File {
        val staged = File.createTempFile("bundled-", ".db", directory)
        try {
            openAsset().use { input -> staged.outputStream().use { input.copyTo(it) } }
            return staged
        } catch (failure: IOException) {
            staged.delete()
            throw failure
        }
    }

    private fun openValidated(file: File): SQLiteDatabase {
        val candidate = open(file)
        try {
            candidate.snapshotInfo()
            return candidate
        } catch (failure: Exception) {
            candidate.close()
            throw failure
        }
    }

    private fun openExisting(file: File): SQLiteDatabase? {
        if (!file.isFile) return null
        return try {
            openValidated(file)
        } catch (failure: SQLiteException) {
            Log.w("DatabaseHolder", "Unreadable snapshot at ${file.name}", failure)
            null
        } catch (failure: InvalidSnapshotException) {
            Log.w("DatabaseHolder", "Invalid snapshot at ${file.name}", failure)
            null
        }
    }

    private fun replace(staged: File) {
        val live = installed.toPath()
        val saved = backup.toPath()
        val previous = database?.let { File(it.path) } ?: installed
        database?.close()
        database = null

        var hasBackup = previous == backup
        var movedStaged = false
        try {
            if (!hasBackup && installed.exists()) {
                // A previous rollback may have left the usable snapshot in the backup.
                if (previous == fallbackAsset && backup.isFile && openExisting(installed)?.use { true } != true) {
                    hasBackup = true
                } else {
                    mover.move(live, saved, ATOMIC_MOVE)
                    hasBackup = true
                }
            }
            mover.move(staged.toPath(), live, ATOMIC_MOVE, REPLACE_EXISTING)
            movedStaged = true
            database = openValidated(installed)
        } catch (failure: Exception) {
            var recovery = previous
            try {
                if (hasBackup) {
                    recovery = backup
                    mover.move(saved, live, ATOMIC_MOVE, REPLACE_EXISTING)
                    recovery = installed
                } else if (movedStaged) {
                    Files.deleteIfExists(live)
                }
            } catch (rollbackFailure: IOException) {
                failure.addSuppressed(rollbackFailure)
            }
            database = openExisting(recovery) ?: fallbackAsset?.let(::openExisting)
            throw failure
        }
        fallbackAsset?.delete()
        fallbackAsset = null
        Files.deleteIfExists(saved)
    }

    @Synchronized
    override fun close() {
        database?.close()
        database = null
        fallbackAsset?.delete()
        fallbackAsset = null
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
