package io.github.ziggornif.spooltag.opt.spec

import java.util.UUID

sealed interface FieldValue {
    data class Bool(val value: Boolean) : FieldValue
    data class IntV(val value: Long) : FieldValue
    data class Num(val value: Double) : FieldValue
    data class Str(val value: String) : FieldValue
    data class EnumV(val value: Int) : FieldValue
    data class EnumArr(val values: List<Int>) : FieldValue
    data class Timestamp(val value: Long) : FieldValue
    data class Rgba(val value: ByteArray) : FieldValue {
        override fun equals(other: Any?): Boolean = other is Rgba && value.contentEquals(other.value)
        override fun hashCode(): Int = value.contentHashCode()
    }
    data class Lab(val l: Double, val a: Double, val b: Double) : FieldValue
    data class UuidV(val value: UUID) : FieldValue
}
