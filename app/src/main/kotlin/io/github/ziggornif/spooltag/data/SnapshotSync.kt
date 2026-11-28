package io.github.ziggornif.spooltag.data

import android.content.Context
import io.github.ziggornif.spooltag.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.util.zip.GZIPInputStream

sealed interface SyncOutcome {
    data object Updated : SyncOutcome
    data object UpToDate : SyncOutcome
    data object Incompatible : SyncOutcome
    data class Failed(val reason: String) : SyncOutcome
}

class SnapshotSync(
    private val holder: DatabaseHolder,
    private val http: OkHttpClient,
    baseUrl: String = BuildConfig.SNAPSHOT_BASE_URL,
) {
    private val base = (baseUrl.trimEnd('/') + "/").toHttpUrl()
    private val preferences = holder.context.getSharedPreferences("snapshot-sync", Context.MODE_PRIVATE)

    suspend fun syncNow(): SyncOutcome = withContext(Dispatchers.IO) {
        holder.syncMutex.withLock {
            val attemptedAt = Instant.now()
            val outcome = try {
                fetchSnapshot()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                SyncOutcome.Failed(failure.message ?: failure.javaClass.simpleName)
            }
            persist(outcome, attemptedAt)
            outcome
        }
    }

    fun lastOutcome(): SyncOutcome? = when (preferences.getString("outcome", null)) {
        "updated" -> SyncOutcome.Updated
        "up_to_date" -> SyncOutcome.UpToDate
        "incompatible" -> SyncOutcome.Incompatible
        "failed" -> SyncOutcome.Failed(preferences.getString("reason", "").orEmpty())
        else -> null
    }

    fun lastAttempt(): Instant? = preferences.getLong("attempted_at", Long.MIN_VALUE)
        .takeUnless { it == Long.MIN_VALUE }?.let(Instant::ofEpochMilli)

    private suspend fun fetchSnapshot(): SyncOutcome {
        val manifest = get("snapshot.json") { JSONObject(it.string()) }
        if (manifest.getInt("schema_version") != SNAPSHOT_SCHEMA_VERSION) return SyncOutcome.Incompatible
        val hash = manifest.getString("data_hash")
        if (manifest.has("last_modified")) {
            val candidate = SnapshotFreshness(
                Instant.parse(manifest.getString("last_modified")),
                hash,
                Instant.parse(manifest.getString("built_at")),
            )
            if (!candidate.isNewerThan(holder.info().freshness)) return SyncOutcome.UpToDate
        }

        val name = manifest.getString("file")
        require(name.matches(Regex("[a-zA-Z0-9_-]+(?:\\.[a-zA-Z0-9_-]+)*\\.gz"))) { "Invalid snapshot filename" }
        val size = manifest.getLong("size")
        val sha256 = manifest.getString("sha256")
        require(size > 0 && sha256.matches(Regex("[a-fA-F0-9]{64}"))) { "Invalid snapshot size or SHA-256" }

        val compressed = File.createTempFile("snapshot-", ".gz", holder.context.cacheDir)
        try {
            download(name, compressed, size, sha256)
            val expanded = File.createTempFile("snapshot-", ".db", holder.context.cacheDir)
            try {
                GZIPInputStream(compressed.inputStream().buffered()).use { input ->
                    expanded.outputStream().buffered().use { input.copyTo(it) }
                }
                currentCoroutineContext().ensureActive()
                return if (holder.swap(expanded, expectedHash = hash)) SyncOutcome.Updated else SyncOutcome.UpToDate
            } finally {
                expanded.delete()
            }
        } finally {
            compressed.delete()
        }
    }

    private fun download(name: String, target: File, size: Long, sha256: String) {
        val digest = MessageDigest.getInstance("SHA-256")
        get(name) { body ->
            require(body.contentLength() == -1L || body.contentLength() == size) { "Snapshot size mismatch" }
            body.byteStream().use { input ->
                target.outputStream().buffered().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= size) { "Snapshot size mismatch" }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                    require(total == size) { "Snapshot size mismatch" }
                }
            }
        }
        require(digest.digest().toHexString().equals(sha256, ignoreCase = true)) { "Snapshot SHA-256 mismatch" }
    }

    private fun <T> get(name: String, read: (ResponseBody) -> T): T {
        val request = Request.Builder().url(base.newBuilder().addPathSegment(name).build()).build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $name")
            read(response.body)
        }
    }

    private fun persist(outcome: SyncOutcome, attemptedAt: Instant) {
        val status = when (outcome) {
            SyncOutcome.Updated -> "updated"
            SyncOutcome.UpToDate -> "up_to_date"
            SyncOutcome.Incompatible -> "incompatible"
            is SyncOutcome.Failed -> "failed"
        }
        preferences.edit()
            .putString("outcome", status)
            .putLong("attempted_at", attemptedAt.toEpochMilli())
            .putString("reason", (outcome as? SyncOutcome.Failed)?.reason)
            .apply()
    }
}
