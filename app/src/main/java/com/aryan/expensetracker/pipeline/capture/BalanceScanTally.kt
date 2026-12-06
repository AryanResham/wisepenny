package com.aryan.expensetracker.pipeline.capture

import com.aryan.expensetracker.core.config.AppConfig
import java.util.Locale

// what one scan saw; logged as counts only, it is how the user checks template coverage on the phone
data class BalanceScanTally(
    val bankMessages: Int = 0,
    val withBalanceWord: Int = 0,
    val read: Int = 0,
    val readWithoutBalanceWord: Int = 0,
    val droppedByCaptureFilter: Int = 0, // has a balance word but the live capture gate would never queue it
)

data class ScanCheck(val hasBalanceWord: Boolean, val isRead: Boolean, val passesCaptureFilter: Boolean)

// lowercase contains, over the hint words
fun hasBalanceWord(body: String): Boolean {
    val lowercased = body.lowercase(Locale.ROOT)
    for (word in AppConfig.BALANCE_HINT_WORDS) {
        if (lowercased.contains(word)) return true
    }
    return false
}

fun addToTally(tally: BalanceScanTally, check: ScanCheck): BalanceScanTally {
    var withBalanceWord = tally.withBalanceWord
    var read = tally.read
    var readWithoutBalanceWord = tally.readWithoutBalanceWord
    var droppedByCaptureFilter = tally.droppedByCaptureFilter
    if (check.hasBalanceWord) withBalanceWord++
    if (check.isRead) read++
    if (check.isRead && !check.hasBalanceWord) readWithoutBalanceWord++
    if (check.hasBalanceWord && !check.passesCaptureFilter) droppedByCaptureFilter++
    return BalanceScanTally(tally.bankMessages + 1, withBalanceWord, read, readWithoutBalanceWord, droppedByCaptureFilter)
}
