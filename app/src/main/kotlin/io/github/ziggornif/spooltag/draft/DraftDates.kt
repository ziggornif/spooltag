package io.github.ziggornif.spooltag.draft

import io.github.ziggornif.spooltag.opt.spec.FieldValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

internal const val MANUFACTURED_DATE = "manufactured_date"
internal const val EXPIRATION_DATE = "expiration_date"

internal fun FieldValue.Timestamp.utcDay(): LocalDate =
    Instant.ofEpochSecond(value).atZone(ZoneOffset.UTC).toLocalDate()
