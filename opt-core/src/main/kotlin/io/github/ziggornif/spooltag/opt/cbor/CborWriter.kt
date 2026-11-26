package io.github.ziggornif.spooltag.opt.cbor

import java.io.ByteArrayOutputStream
import kotlin.math.abs

sealed interface CompactNumber {
    data class IntNum(val value: Long) : CompactNumber
    data class F16(val value: Double) : CompactNumber
    data class F32(val value: Double) : CompactNumber
    data class F64(val value: Double) : CompactNumber
}

fun compactNumber(v: Double): CompactNumber {
    // Long.MAX_VALUE rounds up when converted to Double, so the upper bound is exclusive.
    if (v >= Long.MIN_VALUE.toDouble() && v < Long.MAX_VALUE.toDouble() && v == Math.rint(v)) {
        return CompactNumber.IntNum(v.toLong())
    }
    val half = Half.fromHalfBits(Half.toHalfBits(v))
    if (abs(v - half) < 0.001) return CompactNumber.F16(half)
    val single = v.toFloat().toDouble()
    if (abs(v - single) < 0.001) return CompactNumber.F32(single)
    return CompactNumber.F64(v)
}

fun canonicalOrder(entries: List<Pair<ByteArray, ByteArray>>): List<Pair<ByteArray, ByteArray>> =
    entries.sortedWith { (left, _), (right, _) ->
        val lengthOrder = left.size.compareTo(right.size)
        if (lengthOrder != 0) return@sortedWith lengthOrder
        for (index in left.indices) {
            val byteOrder = (left[index].toInt() and 0xff).compareTo(right[index].toInt() and 0xff)
            if (byteOrder != 0) return@sortedWith byteOrder
        }
        0
    }

class CborWriter {
    private val output = ByteArrayOutputStream()
    private val indefiniteContainers = ArrayDeque<Boolean>()

    fun uint(v: Long) {
        require(v >= 0) { "Unsigned CBOR integer must be nonnegative" }
        argument(0, v)
    }

    fun int(v: Long) {
        if (v >= 0) uint(v) else argument(1, -1L - v)
    }

    fun bytes(b: ByteArray) {
        argument(2, b.size.toLong())
        raw(b)
    }

    fun text(s: String) {
        val encoded = s.encodeToByteArray(throwOnInvalidSequence = true)
        argument(3, encoded.size.toLong())
        raw(encoded)
    }

    fun bool(b: Boolean) {
        output.write(if (b) 0xf5 else 0xf4)
    }

    fun raw(b: ByteArray) {
        output.write(b, 0, b.size)
    }

    fun number(v: Double) {
        when (val compact = compactNumber(v)) {
            is CompactNumber.IntNum -> int(compact.value)
            is CompactNumber.F16 -> writeFloat(compact.value)
            is CompactNumber.F32 -> writeFloat(compact.value)
            is CompactNumber.F64 -> writeFloat(compact.value)
        }
    }

    fun beginArray(size: Int?) = beginContainer(4, size)

    fun beginMap(size: Int?) = beginContainer(5, size)

    fun end() {
        check(indefiniteContainers.isNotEmpty()) { "No CBOR container to end" }
        if (indefiniteContainers.removeLast()) output.write(0xff)
    }

    fun toByteArray(): ByteArray = output.toByteArray()

    private fun beginContainer(major: Int, size: Int?) {
        if (size == null) {
            output.write((major shl 5) or 31)
        } else {
            require(size >= 0) { "CBOR container size must be nonnegative" }
            argument(major, size.toLong())
        }
        indefiniteContainers.addLast(size == null)
    }

    private fun argument(major: Int, value: Long) {
        val prefix = major shl 5
        when {
            value < 24 -> output.write(prefix or value.toInt())
            value <= 0xff -> writeBits(prefix or 24, value, 1)
            value <= 0xffff -> writeBits(prefix or 25, value, 2)
            value <= 0xffffffff -> writeBits(prefix or 26, value, 4)
            else -> writeBits(prefix or 27, value, 8)
        }
    }

    private fun writeFloat(value: Double) {
        val half = Half.toHalfBits(value)
        val single = value.toFloat()
        when {
            value.isNaN() || Half.fromHalfBits(half) == value ->
                writeBits(0xf9, half.toLong(), 2)
            single.toDouble() == value -> writeBits(0xfa, single.toRawBits().toLong(), 4)
            else -> writeBits(0xfb, value.toRawBits(), 8)
        }
    }

    private fun writeBits(header: Int, bits: Long, width: Int) {
        output.write(header)
        for (byteIndex in width - 1 downTo 0) {
            output.write((bits ushr (byteIndex * 8)).toInt())
        }
    }
}
