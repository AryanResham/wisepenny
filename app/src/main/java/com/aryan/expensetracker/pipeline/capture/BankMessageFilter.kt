package com.aryan.expensetracker.pipeline.capture

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.config.BankInfo
import java.util.Locale

// what the user lets us read: capture on or off, and banks switched off in Settings
data class BankTracking(val isCaptureOn: Boolean, val disabledBankIds: Set<String>)

private val TRACK_ALL = BankTracking(isCaptureOn = true, disabledBankIds = emptySet())

// the bank a sender id belongs to, whatever its prefix or case; null for every other sender
fun bankOfSender(sender: String): BankInfo? {
    for (bank in AppConfig.BANKS) {
        if (sender.contains(bank.senderKeyword, ignoreCase = true)) return bank
    }
    return null
}

class BankMessageFilter(private val tracking: () -> BankTracking = { TRACK_ALL }) {

    // read per call, so a Settings switch applies to the very next message
    fun isTrackedSender(sender: String): Boolean {
        val state = tracking()
        if (!state.isCaptureOn) return false
        val bank = bankOfSender(sender) ?: return false
        return bank.id !in state.disabledBankIds
    }

    // the only local gate before the queue: tracked bank sender, a money word, sane length; keeps junk out
    fun looksLikeBankMessage(sender: String, body: String): Boolean {
        if (body.isBlank()) return false
        if (body.length > AppConfig.MAX_MESSAGE_LENGTH) return false
        if (!isTrackedSender(sender)) return false

        val lowercased = body.lowercase(Locale.ROOT)
        for (word in AppConfig.MONEY_WORDS) {
            if (lowercased.contains(word)) return true
        }
        return false
    }
}
