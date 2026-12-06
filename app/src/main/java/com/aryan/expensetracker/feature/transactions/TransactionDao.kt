package com.aryan.expensetracker.feature.transactions

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    // the month window the screen browses; the upper bound is the next month's first instant
    @Query(
        "SELECT * FROM transactions WHERE occurredAt >= :from AND occurredAt < :to " +
            "ORDER BY occurredAt DESC"
    )
    fun observeBetween(from: Long, to: Long): Flow<List<TransactionEntity>>

    // LIKE is case-insensitive for ascii; the caller escapes its own % and _ with a backslash first
    @Query(
        "SELECT * FROM transactions WHERE payeeRaw LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR description LIKE '%' || :query || '%' ESCAPE '\\' ORDER BY occurredAt DESC"
    )
    fun observeSearch(query: String): Flow<List<TransactionEntity>>

    // transfers move money between bank and wallet, so the model never sees them as spending
    @Query(
        "SELECT * FROM transactions WHERE occurredAt BETWEEN :from AND :to " +
            "AND type != 'TRANSFER' AND (:tag IS NULL OR tag = :tag) ORDER BY occurredAt DESC LIMIT :limit"
    )
    suspend fun findForAgent(from: Long, to: Long, tag: String?, limit: Int): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE (payeeRaw LIKE '%' || :query || '%' " +
            "OR description LIKE '%' || :query || '%') AND occurredAt BETWEEN :from AND :to " +
            "AND type != 'TRANSFER' ORDER BY occurredAt DESC LIMIT :limit"
    )
    suspend fun searchForAgent(
        query: String,
        from: Long,
        to: Long,
        limit: Int,
    ): List<TransactionEntity>

    // the transaction screen follows its row, so a save shows at once; null once the row is deleted
    @Query("SELECT * FROM transactions WHERE id = :id")
    fun observeById(id: Long): Flow<TransactionEntity?>

    // a note item's possible sms rows: same amount and direction, inside the window, not a transfer,
    // not a row the user added, and not already claimed by another note (decision 7)
    @Query(
        "SELECT * FROM transactions WHERE amountPaise = :amountPaise AND direction = :direction " +
            "AND occurredAt >= :from AND occurredAt < :until AND entrySource = 'SMS' AND isManual = 0 " +
            "AND type != 'TRANSFER' AND chatMessageId IS NULL ORDER BY occurredAt"
    )
    suspend fun findMatchCandidates(
        amountPaise: Long,
        direction: String,
        from: Long,
        until: Long,
    ): List<TransactionEntity>

    // the chat cards follow the rows they point at, so an edit or delete shows at once
    @Query("SELECT * FROM transactions WHERE id IN (:ids)")
    fun observeByIds(ids: List<Long>): Flow<List<TransactionEntity>>

    // cheap: unhides the cash scope on the log the moment a first cash entry exists
    @Query("SELECT EXISTS(SELECT 1 FROM transactions WHERE entrySource = 'CASH')")
    fun observeHasCash(): Flow<Boolean>

    // tells the empty state apart: no rows this month, or no rows ever
    @Query("SELECT COUNT(*) FROM transactions")
    fun observeTotalCount(): Flow<Int>

    @Query("UPDATE transactions SET tag = :tag, description = :description WHERE id IN (:ids)")
    suspend fun setTag(ids: List<Long>, tag: String?, description: String?)

    // bulk tagging leaves descriptions alone: they belong to individual rows, not to a selection
    @Query("UPDATE transactions SET tag = :tag WHERE id IN (:ids)")
    suspend fun setTagOnly(ids: List<Long>, tag: String)

    @Query("SELECT * FROM transactions WHERE id IN (:ids) ORDER BY occurredAt DESC")
    suspend fun byIds(ids: List<Long>): List<TransactionEntity>

    // same-transaction check; direction is matched too so a refund never collapses into its payment
    @Query(
        "SELECT * FROM transactions WHERE referenceNumber = :reference " +
            "AND direction = :direction AND occurredAt >= :since LIMIT 1"
    )
    suspend fun findByReference(reference: String, direction: String, since: Long): TransactionEntity?

    // how often this payee has been seen before, which is what decides a Daily spends auto-tag
    @Query("SELECT COUNT(*) FROM transactions WHERE payeeNormalized = :payeeNormalized")
    suspend fun countByPayee(payeeNormalized: String): Int

    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)
}
