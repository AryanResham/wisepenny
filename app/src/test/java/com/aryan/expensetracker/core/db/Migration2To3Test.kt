package com.aryan.expensetracker.core.db

import com.aryan.expensetracker.core.config.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration2To3Test {

    // the migration predates Union Bank, so it must match today's ids minus the union_ ones added since
    @Test
    fun frozenTemplateIdsMatchTodaysConfig() {
        assertEquals(idsBeforeUnion(AppConfig.UPI_TEMPLATE_IDS), FROZEN_UPI_TEMPLATE_IDS.toSet())
        assertEquals(idsBeforeUnion(AppConfig.CARD_TEMPLATE_IDS), FROZEN_CARD_TEMPLATE_IDS.toSet())
    }

    private fun idsBeforeUnion(ids: Set<String>): Set<String> = ids.filterNot { it.startsWith("union_") }.toSet()

    @Test
    fun everyNotNullColumnAddCarriesADefault() {
        for (statement in MIGRATION_2_3_STATEMENTS) {
            if (!statement.contains("ADD COLUMN") || !statement.contains("NOT NULL")) continue
            assertTrue("no DEFAULT in: $statement", statement.contains(" DEFAULT "))
        }
    }

    @Test
    fun noStatementDropsRenamesOrAddsForeignKeys() {
        for (statement in MIGRATION_2_3_STATEMENTS) {
            assertFalse(statement, statement.contains("DROP"))
            assertFalse(statement, statement.contains("RENAME"))
            assertFalse(statement, statement.contains("FOREIGN KEY"))
        }
    }

    @Test
    fun methodUpdateNamesEveryFrozenId() {
        val update = MIGRATION_2_3_STATEMENTS.first { it.startsWith("UPDATE `transactions` SET `method`") }
        for (id in FROZEN_UPI_TEMPLATE_IDS + FROZEN_CARD_TEMPLATE_IDS) {
            assertTrue("missing $id", update.contains("'$id'"))
        }
    }
}
