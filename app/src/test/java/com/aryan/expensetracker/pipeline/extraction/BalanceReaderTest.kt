package com.aryan.expensetracker.pipeline.extraction

import org.junit.Assert.assertEquals
import org.junit.Test

class BalanceReaderTest {

    private val reader = BalanceReader(realBalanceTemplates())

    @Test
    fun readsTheUnionAvlBalWithAColon() {
        val reading = reader.read(U_MOB)

        assertEquals(1_045_050L, reading?.balancePaise)
        assertEquals("4821", reading?.accountTail)
    }

    @Test
    fun readsTheUnionShortDrBalance() {
        assertEquals(976_450L, reader.read(U_SHORT)?.balancePaise)
    }

    @Test
    fun readsTheUnionAvlBalWithADot() {
        assertEquals(226_550L, reader.read(U_ATM)?.balancePaise)
    }
}
