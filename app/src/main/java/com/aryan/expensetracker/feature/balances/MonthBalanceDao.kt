package com.aryan.expensetracker.feature.balances

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.aryan.expensetracker.core.db.entity.MonthBalanceEntity

@Dao
interface MonthBalanceDao {

    @Query("SELECT * FROM month_balances WHERE month = :month LIMIT 1")
    suspend fun findByMonth(month: String): MonthBalanceEntity?

    // month is the primary key, so saving a month twice replaces it
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(balance: MonthBalanceEntity)
}
