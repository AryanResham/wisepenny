package com.aryan.expensetracker.feature.balances

import com.aryan.expensetracker.core.config.AppConfig
import java.time.LocalDate
import java.time.YearMonth

// due on the 1st, or within the grace days if the phone was off, and only once for each month
fun shouldRemind(today: LocalDate, lastRemindedMonth: String): Boolean {
    if (today.dayOfMonth > AppConfig.BALANCE_REMINDER_GRACE_DAYS) return false
    return lastRemindedMonth != YearMonth.from(today).toString()
}
