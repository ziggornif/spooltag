package io.github.ziggornif.spooltag.nfc

interface TagTransport {
    val uidLsbFirst: ByteArray
    fun transceive(cmd: ByteArray): ByteArray
}
