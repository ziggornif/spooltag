package io.github.ziggornif.spooltag.opt.cbor

import java.io.ByteArrayOutputStream
import java.nio.charset.CharacterCodingException

enum class CborType {
    UINT, NINT, BYTES, TEXT, ARRAY, MAP, FLOAT, BOOL, NULL, BREAK, TAGGED, SIMPLE,
}

sealed interface CborValue {
    data class UInt(val value: Long) : CborValue
    data class NInt(val value: Long) : CborValue
    data class Bytes(val value: ByteArray) : CborValue
    data class Text(val value: String) : CborValue
    data class Array(val values: List<CborValue>) : CborValue
    data class Map(val entries: List<Pair<CborValue, CborValue>>) : CborValue
    data class Float(val value: Double) : CborValue
    data class Bool(val value: Boolean) : CborValue
    data object Null : CborValue
    /** The tag number is stored as an unsigned 64-bit bit pattern. */
    data class Tagged(val tag: Long, val value: CborValue) : CborValue
    data class Simple(val value: Int) : CborValue
}

class CborException(message: String) : IllegalArgumentException(message)

class CborReader(private val data: ByteArray, offset: Int = 0) {
    var position: Int = offset
        private set

    init {
        if (offset !in 0..data.size) fail("Invalid CBOR offset")
    }

    fun peekType(): CborType {
        val header = peekByte()
        if ((header and 31) in 28..30) fail("Reserved CBOR additional information")
        return when (header) {
            in 0x00..0x1f -> CborType.UINT
            in 0x20..0x3f -> CborType.NINT
            in 0x40..0x5f -> CborType.BYTES
            in 0x60..0x7f -> CborType.TEXT
            in 0x80..0x9f -> CborType.ARRAY
            in 0xa0..0xbf -> CborType.MAP
            in 0xc0..0xdb -> CborType.TAGGED
            in 0xe0..0xf3, 0xf7, 0xf8 -> CborType.SIMPLE
            0xf4, 0xf5 -> CborType.BOOL
            0xf6 -> CborType.NULL
            in 0xf9..0xfb -> CborType.FLOAT
            0xff -> CborType.BREAK
            else -> fail("Invalid CBOR header 0x${header.toString(16)}")
        }
    }

    fun readRawItem(): ByteArray {
        val start = position
        skipItem()
        return data.copyOfRange(start, position)
    }

    internal fun readRawMap(): List<Pair<ByteArray, ByteArray>> {
        if (peekType() != CborType.MAP) fail("Expected CBOR map")
        return readItems(readByte() and 31) { readRawItem() to readRawItem() }
    }

    private fun skipItem() {
        val type = peekType()
        val info = readByte() and 31
        when (type) {
            CborType.UINT, CborType.NINT -> argumentBits(info)
            CborType.TAGGED -> {
                argumentBits(info)
                skipItem()
            }
            CborType.BYTES -> {
                if (info == 31) {
                    while (!consumeBreak()) position = payloadEnd(readChunkInfo(2))
                } else {
                    position = payloadEnd(info)
                }
            }
            CborType.TEXT -> readTextString(info)
            CborType.ARRAY -> forEachItem(info) { skipItem() }
            CborType.MAP -> forEachItem(info) {
                skipItem()
                skipItem()
            }
            CborType.FLOAT -> argumentBits(info)
            CborType.SIMPLE -> if (info == 24) { readByte() } else Unit
            CborType.BOOL, CborType.NULL -> Unit
            CborType.BREAK -> fail("Unexpected CBOR break")
        }
    }

    fun readValue(): CborValue {
        val type = peekType()
        val header = readByte()
        val info = header and 31
        return when (type) {
            CborType.UINT -> CborValue.UInt(argument(info))
            CborType.NINT -> CborValue.NInt(-1L - argument(info))
            CborType.BYTES -> CborValue.Bytes(readByteString(info))
            CborType.TEXT -> CborValue.Text(readTextString(info))
            CborType.ARRAY -> CborValue.Array(readItems(info) { readValue() })
            CborType.MAP -> CborValue.Map(readItems(info) { readValue() to readValue() })
            CborType.FLOAT -> CborValue.Float(
                when (info) {
                    25 -> Half.fromHalfBits(readBits(2).toInt())
                    26 -> Float.fromBits(readBits(4).toInt()).toDouble()
                    else -> Double.fromBits(readBits(8))
                },
            )
            CborType.BOOL -> CborValue.Bool(info == 21)
            CborType.NULL -> CborValue.Null
            CborType.TAGGED -> CborValue.Tagged(argumentBits(info), readValue())
            CborType.SIMPLE -> CborValue.Simple(if (info == 24) readByte() else info)
            CborType.BREAK -> fail("Unexpected CBOR break")
        }
    }

    private fun readByteString(info: Int): ByteArray {
        if (info != 31) return readPayload(info)
        val output = ByteArrayOutputStream()
        while (!consumeBreak()) {
            val chunk = readPayload(readChunkInfo(2))
            output.write(chunk, 0, chunk.size)
        }
        return output.toByteArray()
    }

    private fun readTextString(info: Int): String {
        if (info != 31) return readUtf8(info)
        return buildString {
            while (!consumeBreak()) append(readUtf8(readChunkInfo(3)))
        }
    }

    private fun readChunkInfo(major: Int): Int {
        val header = readByte()
        val info = header and 31
        if (header ushr 5 != major || info == 31) fail("Invalid CBOR string chunk")
        return info
    }

    private fun readUtf8(info: Int): String {
        val bytes = readPayload(info)
        try {
            return bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            fail("Invalid UTF-8 in CBOR text")
        }
    }

    private fun readPayload(info: Int): ByteArray {
        val end = payloadEnd(info)
        return data.copyOfRange(position, end).also { position = end }
    }

    private fun payloadEnd(info: Int): Int {
        val count = argument(info)
        if (count > data.size - position) fail("Truncated CBOR string")
        return position + count.toInt()
    }

    private inline fun <T> readItems(info: Int, readItem: () -> T): List<T> = buildList {
        forEachItem(info) { add(readItem()) }
    }

    private inline fun forEachItem(info: Int, readItem: () -> Unit) {
        if (info == 31) {
            while (!consumeBreak()) readItem()
        } else {
            val count = argument(info)
            if (count > data.size - position) fail("Truncated CBOR container")
            repeat(count.toInt()) { readItem() }
        }
    }

    private fun consumeBreak(): Boolean {
        if (peekByte() != 0xff) return false
        position++
        return true
    }

    private fun argument(info: Int): Long {
        val value = argumentBits(info)
        if (value < 0) fail("CBOR argument exceeds the Long range")
        return value
    }

    private fun argumentBits(info: Int): Long = when (info) {
        in 0..23 -> info.toLong()
        in 24..27 -> readBits(1 shl (info - 24))
        else -> fail("Invalid CBOR argument")
    }

    private fun readBits(width: Int): Long {
        var bits = 0L
        repeat(width) { bits = (bits shl 8) or readByte().toLong() }
        return bits
    }

    private fun peekByte(): Int {
        if (position >= data.size) fail("Truncated CBOR item")
        return data[position].toInt() and 0xff
    }

    private fun readByte(): Int = peekByte().also { position++ }

    private fun fail(message: String): Nothing = throw CborException("$message at byte $position")
}
