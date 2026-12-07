package com.aryan.expensetracker.pipeline.extraction

import com.aryan.expensetracker.core.config.AppConfig
import java.util.Locale

class NonTransactionFilter(
    private val markers: List<String> = AppConfig.NON_TRANSACTION_MARKERS,
    private val footers: List<String> = AppConfig.NON_TRANSACTION_FOOTERS,
) {

    // keeps alerts, offers and reminders away from both the templates and the model; pure, no i/o
    fun isNonTransaction(body: String): Boolean {
        var lowercased = body.lowercase(Locale.ROOT)
        // a safety footer on a real alert must not trip the "OTP" marker; a real OTP keeps its own "OTP"
        for (footer in footers) {
            lowercased = lowercased.replace(footer, "")
        }
        for (marker in markers) {
            if (lowercased.contains(marker.lowercase(Locale.ROOT))) return true
        }
        return false
    }
}
