package io.github.ziggornif.spooltag.draft

import io.github.ziggornif.spooltag.opt.spec.FieldDef
import io.github.ziggornif.spooltag.opt.spec.FieldType

internal val FieldDef.textByteLimit: Int?
    get() = maxLength.takeIf { type == FieldType.STRING }

internal fun String.utf8Length(): Int = encodeToByteArray().size

internal fun String.takeUtf8Bytes(limit: Int): String {
    var end = 0
    var bytes = 0
    while (end < length) {
        val next = offsetByCodePoints(end, 1)
        bytes += substring(end, next).utf8Length()
        if (bytes > limit) break
        end = next
    }
    return substring(0, end)
}

internal fun filterGtinInput(text: String): String =
    text.asSequence().filter { it in '0'..'9' }.take(14).joinToString("")
