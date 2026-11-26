package io.github.ziggornif.spooltag.nfc

import android.nfc.Tag
import android.nfc.TagLostException
import android.nfc.tech.NfcV
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

class NfcVTransport(tag: Tag) : TagTransport, Closeable {
    private val nfc = NfcV.get(tag) ?: throw UnsupportedTag(tag.techList.toList())
    override val uidLsbFirst: ByteArray = tag.id.copyOf()

    init {
        nfc.connect()
    }

    @Synchronized
    override fun transceive(cmd: ByteArray): ByteArray {
        // NfcV exposes no setTimeout. Closing from another thread cancels transceive.
        val request = Request()
        val timeout = deadlines.schedule({
            synchronized(request) {
                if (!request.finished) {
                    request.timedOut = true
                    try {
                        nfc.close()
                    } catch (_: IOException) {
                        // The controller may already have disconnected the tag.
                    }
                }
            }
        }, TRANSCEIVE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        try {
            return nfc.transceive(cmd)
        } catch (error: TagLostException) {
            throw TagConnectionLost(error)
        } finally {
            synchronized(request) {
                request.finished = true
                timeout.cancel(false)
                if (request.timedOut) throw TagConnectionLost()
            }
        }
    }

    override fun close() = nfc.close()

    private class Request(var finished: Boolean = false, var timedOut: Boolean = false)

    private companion object {
        const val TRANSCEIVE_TIMEOUT_MS = 1_000L
        val deadlines = ScheduledThreadPoolExecutor(1) { task ->
            Thread(task, "nfc-v-timeout").apply { isDaemon = true }
        }.apply { removeOnCancelPolicy = true }
    }
}

fun Tag.toTransportOrNull(): NfcVTransport? =
    if (NfcV::class.java.name in techList) NfcVTransport(this) else null
