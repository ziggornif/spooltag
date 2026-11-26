package io.github.ziggornif.spooltag.opt.section

import io.github.ziggornif.spooltag.opt.cbor.CborException
import io.github.ziggornif.spooltag.opt.cbor.CborReader
import io.github.ziggornif.spooltag.opt.cbor.CborValue
import io.github.ziggornif.spooltag.opt.cbor.CborWriter
import io.github.ziggornif.spooltag.opt.cbor.canonicalOrder
import io.github.ziggornif.spooltag.opt.spec.FieldDef
import io.github.ziggornif.spooltag.opt.spec.FieldSet
import io.github.ziggornif.spooltag.opt.spec.FieldType
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.opt.toBytes
import io.github.ziggornif.spooltag.opt.uuidFromBytes
import java.nio.charset.CharacterCodingException

data class RawEntry(val key: ByteArray, val value: ByteArray) {
    override fun equals(other: Any?): Boolean =
        other is RawEntry && key.contentEquals(other.key) && value.contentEquals(other.value)

    override fun hashCode(): Int = 31 * key.contentHashCode() + value.contentHashCode()
}

data class Section(
    val values: Map<String, FieldValue>,
    val unknown: List<RawEntry>,
    val untouchedRaw: Map<String, RawEntry>,
)

data class DecodedSection(
    val section: Section,
    val usedSize: Int,
    val invalidKeys: List<Int>,
    val corrupt: Boolean = false,
)

class FieldValidationException(val fieldName: String, val reason: String) :
    IllegalArgumentException("$fieldName: $reason")

object SectionCodec {
    fun decode(fields: FieldSet, region: ByteArray): DecodedSection {
        val reader = CborReader(region)
        val entries = try {
            reader.readRawMap()
        } catch (_: CborException) {
            return DecodedSection(Section(emptyMap(), emptyList(), emptyMap()), 0, emptyList(), corrupt = true)
        }

        val values = mutableMapOf<String, FieldValue>()
        val unknown = mutableListOf<RawEntry>()
        val untouchedRaw = mutableMapOf<String, RawEntry>()
        val invalidKeys = mutableListOf<Int>()
        for ((key, bytes) in entries) {
            val raw = RawEntry(key, bytes)
            val field = fields.fieldForRawKey(key)
            if (field == null) {
                unknown.add(raw)
                continue
            }

            val value = field.decodeValue(bytes)
            if (value == null) {
                unknown.add(raw)
                invalidKeys.add(field.key)
            } else {
                values[field.name] = value
                untouchedRaw[field.name] = raw
            }
        }
        return DecodedSection(Section(values, unknown, untouchedRaw), reader.position, invalidKeys)
    }

    fun encode(fields: FieldSet, section: Section, indefinite: Boolean = true): ByteArray {
        val entries = section.values.map { (name, value) ->
            val field = fields.byName(name) ?: throw FieldValidationException(name, "Unknown field")
            val raw = section.untouchedRaw[name]
            if (raw != null && fields.fieldForRawKey(raw.key) == field && field.decodeValue(raw.value) == value) {
                raw.key to raw.value
            } else {
                val key = CborWriter().apply { int(field.key.toLong()) }.toByteArray()
                val encoded = CborWriter().apply { writeField(field, value, indefinite) }.toByteArray()
                key to encoded
            }
        } + section.unknown.filter { entry ->
            fields.fieldForRawKey(entry.key)?.name !in section.values
        }.map { it.key to it.value }

        return CborWriter().apply {
            beginMap(if (indefinite) null else entries.size)
            for ((key, value) in canonicalOrder(entries)) {
                raw(key)
                raw(value)
            }
            end()
        }.toByteArray()
    }

    private fun FieldSet.fieldForRawKey(bytes: ByteArray): FieldDef? {
        val key = readTypedItem(bytes)?.integer() ?: return null
        return if (key == key.toInt().toLong()) byKey(key.toInt()) else null
    }

    private fun FieldDef.decodeValue(bytes: ByteArray): FieldValue? {
        val value = readTypedItem(bytes) ?: return null
        return when (type) {
            FieldType.BOOL -> (value as? CborValue.Bool)?.let { FieldValue.Bool(it.value) }
            FieldType.INT -> value.integer()?.let(FieldValue::IntV)
            FieldType.NUMBER -> value.number()?.let(FieldValue::Num)
            FieldType.STRING -> (value as? CborValue.Text)?.value
                ?.takeIf { fits(it.encodeToByteArray().size) }?.let(FieldValue::Str)
            FieldType.ENUM -> value.enumKey()?.let(FieldValue::EnumV)
            FieldType.ENUM_ARRAY -> {
                val items = (value as? CborValue.Array)?.values ?: return null
                if (!fits(items.size)) return null
                FieldValue.EnumArr(items.map { it.enumKey() ?: return null })
            }
            FieldType.TIMESTAMP -> value.integer()?.let(FieldValue::Timestamp)
            FieldType.COLOR_RGBA -> (value as? CborValue.Bytes)?.value
                ?.takeIf { it.size in 3..4 }?.let(FieldValue::Rgba)
            FieldType.COLOR_LAB -> {
                val items = (value as? CborValue.Array)?.values ?: return null
                if (items.size != 3) return null
                val (l, a, b) = items.map { it.number() ?: return null }
                FieldValue.Lab(l, a, b)
            }
            FieldType.UUID -> (value as? CborValue.Bytes)?.value
                ?.takeIf { it.size == 16 }?.let { FieldValue.UuidV(uuidFromBytes(it)) }
        }
    }

    private fun readTypedItem(bytes: ByteArray): CborValue? = try {
        val reader = CborReader(bytes)
        reader.readValue().takeIf { reader.position == bytes.size }
    } catch (_: CborException) {
        null
    }

    private fun CborValue.integer(): Long? = when (this) {
        is CborValue.UInt -> value
        is CborValue.NInt -> value
        else -> null
    }

    private fun CborValue.number(): Double? =
        (this as? CborValue.Float)?.value ?: integer()?.toDouble()

    private fun CborValue.enumKey(): Int? =
        integer()?.takeIf { it in 0..65535 }?.toInt()

    private fun FieldDef.fits(length: Int): Boolean = maxLength?.let { length <= it } ?: true

    private fun CborWriter.writeField(field: FieldDef, value: FieldValue, indefinite: Boolean) {
        fun invalid(reason: String): Nothing = throw FieldValidationException(field.name, reason)
        fun wrongType(): Nothing = invalid("Expected ${field.type}")
        fun checkLength(length: Int, unit: String) {
            if (!field.fits(length)) invalid("Maximum length is ${field.maxLength} $unit, got $length")
        }
        fun writeEnum(item: Int) {
            if (item !in 0..65535) invalid("Enum key $item is outside 0..65535")
            uint(item.toLong())
        }

        when (field.type) {
            FieldType.BOOL -> bool((value as? FieldValue.Bool ?: wrongType()).value)
            FieldType.INT -> int((value as? FieldValue.IntV ?: wrongType()).value)
            FieldType.NUMBER -> number((value as? FieldValue.Num ?: wrongType()).value)
            FieldType.STRING -> {
                val text = (value as? FieldValue.Str ?: wrongType()).value
                val length = try {
                    text.encodeToByteArray(throwOnInvalidSequence = true).size
                } catch (_: CharacterCodingException) {
                    invalid("String cannot be encoded as UTF-8")
                }
                checkLength(length, "UTF-8 bytes")
                text(text)
            }
            FieldType.ENUM -> writeEnum((value as? FieldValue.EnumV ?: wrongType()).value)
            FieldType.ENUM_ARRAY -> {
                val items = (value as? FieldValue.EnumArr ?: wrongType()).values
                checkLength(items.size, "items")
                beginArray(if (indefinite) null else items.size)
                items.forEach(::writeEnum)
                end()
            }
            FieldType.TIMESTAMP -> int((value as? FieldValue.Timestamp ?: wrongType()).value)
            FieldType.COLOR_RGBA -> {
                val color = (value as? FieldValue.Rgba ?: wrongType()).value
                if (color.size !in 3..4) invalid("Expected 3 or 4 color bytes")
                bytes(color)
            }
            FieldType.COLOR_LAB -> {
                val (l, a, b) = value as? FieldValue.Lab ?: wrongType()
                beginArray(3)
                number(l)
                number(a)
                number(b)
                end()
            }
            FieldType.UUID -> bytes((value as? FieldValue.UuidV ?: wrongType()).value.toBytes())
        }
    }
}
