package io.github.ziggornif.spooltag.opt.spec

enum class FieldType {
    BOOL, INT, NUMBER, STRING, ENUM, ENUM_ARRAY, TIMESTAMP, COLOR_RGBA, COLOR_LAB, UUID,
}

enum class Required { NO, RECOMMENDED, YES }

data class FieldDef(
    val key: Int,
    val name: String,
    val type: FieldType,
    val required: Required,
    val maxLength: Int?,
    val category: String?,
    val enumItems: Map<Int, String>?,
)

class FieldSet(val fields: List<FieldDef>) {
    private val keys = fields.associateBy { it.key }
    private val names = fields.associateBy { it.name }

    fun byKey(k: Int): FieldDef? = keys[k]
    fun byName(n: String): FieldDef? = names[n]
}
