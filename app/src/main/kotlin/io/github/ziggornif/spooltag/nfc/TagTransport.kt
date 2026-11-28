package io.github.ziggornif.spooltag.nfc

import java.io.Closeable

interface TagTransport : Closeable {
    val uidLsbFirst: ByteArray
    fun transceive(cmd: ByteArray): ByteArray
    override fun close() = Unit
}
