package com.aryan.expensetracker.core.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.BalanceSnapshotEntity
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.core.db.entity.MonthBalanceEntity
import com.aryan.expensetracker.core.db.entity.PayeeRuleEntity
import com.aryan.expensetracker.core.db.entity.PendingMessageEntity
import com.aryan.expensetracker.core.db.entity.ProcessedMessageEntity
import com.aryan.expensetracker.core.db.entity.RecurringChargeEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.balances.BalanceSnapshotDao
import com.aryan.expensetracker.feature.balances.MonthBalanceDao
import com.aryan.expensetracker.feature.chat.ChatDao
import com.aryan.expensetracker.feature.recurring.RecurringChargeDao
import com.aryan.expensetracker.feature.tags.TagSummaryDao
import com.aryan.expensetracker.feature.transactions.TransactionDao
import com.aryan.expensetracker.pipeline.capture.PendingMessageDao
import com.aryan.expensetracker.pipeline.capture.ProcessedMessageDao
import com.aryan.expensetracker.pipeline.tagging.PayeeRuleDao

@Database(
    entities = [
        TransactionEntity::class,
        PayeeRuleEntity::class,
        PendingMessageEntity::class,
        ProcessedMessageEntity::class,
        MonthBalanceEntity::class,
        ChatMessageEntity::class,
        ChatItemEntity::class,
        RecurringChargeEntity::class,
        BalanceSnapshotEntity::class,
    ],
    version = AppConfig.DATABASE_VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun payeeRuleDao(): PayeeRuleDao
    abstract fun pendingMessageDao(): PendingMessageDao
    abstract fun processedMessageDao(): ProcessedMessageDao
    abstract fun chatDao(): ChatDao
    abstract fun tagSummaryDao(): TagSummaryDao
    abstract fun recurringChargeDao(): RecurringChargeDao
    abstract fun balanceSnapshotDao(): BalanceSnapshotDao
    abstract fun monthBalanceDao(): MonthBalanceDao
}
