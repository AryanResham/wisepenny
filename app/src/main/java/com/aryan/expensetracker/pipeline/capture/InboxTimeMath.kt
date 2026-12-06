package com.aryan.expensetracker.pipeline.capture

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

// true when the time is exactly midnight in the zone, which is what a date-only bank date was saved as
fun isStartOfDay(epochMillis: Long, zone: ZoneId): Boolean =
    Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime() == LocalTime.MIDNIGHT

// the inbox time replaces a midnight time only when both fall on the same calendar day in the zone
fun fixedOccurredAt(occurredAt: Long, inboxAt: Long, zone: ZoneId): Long? {
    if (!isStartOfDay(occurredAt, zone)) return null
    val savedDay = Instant.ofEpochMilli(occurredAt).atZone(zone).toLocalDate()
    val inboxDay = Instant.ofEpochMilli(inboxAt).atZone(zone).toLocalDate()
    if (savedDay != inboxDay) return null
    return inboxAt
}
