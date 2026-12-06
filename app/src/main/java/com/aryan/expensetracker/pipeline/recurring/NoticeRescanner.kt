package com.aryan.expensetracker.pipeline.recurring

import android.util.Log
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.result.AppResult
import java.util.concurrent.TimeUnit

private const val TAG = "NoticeRescanner"
private const val NO_MARKER_INDEX = -1
private const val NO_MARKERS_TEXT = "no notice markers"
private const val TALLY_SEPARATOR = " · "

// one inbox sms as the rescan needs it; the sender was already checked by the source
data class InboxSms(val body: String, val receivedAt: Long)

// the inbox behind an interface, so the rescan loop is tested with a plain list
fun interface InboxSource {
    suspend fun readBankMessages(sinceMillis: Long): AppResult<List<InboxSms>>
}

// whether this version of the notice templates has already re-read the inbox
interface NoticeRescanFlag {
    fun isDone(): Boolean
    fun markDone()
}

// one notice marker's counts: messages whose first notice marker is this one, and how many of those parsed
data class MarkerTally(val marker: String, val seen: Int, val parsed: Int)

// counts only; a tally with seen above parsed is a real notice shape the templates miss
data class RescanReport(val looked: Int, val parsed: Int, val stored: Int, val tallies: List<MarkerTally>)

class NoticeRescanner(
    private val inboxSource: InboxSource,
    private val chargeRecorder: ChargeRecorder,
) {

    // re-reads every bank sms for notices only; no queue, no processed marks, no transactions
    suspend fun rescan(now: Long): AppResult<RescanReport> {
        val since = now - TimeUnit.DAYS.toMillis(AppConfig.BACKFILL_DAYS.toLong())
        val messages = when (val read = inboxSource.readBankMessages(since)) {
            is AppResult.Failure -> return read
            is AppResult.Success -> read.data
        }
        return try {
            val report = recordAll(messages)
            Log.i(
                TAG,
                "notice rescan looked at ${report.looked}, parsed ${report.parsed}, " +
                    "stored ${report.stored}, ${talliesText(report.tallies)}",
            )
            AppResult.Success(report)
        } catch (error: Exception) {
            Log.e(TAG, "notice rescan failed: ${error.javaClass.simpleName}")
            AppResult.Failure("notice rescan failed")
        }
    }

    // the messages arrive oldest first, which is what makes the merge rules replay to the same rows
    private suspend fun recordAll(messages: List<InboxSms>): RescanReport {
        val seen = IntArray(AppConfig.NOTICE_MARKERS.size)
        val parsedByMarker = IntArray(AppConfig.NOTICE_MARKERS.size)
        var parsed = 0
        var stored = 0
        for (sms in messages) {
            val markerIndex = firstNoticeMarker(sms.body)
            val result = chargeRecorder.recordNotice(sms.body, sms.receivedAt)
            if (result != NoticeResult.NOT_A_NOTICE) parsed++
            if (result == NoticeResult.STORED) stored++
            if (markerIndex == NO_MARKER_INDEX) continue
            seen[markerIndex]++
            if (result != NoticeResult.NOT_A_NOTICE) parsedByMarker[markerIndex]++
        }

        val tallies = AppConfig.NOTICE_MARKERS.mapIndexed { index, marker ->
            MarkerTally(marker, seen[index], parsedByMarker[index])
        }
        return RescanReport(messages.size, parsed, stored, tallies)
    }

    // a body is counted once, under its most specific marker (an E-Mandate notice also says "will be deducted")
    private fun firstNoticeMarker(body: String): Int {
        for (index in AppConfig.NOTICE_MARKERS.indices) {
            if (body.contains(AppConfig.NOTICE_MARKERS[index], ignoreCase = true)) return index
        }
        return NO_MARKER_INDEX
    }
}

// "E-Mandate! 1/1 · SmartPay Scheduled 1/1": seen/parsed per marker, markers never seen are left out
fun talliesText(tallies: List<MarkerTally>): String {
    val parts = ArrayList<String>()
    for (tally in tallies) {
        if (tally.seen == 0) continue
        parts.add("${tally.marker} ${tally.seen}/${tally.parsed}")
    }
    if (parts.isEmpty()) return NO_MARKERS_TEXT
    return parts.joinToString(TALLY_SEPARATOR)
}
