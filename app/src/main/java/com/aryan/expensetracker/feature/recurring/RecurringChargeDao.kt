package com.aryan.expensetracker.feature.recurring

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.aryan.expensetracker.core.db.entity.RecurringChargeEntity
import kotlinx.coroutines.flow.Flow

// one spent row as the pattern query returns it; the four columns the monthly check needs
data class PatternHit(
    val payeeNormalized: String,
    val payeeRaw: String,
    val amountPaise: Long,
    val occurredAt: Long,
)

@Dao
interface RecurringChargeDao {

    @Query("SELECT * FROM recurring_charges WHERE isDismissed = 0")
    fun observeActive(): Flow<List<RecurringChargeEntity>>

    // dismissed rows are returned too, so a dismissed charge is matched and never inserted again
    @Query("SELECT * FROM recurring_charges WHERE payeeNormalized = :payeeNormalized")
    suspend fun findByPayee(payeeNormalized: String): List<RecurringChargeEntity>

    @Insert
    suspend fun insert(charge: RecurringChargeEntity): Long

    @Update
    suspend fun update(charge: RecurringChargeEntity)

    @Query("UPDATE recurring_charges SET label = :label, isLabelConfirmed = 1 WHERE id = :id")
    suspend fun setLabel(id: Long, label: String)

    @Query("UPDATE recurring_charges SET isDismissed = 1 WHERE id = :id")
    suspend fun dismiss(id: Long)

    // every bank debit whose payee+amount repeats at least minHits times since the cutoff, in run order
    @Query(
        "SELECT t.payeeNormalized AS payeeNormalized, t.payeeRaw AS payeeRaw, " +
            "t.amountPaise AS amountPaise, t.occurredAt AS occurredAt FROM transactions t " +
            "JOIN (SELECT payeeNormalized, amountPaise FROM transactions " +
            "WHERE type = 'SPENT' AND entrySource = 'SMS' AND amountPaise > 0 AND payeeNormalized != '' " +
            "AND occurredAt >= :since GROUP BY payeeNormalized, amountPaise HAVING COUNT(*) >= :minHits) g " +
            "ON t.payeeNormalized = g.payeeNormalized AND t.amountPaise = g.amountPaise " +
            "WHERE t.type = 'SPENT' AND t.entrySource = 'SMS' AND t.occurredAt >= :since " +
            "ORDER BY t.payeeNormalized, t.amountPaise, t.occurredAt"
    )
    suspend fun findPatternHits(since: Long, minHits: Int): List<PatternHit>
}
