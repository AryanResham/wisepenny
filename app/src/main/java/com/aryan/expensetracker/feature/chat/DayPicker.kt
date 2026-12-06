package com.aryan.expensetracker.feature.chat

import java.time.LocalDate

// one exact-amount sms row and the local day it arrived on
data class DayRow(val id: Long, val day: LocalDate)

// an item with several possible days, in the order to fall back on, and the exact-amount rows found across them
data class DayChoice(val days: List<LocalDate>, val rows: List<DayRow>)

// linked to one row, or asking among tied rows, or neither: then the usual matcher looks across the days
data class DayPick(val day: LocalDate, val rowId: Long?, val tiedRowIds: List<Long>)

// Step 1: keep rows no other item took that sit on an offered day; Step 2: one day with rows wins, linked when
// it holds a single row; Step 3: several days tie and ask on the first day; none falls back to the first day
fun pickDay(choice: DayChoice, claimedIds: Set<Long>): DayPick {
    val firstDay = choice.days.first()
    val free = choice.rows.filter { it.id !in claimedIds && it.day in choice.days }
    val matchingDays = choice.days.filter { day -> free.any { it.day == day } }
    if (matchingDays.isEmpty()) return DayPick(firstDay, null, emptyList())
    if (matchingDays.size > 1) return DayPick(firstDay, null, free.map { it.id })
    if (free.size == 1) return DayPick(matchingDays[0], free[0].id, emptyList())
    return DayPick(matchingDays[0], null, free.map { it.id })
}
