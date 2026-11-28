package io.github.ziggornif.spooltag.data

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DatabaseHolderTest : SnapshotFixture() {
    private val live get() = File(context.filesDir, "materials.db")
    private val backup get() = File(context.filesDir, "materials.db.bak")

    @Test fun replaceDoesNotUseHardLinks() {
        holder.info()
        lateinit var opened: SQLiteDatabase
        useMover { source, target, options ->
            assertFalse(opened.isOpen)
            // Reject a swap if it creates a second link to the live database.
            if (live.exists() && Files.getAttribute(live.toPath(), "unix:nlink") != 1) {
                throw AccessDeniedException(live.path)
            }
            assertTrue(ATOMIC_MOVE in options)
            if (target == live.toPath()) {
                assertFalse(live.exists())
                assertTrue(backup.isFile)
            }
            Files.move(source, target, *options)
        }
        opened = holder.db

        withSnapshot("replacement") { holder.swap(it) }

        assertFalse(opened.isOpen)
        assertEquals("replacement", holder.info().dataHash)
        assertFalse(backup.exists())
    }

    @Test fun replaceRollsBackWhenNewDbIsCorrupt() {
        val old = holder.info()
        useMover { source, target, options ->
            if (source.fileName.toString().startsWith("incoming-")) {
                Files.writeString(source, "corrupt after staging validation")
            }
            Files.move(source, target, *options)
        }
        holder.info()

        withSnapshot("corrupt") { candidate ->
            assertThrows(SQLiteException::class.java) { holder.swap(candidate) }
        }

        assertEquals(old, holder.info())
        assertTrue(repository.materials(null, "asa").any { it.slug == ASA })
        assertTrue(live.isFile)
        assertFalse(backup.exists())
    }

    @Test fun replaceReopensBackupWhenBothInstallAndRollbackMovesFail() {
        val old = holder.info()
        useMover { source, target, options ->
            if (target == live.toPath()) throw AccessDeniedException(target.toString())
            Files.move(source, target, *options)
        }
        holder.info()

        withSnapshot("blocked") { candidate ->
            assertThrows(AccessDeniedException::class.java) { holder.swap(candidate) }
        }

        assertEquals(old, holder.info())
        assertTrue(backup.isFile)
        holder.close()
        assertEquals(old, holder.info())
    }

    @Test fun startupKeepsNewerInstalledData() {
        val installed = withSnapshot("newer-installed", "2099-01-01T00:00:00Z", "2000-01-01T00:00:00Z") {
            holder.swap(it)
            holder.info()
        }
        assertEquals("newer-installed", installed.dataHash)
        holder.close()
        DatabaseHolder(context, ::fixtureFreshness, { error("Bundled database should not be copied") }).use {
            assertEquals(installed, it.info())
        }
    }

    @Test fun startupInstallsNewerBundledData() {
        val bundled = holder.info()
        holder.close()
        withSnapshot("older-installed", "2000-01-01T00:00:00Z", "2099-01-01T00:00:00Z") {
            it.copyTo(live, overwrite = true)
        }
        assertEquals(bundled, holder.info())
    }

    @Test fun startupUsesBundledSnapshotWhenReplacementMoveFails() {
        val bundled = holder.info()
        holder.close()
        SQLiteDatabase.openDatabase(live.path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("UPDATE meta SET value = '2000-01-01T00:00:00Z' WHERE key = 'built_at'")
            it.execSQL("UPDATE meta SET value = 'older' WHERE key = 'data_hash'")
        }
        useMover { source, target, options ->
            if (source == live.toPath()) throw AccessDeniedException(source.toString())
            Files.move(source, target, *options)
        }

        assertEquals(bundled, holder.info())
        assertTrue(repository.materials(null, "asa").any { it.slug == ASA })
    }

    private fun useMover(mover: SnapshotMover) {
        holder.close()
        holder = DatabaseHolder(context, ::fixtureFreshness, ::fixtureStream, mover)
        repository = MaterialRepository(holder)
    }

    private fun <T> withSnapshot(
        hash: String,
        lastModified: String = "2099-01-01T00:00:00Z",
        builtAt: String = "2099-01-01T00:00:00Z",
        action: (File) -> T,
    ): T {
        val file = File.createTempFile("fixture-", ".db", context.cacheDir)
        try {
            fixtureStream().use { input -> file.outputStream().use { input.copyTo(it) } }
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("UPDATE meta SET value = ? WHERE key = 'data_hash'", arrayOf(hash))
                it.execSQL("UPDATE meta SET value = ? WHERE key = 'last_modified'", arrayOf(lastModified))
                it.execSQL("UPDATE meta SET value = ? WHERE key = 'built_at'", arrayOf(builtAt))
            }
            return action(file)
        } finally {
            file.delete()
        }
    }
}
