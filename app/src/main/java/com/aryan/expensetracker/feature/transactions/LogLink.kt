package com.aryan.expensetracker.feature.transactions

import java.time.YearMonth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// another screen asks the Log to show one month's untagged rows; held until the Log applies it, then cleared
class LogLink {
    private val requestState = MutableStateFlow<YearMonth?>(null)
    val untaggedRequest: StateFlow<YearMonth?> = requestState.asStateFlow()

    fun requestUntagged(month: YearMonth) {
        requestState.value = month
    }

    fun clear() {
        requestState.value = null
    }
}
