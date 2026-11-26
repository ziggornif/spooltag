package io.github.ziggornif.spooltag.opt.container

import io.github.ziggornif.spooltag.opt.section.DecodedSection
import io.github.ziggornif.spooltag.opt.section.Section
import io.github.ziggornif.spooltag.opt.section.SectionCodec
import io.github.ziggornif.spooltag.opt.spec.FieldSet
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.spec.SpecConfig

class UnsupportedTagFormat(message: String) : IllegalArgumentException(message)
class NoOptRecord : IllegalArgumentException("No OpenPrintTag NDEF record found")
class EncodedTooLarge(val region: String, val encoded: Int, val available: Int) :
    IllegalArgumentException("$region section encodes to $encoded bytes, but only $available bytes are available")

data class RegionRef(val absoluteOffset: Int, val size: Int) {
    internal val end: Int get() = absoluteOffset + size
}

class OptRecord private constructor(
    val image: ByteArray,
    val payloadOffset: Int,
    val main: RegionRef,
    val aux: RegionRef?,
    val uri: String?,
    private val config: SpecConfig,
) {
    fun readMain(): DecodedSection = read(main, config.main)
    fun readAux(): DecodedSection? = aux?.let { read(it, config.aux) }

    fun withMain(section: Section): OptRecord =
        withImage(image.copyOf().apply { write(main, "main", SectionCodec.encode(config.main, section)) })

    fun withAux(section: Section): OptRecord {
        val region = aux ?: throw UnsupportedTagFormat("Tag has no auxiliary region")
        return withImage(image.copyOf().apply { write(region, "aux", SectionCodec.encode(config.aux, section)) })
    }

    fun reused(newMain: Section): OptRecord = withImage(image.copyOf().apply {
        write(main, "main", SectionCodec.encode(config.main, newMain))
        aux?.let { write(it, "aux", byteArrayOf(0xa0.toByte())) }
    })

    private fun read(region: RegionRef, fields: FieldSet): DecodedSection =
        SectionCodec.decode(fields, image.copyOfRange(region.absoluteOffset, region.end))

    private fun withImage(updated: ByteArray): OptRecord =
        OptRecord(updated, payloadOffset, main, aux, uri, config)

    private fun ByteArray.write(region: RegionRef, name: String, data: ByteArray) {
        if (data.size > region.size) throw EncodedTooLarge(name, data.size, region.size)
        fill(0, region.absoluteOffset, region.end)
        data.copyInto(this, region.absoluteOffset)
    }

    companion object {
        fun parse(image: ByteArray, config: SpecConfig): OptRecord {
            if (image.size < 4 || image[0] != 0xe1.toByte()) {
                throw UnsupportedTagFormat("Expected a four-byte NFC-V capability container")
            }
            val tlvs = ImageCursor(image, 4, image.size)
            while (tlvs.hasRemaining) {
                val tag = tlvs.readByte()
                if (tag == 0x00) continue
                if (tag == 0xfe) break
                val length = tlvs.readByte().let { if (it == 0xff) tlvs.readLength(2) else it }
                val start = tlvs.take(length)
                if (tag == 0x03) {
                    parseNdef(image, start, length, config)?.let { return it }
                }
            }
            throw NoOptRecord()
        }

        private fun parseNdef(image: ByteArray, start: Int, length: Int, config: SpecConfig): OptRecord? {
            val cursor = ImageCursor(image, start, start + length)
            val mime = config.mimeType.encodeToByteArray()
            var payload: RegionRef? = null
            var uri: String? = null
            while (cursor.hasRemaining) {
                val first = cursor.position == start
                val flags = cursor.readByte()
                if (flags and 0x20 != 0) throw UnsupportedTagFormat("Chunked NDEF records are unsupported")
                if ((flags and 0x80 != 0) != first) throw UnsupportedTagFormat("Invalid NDEF message-begin flag")
                val typeLength = cursor.readByte()
                val payloadLength = cursor.readLength(if (flags and 0x10 != 0) 1 else 4)
                val idLength = if (flags and 0x08 != 0) cursor.readByte() else 0
                val typeStart = cursor.take(typeLength)
                cursor.take(idLength)
                val payloadStart = cursor.take(payloadLength)
                val tnf = flags and 0x07
                if (tnf == 1 && typeLength == 1 && image[typeStart] == 0x55.toByte() && uri == null) {
                    uri = UriPrefixes.decode(image.copyOfRange(payloadStart, payloadStart + payloadLength))
                }
                if (tnf == 2 && payload == null && typeLength == mime.size &&
                    image.copyOfRange(typeStart, typeStart + typeLength).contentEquals(mime)
                ) {
                    payload = RegionRef(payloadStart, payloadLength)
                }
                if ((flags and 0x40 != 0) == cursor.hasRemaining) {
                    throw UnsupportedTagFormat("Invalid NDEF message-end flag")
                }
            }
            return payload?.let { layout(image, it, uri, config) }
        }

        private fun layout(image: ByteArray, payload: RegionRef, uri: String?, config: SpecConfig): OptRecord {
            val metadata = SectionCodec.decode(config.meta, image.copyOfRange(payload.absoluteOffset, payload.end))
            if (metadata.corrupt || metadata.invalidKeys.isNotEmpty()) {
                throw UnsupportedTagFormat("Invalid OpenPrintTag metadata")
            }
            fun value(name: String): Int? {
                val number = (metadata.section.values[name] as? FieldValue.IntV)?.value ?: return null
                if (number !in 0L..payload.size.toLong()) throw UnsupportedTagFormat("Invalid metadata field $name")
                return number.toInt()
            }

            val mainOffset = value("main_region_offset") ?: metadata.usedSize
            val auxOffset = value("aux_region_offset")
            val auxSize = value("aux_region_size")
            if (auxSize != null && auxOffset == null) {
                throw UnsupportedTagFormat("Auxiliary region size requires an offset")
            }
            if (mainOffset == auxOffset) throw UnsupportedTagFormat("OpenPrintTag regions overlap")
            val stops = listOfNotNull(mainOffset, auxOffset, payload.size).sorted()
            if (stops.first() > 512) throw UnsupportedTagFormat("Metadata region exceeds 512 bytes")

            fun region(offset: Int, size: Int?): RegionRef {
                val stop = stops.firstOrNull { it > offset } ?: payload.size
                val available = stop - offset
                val allocation = size ?: available
                if (offset < metadata.usedSize || allocation !in 1..minOf(512, available)) {
                    throw UnsupportedTagFormat("OpenPrintTag region is out of bounds or overlaps another region")
                }
                return RegionRef(payload.absoluteOffset + offset, allocation)
            }

            val main = region(mainOffset, value("main_region_size"))
            val aux = auxOffset?.let { region(it, auxSize) }
            return OptRecord(image.copyOf(), payload.absoluteOffset, main, aux, uri, config)
        }
    }
}

private class ImageCursor(private val image: ByteArray, start: Int, private val end: Int) {
    var position: Int = start
        private set
    val hasRemaining: Boolean get() = position < end

    fun take(length: Int): Int {
        if (length < 0 || length > end - position) throw UnsupportedTagFormat("Truncated TLV or NDEF record")
        val start = position
        position += length
        return start
    }

    fun readByte(): Int = image[take(1)].toInt() and 0xff

    fun readLength(bytes: Int): Int {
        var length = 0L
        repeat(bytes) { length = (length shl 8) or readByte().toLong() }
        if (length > Int.MAX_VALUE) throw UnsupportedTagFormat("NDEF payload length is out of range")
        return length.toInt()
    }
}
