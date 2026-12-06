package com.aryan.expensetracker.feature.balances

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.aryan.expensetracker.core.db.entity.BalanceSnapshotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BalanceSnapshotDao {

    // one snapshot per sms: the unique messageHash index turns a second sighting into a no-op (-1)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(snapshot: BalanceSnapshotEntity): Long

    // the newest balance seen before a moment; a flow, so a scan that lands later refills the screen
    @Query("SELECT * FROM balance_snapshots WHERE observedAt < :before ORDER BY observedAt DESC LIMIT 1")
    fun observeLatestBefore(before: Long): Flow<BalanceSnapshotEntity?>
}
