package io.github.ziggornif.spooltag.opt.cbor

import java.io.File
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class CborTest {
    @Test
    fun numberDensity() {
        assertEncoding("f93cf6") { number(1.24) }
    }

    @Test
    fun numberLab() {
        assertEncoding("831832fa4134cccdfa43014ccd") {
            beginArray(3)
            number(50.0)
            number(11.3)
            number(129.3)
            end()
        }
    }

    @Test
    fun uintSizes() {
        assertEncoding("17") { uint(23) }
        assertEncoding("1818") { uint(24) }
        assertEncoding("1903e8") { uint(1000) }
        assertEncoding("1b000007d0fcab45f9") { uint(8594173675001) }
    }

    @Test
    fun indefiniteArray() {
        assertEncoding("9f171924d5ff") {
            beginArray(null)
            uint(23)
            uint(9429)
            end()
        }
    }

    @Test
    fun canonicalOrderSortsByLengthThenBytes() {
        val entries = listOf("19ffff", "181b", "08", "181c").map {
            it.hexToByteArray() to byteArrayOf()
        }
        assertEquals(
            listOf("08", "181b", "181c", "19ffff"),
            canonicalOrder(entries).map { it.first.toHexString() },
        )
    }

    @Test
    fun readRawItemReturnsExactBytes() {
        val encoded = "fb4014666666666666".hexToByteArray()
        val reader = CborReader(encoded)
        assertArrayEquals(encoded, reader.readRawItem())
        assertEquals(9, reader.position)
    }

    @Test
    fun readerHandlesIndefiniteMapAndTrailingZeros() {
        val main = File(System.getProperty("spec.dir"), "tests/encode_decode/01_info.yaml")
            .readText().substringAfter("\nraw_data:\n").lineSequence()
            .first { it.startsWith("  main: ") }.substringAfter(": ")
        val reader = CborReader(main.hexToByteArray())
        val map = reader.readValue() as CborValue.Map
        assertEquals(28, map.entries.size)
        assertEquals(176, reader.position)
    }

    @Test
    fun halfRoundTrip() {
        assertEquals(1.240234375, Half.fromHalfBits(Half.toHalfBits(1.24)))
    }

    @Test
    fun readRawItemSkipsTaggedValue() {
        val encoded = "c11a68d3c7d7".hexToByteArray()
        val reader = CborReader(encoded)
        assertEquals(CborType.TAGGED, reader.peekType())
        assertArrayEquals(encoded, reader.readRawItem())
        assertEquals(6, reader.position)
        assertEquals(CborValue.Tagged(1, CborValue.UInt(1758709719)), CborReader(encoded).readValue())
    }

    @Test
    fun readRawItemSkipsSimpleValues() {
        for ((hex, value) in listOf("e0" to 0, "f3" to 19, "f7" to 23, "f820" to 32)) {
            val encoded = hex.hexToByteArray()
            val reader = CborReader(encoded)
            assertEquals(CborType.SIMPLE, reader.peekType())
            assertArrayEquals(encoded, reader.readRawItem())
            assertEquals(encoded.size, reader.position)
            assertEquals(CborValue.Simple(value), CborReader(encoded).readValue())
        }
    }

    @Test
    fun reservedInfoRejected() {
        for (major in 0..7) {
            for (info in 28..30) {
                val reader = CborReader(byteArrayOf(((major shl 5) or info).toByte()))
                assertThrows(CborException::class.java) { reader.readValue() }
            }
        }
    }

    @Test
    fun readRawItemSkipsUint64AboveLongMax() {
        for (hex in listOf("1bffffffffffffffff", "3bffffffffffffffff", "811bffffffffffffffff")) {
            val encoded = hex.hexToByteArray()
            val reader = CborReader(encoded + byteArrayOf(0))
            assertArrayEquals(encoded, reader.readRawItem())
            assertEquals(encoded.size, reader.position)
            assertEquals(CborValue.UInt(0), reader.readValue())
            assertThrows(CborException::class.java) { CborReader(encoded).readValue() }
        }
    }

    private fun assertEncoding(hex: String, write: CborWriter.() -> Unit) {
        assertArrayEquals(hex.hexToByteArray(), CborWriter().apply(write).toByteArray())
    }
}
