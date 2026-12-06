package com.aryan.expensetracker.feature.tags

import androidx.room.Dao
import androidx.room.Query
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

// one GROUP BY row; Room maps the column aliases onto these names, so they must match exactly
data class TagTotal(val tag: String?, val entryCount: Int, val totalPaise: Long)

@Dao
interface TagSummaryDao {

    // the month's spend per tag, the null tag being the untagged line; shares counted, money in and transfers not
    @Query(
        "SELECT tag, COUNT(*) AS entryCount, " +
            "SUM(CASE WHEN type = 'SPENT' THEN COALESCE(yourSharePaise, amountPaise) ELSE 0 END) AS totalPaise " +
            "FROM transactions " +
            "WHERE occurredAt >= :from AND occurredAt < :to AND type = 'SPENT' " +
            "GROUP BY tag ORDER BY totalPaise DESC, tag ASC"
    )
    fun observeSpentByTag(from: Long, to: Long): Flow<List<TagTotal>>

    // money in is always the full amount: a share only ever splits a spend
    @Query(
        "SELECT tag, COUNT(*) AS entryCount, SUM(amountPaise) AS totalPaise " +
            "FROM transactions " +
            "WHERE occurredAt >= :from AND occurredAt < :to AND type = 'RECEIVED' " +
            "GROUP BY tag ORDER BY totalPaise DESC, tag ASC"
    )
    fun observeReceivedByTag(from: Long, to: Long): Flow<List<TagTotal>>

    // one open tag's rows, newest first; loaded only while that tag is expanded
    @Query(
        "SELECT * FROM transactions " +
            "WHERE occurredAt >= :from AND occurredAt < :to AND type = :type AND tag = :tag " +
            "ORDER BY occurredAt DESC"
    )
    fun observeTagEntries(from: Long, to: Long, type: String, tag: String): Flow<List<TransactionEntity>>
}
