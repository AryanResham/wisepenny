package com.aryan.expensetracker.feature.tags

import com.aryan.expensetracker.core.config.AppConfig

// the toggle; each mode reads exactly one row type
enum class TagMode(val label: String, val type: String) {
    SPENT("Spent", AppConfig.TYPE_SPENT),
    MONEY_IN("Money in", AppConfig.TYPE_RECEIVED),
}

data class TagRow(
    val tag: String,
    val entryCount: Int,
    val totalPaise: Long,
    val percentOfTagged: Int,
    val barPercent: Int,
)

data class TagSummary(
    val taggedPaise: Long,
    val taggedCount: Int,
    val untaggedPaise: Long,
    val untaggedCount: Int,
    val rows: List<TagRow>,
)

val EMPTY_TAG_SUMMARY: TagSummary = TagSummary(0L, 0, 0L, 0, emptyList())

// Step 1: split the untagged group off and total the rest, Step 2: percent each tag of that total, biggest first
fun buildTagSummary(totals: List<TagTotal>): TagSummary {
    var untaggedPaise = 0L
    var untaggedCount = 0
    var taggedPaise = 0L
    var taggedCount = 0
    val tagged = mutableListOf<TagTotal>()
    for (total in totals) {
        if (total.tag == null) {
            untaggedPaise += total.totalPaise
            untaggedCount += total.entryCount
            continue
        }
        taggedPaise += total.totalPaise
        taggedCount += total.entryCount
        tagged.add(total)
    }
    val rows = mutableListOf<TagRow>()
    for (total in tagged) rows.add(tagRowOf(total, taggedPaise))
    rows.sortWith(compareByDescending<TagRow> { it.totalPaise }.thenBy { it.tag })
    return TagSummary(taggedPaise, taggedCount, untaggedPaise, untaggedCount, rows)
}

// whole percent, rounded half up in integer maths; nothing to divide by means 0, never a crash
fun percentOf(part: Long, whole: Long): Int {
    if (whole <= 0L) return 0
    return ((part * AppConfig.PERCENT_SCALE + whole / 2) / whole).toInt()
}

// a bar for a tag that has money never drops below the design's minimum sliver
fun barPercentOf(part: Long, whole: Long): Int {
    if (part <= 0L) return 0
    return maxOf(AppConfig.TAG_BAR_MIN_PERCENT, percentOf(part, whole))
}

// how much of the mode's money carries a tag; the overview bar's fill
fun taggedSharePercent(summary: TagSummary): Int =
    percentOf(summary.taggedPaise, summary.taggedPaise + summary.untaggedPaise)

private fun tagRowOf(total: TagTotal, taggedPaise: Long): TagRow = TagRow(
    tag = total.tag.orEmpty(), // only tagged groups reach here
    entryCount = total.entryCount,
    totalPaise = total.totalPaise,
    percentOfTagged = percentOf(total.totalPaise, taggedPaise),
    barPercent = barPercentOf(total.totalPaise, taggedPaise),
)
