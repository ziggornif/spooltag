package io.github.ziggornif.spooltag.draft

import io.github.ziggornif.spooltag.opt.spec.FieldValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal const val MANUFACTURED_DATE = "manufactured_date"
internal const val EXPIRATION_DATE = "expiration_date"

internal fun FieldValue.Timestamp.calendarDay(zone: ZoneId): LocalDate =
    Instant.ofEpochSecond(value).atZone(zone).toLocalDate()
