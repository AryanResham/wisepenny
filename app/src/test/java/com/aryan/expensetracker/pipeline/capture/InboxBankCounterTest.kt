package com.aryan.expensetracker.pipeline.capture

import org.junit.Assert.assertEquals
import org.junit.Test

class InboxBankCounterTest {

    // any prefix or case counts for its bank; a sender no bank claims is skipped
    @Test
    fun countsEachTrackedBankAndSkipsTheRest() {
        val counts = countSenders(listOf("VM-HDFCBK", "AXunionB", "JM-UNIONB-S", "AX-ICICIB"))

        assertEquals(mapOf("hdfc" to 1, "union" to 2), counts)
    }
}
