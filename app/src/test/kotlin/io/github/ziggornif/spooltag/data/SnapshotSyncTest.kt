package io.github.ziggornif.spooltag.data

import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Instant
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SnapshotSyncTest : SnapshotFixture() {
    private val server = MockWebServer()
    private lateinit var sync: SnapshotSync
    private lateinit var old: SnapshotInfo

    @Before fun startServer() {
        server.start()
        sync = SnapshotSync(holder, OkHttpClient(), server.url("/").toString())
        old = holder.info()
    }

    @After fun stopServer() {
        server.close()
    }

    @Test fun syncSwapsOnNewHash() {
        val bytes = newSnapshot()
        enqueueManifest(bytes)
        enqueueDownload(bytes)
        assertEquals(SyncOutcome.Updated, runSync())
        assertEquals("new-hash", holder.info().dataHash)
        DatabaseHolder(context, ::fixtureFreshness, ::fixtureStream).use { assertEquals("new-hash", it.info().dataHash) }
        assertSearchWorks()
    }

    @Test fun syncSwapWorksTwiceInARow() {
        for ((index, hash) in listOf("first-hash", "second-hash").withIndex()) {
            val lastModified = old.lastModified.plusSeconds(index + 1L)
            val bytes = newSnapshot(hash = hash, lastModified = lastModified)
            enqueueManifest(bytes, hash = hash, lastModified = lastModified)
            enqueueDownload(bytes)
            assertEquals(SyncOutcome.Updated, runSync())
            assertEquals(hash, holder.info().dataHash)
            assertSearchWorks()
        }
    }

    @Test fun syncMoveFailureKeepsOldSnapshot() {
        holder.close()
        holder = DatabaseHolder(context, ::fixtureFreshness, ::fixtureStream) { source, target, options ->
            if (source.fileName.toString().startsWith("incoming-")) {
                throw AccessDeniedException(target.toString())
            }
            Files.move(source, target, *options)
        }
        repository = MaterialRepository(holder)
        sync = SnapshotSync(holder, OkHttpClient(), server.url("/").toString())
        val bytes = newSnapshot()
        enqueueManifest(bytes)
        enqueueDownload(bytes)

        assertFailedWith("materials.db")
    }

    @Test fun syncUpToDate() {
        enqueueManifest(hash = old.dataHash, lastModified = old.lastModified)
        assertEquals(SyncOutcome.UpToDate, runSync())
        assertEquals(1, server.requestCount)
        assertEquals(old, holder.info())
    }

    @Test fun syncSkipsDownloadWhenRemoteDataNotNewer() {
        enqueueManifest(lastModified = old.lastModified.minusSeconds(1))
        enqueueManifest(lastModified = old.lastModified, builtAt = old.builtAt)
        repeat(2) { assertEquals(SyncOutcome.UpToDate, runSync()) }
        assertEquals(2, server.requestCount)
        assertOldSnapshot()
    }

    @Test fun syncRejectsOlderDownloadedSnapshot() {
        val bytes = newSnapshot(lastModified = old.lastModified.minusSeconds(1))
        for (manifestDate in listOf(null, old.lastModified.plusSeconds(1))) {
            enqueueManifest(bytes, lastModified = manifestDate)
            enqueueDownload(bytes)
            assertEquals(SyncOutcome.UpToDate, runSync())
            assertOldSnapshot()
        }
        assertEquals(4, server.requestCount)
    }

    @Test fun syncAcceptsSameDataRebuiltLater() {
        val builtAt = old.builtAt.plusSeconds(1)
        val bytes = newSnapshot(lastModified = old.lastModified, builtAt = builtAt)
        enqueueManifest(bytes, lastModified = old.lastModified, builtAt = builtAt)
        enqueueDownload(bytes)
        assertEquals(SyncOutcome.Updated, runSync())
        assertEquals(old.lastModified, holder.info().lastModified)
        assertEquals(builtAt, holder.info().builtAt)
        assertEquals("new-hash", holder.info().dataHash)
    }

    @Test fun syncBadSha256KeepsOld() {
        val bytes = newSnapshot()
        enqueueManifest(bytes, sha = "0".repeat(64))
        enqueueDownload(bytes)
        assertFailedWith("SHA-256")
    }

    @Test fun syncTruncatedKeepsOld() {
        val bytes = newSnapshot()
        enqueueManifest(bytes)
        enqueueDownload(bytes.copyOf(bytes.size / 2))
        assertFailedWith("size")
    }

    @Test fun syncSchema2Incompatible() {
        enqueueManifest(schema = 2)
        assertEquals(SyncOutcome.Incompatible, runSync())
        assertEquals(1, server.requestCount)
        assertOldSnapshot()
    }

    @Test fun syncRejectsSQLiteSchemaMismatch() {
        val bytes = newSnapshot(sqliteVersion = 2)
        enqueueManifest(bytes)
        enqueueDownload(bytes)
        assertFailedWith("SQLite schema version 2")
    }

    @Test fun sync404Failed() {
        server.enqueue(MockResponse(code = 404))
        val before = Instant.now().toEpochMilli()
        assertFailedWith("404")
        val reloaded = SnapshotSync(holder, OkHttpClient(), server.url("/").toString())
        assertEquals(sync.lastOutcome(), reloaded.lastOutcome())
        assertTrue(checkNotNull(reloaded.lastAttempt()).toEpochMilli() in before..Instant.now().toEpochMilli())
    }

    private fun assertFailedWith(message: String) {
        val outcome = runSync()
        assertTrue(outcome.toString(), outcome is SyncOutcome.Failed && outcome.reason.contains(message))
        assertOldSnapshot()
    }

    private fun assertOldSnapshot() {
        assertEquals(old, holder.info())
        assertSearchWorks()
    }

    private fun assertSearchWorks() {
        assertTrue(repository.materials(null, "asa").any { it.slug == ASA })
    }

    private fun runSync(): SyncOutcome = runBlocking {
        sync.syncNow().also { assertEquals(it, sync.lastOutcome()) }
    }

    private fun enqueueManifest(
        bytes: ByteArray = byteArrayOf(),
        schema: Int = 1,
        hash: String = "new-hash",
        sha: String = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString(),
        lastModified: Instant? = old.lastModified.plusSeconds(1),
        builtAt: Instant = Instant.parse("2099-01-01T00:00:00Z"),
    ) {
        val body = JSONObject().put("schema_version", schema).put("data_hash", hash)
            .put("built_at", builtAt.toString()).put("sha256", sha)
            .put("size", bytes.size).put("file", "materials.db.gz")
        lastModified?.let { body.put("last_modified", it.toString()) }
        server.enqueue(MockResponse(body = body.toString()))
    }

    private fun enqueueDownload(bytes: ByteArray) {
        server.enqueue(MockResponse.Builder().body(Buffer().write(bytes)).build())
    }

    private fun newSnapshot(
        sqliteVersion: Int = 1,
        hash: String = "new-hash",
        lastModified: Instant = old.lastModified.plusSeconds(1),
        builtAt: Instant = Instant.parse("2099-01-01T00:00:00Z"),
    ): ByteArray {
        val file = File.createTempFile("fixture-", ".db", context.cacheDir)
        try {
            fixtureStream().use { input -> file.outputStream().use { input.copyTo(it) } }
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.version = sqliteVersion
                db.execSQL("UPDATE meta SET value = ? WHERE key = 'data_hash'", arrayOf(hash))
                db.execSQL("UPDATE meta SET value = ? WHERE key = 'built_at'", arrayOf(builtAt.toString()))
                db.execSQL("UPDATE meta SET value = ? WHERE key = 'last_modified'", arrayOf(lastModified.toString()))
            }
            return ByteArrayOutputStream().also { bytes ->
                GZIPOutputStream(bytes).use { gzip -> file.inputStream().use { it.copyTo(gzip) } }
            }.toByteArray()
        } finally {
            file.delete()
        }
    }
}
