package com.aryan.expensetracker.core.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// the template ids as they stood when this migration was written; frozen because migrations are history
val FROZEN_UPI_TEMPLATE_IDS: List<String> = listOf(
    "upi_sent", "upi_debit_vpa", "money_transfer", "upi_credit", "credit_alert", "upi_mandate",
)
val FROZEN_CARD_TEMPLATE_IDS: List<String> = listOf("card_spent")

private fun sqlList(ids: List<String>): String = ids.joinToString(", ") { "'$it'" }

// every statement copies Room's own createSql from 3.json; MigrationSchemaTest fails if one drifts
val MIGRATION_2_3_STATEMENTS: List<String> = listOf(
    "ALTER TABLE `transactions` ADD COLUMN `type` TEXT NOT NULL DEFAULT 'SPENT'",
    "ALTER TABLE `transactions` ADD COLUMN `transferDirection` TEXT",
    "ALTER TABLE `transactions` ADD COLUMN `entrySource` TEXT NOT NULL DEFAULT 'SMS'",
    "ALTER TABLE `transactions` ADD COLUMN `isManual` INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE `transactions` ADD COLUMN `method` TEXT",
    "ALTER TABLE `transactions` ADD COLUMN `isApprox` INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE `transactions` ADD COLUMN `yourSharePaise` INTEGER",
    "ALTER TABLE `transactions` ADD COLUMN `chatMessageId` INTEGER",
    "UPDATE `transactions` SET `type` = 'RECEIVED' WHERE `direction` = 'CREDIT'",
    "UPDATE `transactions` SET `method` = CASE " +
        "WHEN `templateId` IN (${sqlList(FROZEN_UPI_TEMPLATE_IDS)}) THEN 'UPI' " +
        "WHEN `templateId` IN (${sqlList(FROZEN_CARD_TEMPLATE_IDS)}) THEN 'Card' " +
        "ELSE NULL END",
    "CREATE TABLE IF NOT EXISTS `month_balances` (`month` TEXT NOT NULL, `bankStartPaise` INTEGER, " +
        "`bankNowPaise` INTEGER, `cashStartPaise` INTEGER, `cashNowPaise` INTEGER, " +
        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`month`))",
    "CREATE TABLE IF NOT EXISTS `chat_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
        "`role` TEXT NOT NULL, `mode` TEXT, `text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
        "`replyToId` INTEGER, `parseJson` TEXT, `noteDate` TEXT, `previousNoteDate` TEXT)",
    "CREATE TABLE IF NOT EXISTS `chat_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
        "`messageId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `resolution` TEXT NOT NULL, " +
        "`transactionId` INTEGER, `amountPaise` INTEGER NOT NULL, `direction` TEXT NOT NULL, " +
        "`description` TEXT NOT NULL, `tag` TEXT, `methodHint` TEXT, `isApprox` INTEGER NOT NULL, " +
        "`yourSharePaise` INTEGER, `itemDate` TEXT, `candidateIdsJson` TEXT, `previousTag` TEXT, " +
        "`previousDescription` TEXT, `isUndone` INTEGER NOT NULL, `itemJson` TEXT)",
    "CREATE INDEX IF NOT EXISTS `index_chat_items_messageId` ON `chat_items` (`messageId`)",
    "CREATE INDEX IF NOT EXISTS `index_chat_items_transactionId` ON `chat_items` (`transactionId`)",
    "CREATE TABLE IF NOT EXISTS `recurring_charges` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
        "`payeeNormalized` TEXT NOT NULL, `label` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, " +
        "`previousAmountPaise` INTEGER, `amountChangedAt` INTEGER, `cadence` TEXT NOT NULL, " +
        "`nextDueAt` INTEGER, `lastSeenAt` INTEGER NOT NULL, `source` TEXT NOT NULL, " +
        "`isLabelConfirmed` INTEGER NOT NULL, `isDismissed` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
    "CREATE INDEX IF NOT EXISTS `index_recurring_charges_payeeNormalized` ON `recurring_charges` (`payeeNormalized`)",
    "CREATE TABLE IF NOT EXISTS `balance_snapshots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
        "`messageHash` TEXT NOT NULL, `accountTail` TEXT, `balancePaise` INTEGER NOT NULL, " +
        "`observedAt` INTEGER NOT NULL, `capturedAt` INTEGER NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_balance_snapshots_messageHash` ON `balance_snapshots` (`messageHash`)",
    "CREATE INDEX IF NOT EXISTS `index_balance_snapshots_observedAt` ON `balance_snapshots` (`observedAt`)",
)

// version 2 -> 3; room already wraps this in a transaction, so a failure leaves version 2 intact
val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        for (statement in MIGRATION_2_3_STATEMENTS) db.execSQL(statement)
    }
}
