package io.github.ziggornif.spooltag.opt.container

import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.section.SectionCodec
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import java.nio.ByteBuffer

object TagImage {
    fun initialize(
        config: SpecConfig,
        sizeBytes: Int,
        auxRegionSize: Int? = 32,
        blockSize: Int = 4,
        ndefUri: String? = null,
    ): ByteArray {
        if (sizeBytes !in 8..2040 || sizeBytes % 8 != 0) {
            throw UnsupportedTagFormat("Tag size must fit the capability container in units of 8 bytes")
        }
        require(blockSize > 0)
        if (auxRegionSize != null && auxRegionSize !in 5..512) {
            throw UnsupportedTagFormat("Auxiliary region size must be between 5 and 512 bytes")
        }

        val shortMessageSize = sizeBytes - 7 // CC, short TLV header, terminator.
        val messageSize = if (shortMessageSize <= 254) shortMessageSize else shortMessageSize - 2
        val tlv = if (messageSize <= 254) {
            byteArrayOf(0x03, messageSize.toByte())
        } else {
            byteArrayOf(0x03, 0xff.toByte(), (messageSize ushr 8).toByte(), messageSize.toByte())
        }

        val uriRecord = ndefUri?.let {
            val uriPayload = UriPrefixes.encode(it)
            ndefHeader(0x81, byteArrayOf(0x55), uriPayload.size) + uriPayload
        } ?: byteArrayOf()
        val mime = config.mimeType.encodeToByteArray()
        val shortPayloadSize = messageSize - uriRecord.size - 3 - mime.size
        val payloadSize = if (shortPayloadSize <= 255) shortPayloadSize else shortPayloadSize - 3
        if (payloadSize <= 8 || (shortPayloadSize > 255 && payloadSize <= 255)) {
            throw UnsupportedTagFormat("Cannot fit the OpenPrintTag NDEF payload in $sizeBytes bytes")
        }

        val mimeFlags = if (uriRecord.isEmpty()) 0xc2 else 0x42
        val mimeHeader = ndefHeader(mimeFlags, mime, payloadSize)
        val payloadStart = 4 + tlv.size + uriRecord.size + mimeHeader.size
        val auxOffset = auxRegionSize?.let {
            if (it > payloadSize) throw UnsupportedTagFormat("Auxiliary region is larger than the NDEF payload")
            val unaligned = payloadSize - it
            unaligned - Math.floorMod(payloadStart + unaligned, blockSize)
        }
        val metaValues = auxOffset?.let { mapOf("aux_region_offset" to FieldValue.IntV(it.toLong())) }.orEmpty()
        val meta = SectionCodec.encode(config.meta, Section(metaValues, emptyList(), emptyMap()), indefinite = false)
        val mainSize = (auxOffset ?: payloadSize) - meta.size
        val auxSize = auxOffset?.let { payloadSize - it } ?: 0
        if (mainSize !in (if (auxOffset == null) 8 else 4)..512 || auxSize > 512) {
            throw UnsupportedTagFormat("Main or auxiliary region does not fit within supported sizes")
        }

        val cc = byteArrayOf(0xe1.toByte(), 0x40, (sizeBytes / 8).toByte(), 0x01)
        return ByteBuffer.allocate(sizeBytes).apply {
            put(cc)
            put(tlv)
            put(uriRecord)
            put(mimeHeader)
            put(meta)
            put(0xa0.toByte())
            if (auxOffset != null) put(payloadStart + auxOffset, 0xa0.toByte())
            put(payloadStart + payloadSize, 0xfe.toByte())
        }.array()
    }

    private fun ndefHeader(flags: Int, type: ByteArray, payloadSize: Int): ByteArray {
        if (type.size > 255) throw UnsupportedTagFormat("NDEF type exceeds 255 bytes")
        val short = payloadSize <= 255
        return ByteBuffer.allocate((if (short) 3 else 6) + type.size).apply {
            put((flags or if (short) 0x10 else 0).toByte())
            put(type.size.toByte())
            if (short) put(payloadSize.toByte()) else putInt(payloadSize)
            put(type)
        }.array()
    }
}

internal object UriPrefixes {
    private val prefixes = listOf(
        "", "http://www.", "https://www.", "http://", "https://", "tel:", "mailto:", "ftp://anonymous:anonymous@",
        "ftp://ftp.", "ftps://", "sftp://", "smb://", "nfs://", "ftp://", "dav://", "news:", "telnet://",
        "imap:", "rtsp://", "urn:", "pop:", "sip:", "sips:", "tftp:", "btspp://", "btl2cap://", "btgoep://",
        "tcpobex://", "irdaobex://", "file://", "urn:epc:id:", "urn:epc:tag:", "urn:epc:pat:", "urn:epc:raw:",
        "urn:epc:", "urn:nfc:",
    )

    fun encode(uri: String): ByteArray {
        val code = prefixes.indices.filter { uri.startsWith(prefixes[it]) }.maxBy { prefixes[it].length }
        return byteArrayOf(code.toByte()) + uri.substring(prefixes[code].length).encodeToByteArray()
    }

    fun decode(payload: ByteArray): String {
        val code = payload.firstOrNull()?.toInt()?.and(0xff)
        val prefix = code?.let(prefixes::getOrNull) ?: throw UnsupportedTagFormat("Invalid NDEF URI identifier")
        return prefix + payload.decodeToString(startIndex = 1)
    }
}
