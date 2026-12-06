package com.aryan.expensetracker.pipeline.recurring

import android.util.Log
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.feature.recurring.RecurringChargeDao
import com.aryan.expensetracker.pipeline.extraction.NoticeExtractor
import com.aryan.expensetracker.pipeline.tagging.PayeeNormalizer
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "ChargeRecorder"

// what one message did to the recurring list; logged as the enum name, never the content
enum class NoticeResult { NOT_A_NOTICE, UNCHANGED, STORED }

class ChargeRecorder(
    private val noticeExtractor: NoticeExtractor,
    private val payeeNormalizer: PayeeNormalizer,
    private val recurringChargeDao: RecurringChargeDao,
) {
    // one writer at a time, so a find-then-insert from two callers cannot make a duplicate row
    private val writeLock = Mutex()

    // parse, key the payee the same way transactions are keyed, then apply the pure merge; callers catch
    suspend fun recordNotice(body: String, receivedAt: Long): NoticeResult {
        val notice = noticeExtractor.extract(body, receivedAt) ?: return NoticeResult.NOT_A_NOTICE
        val payeeNormalized = payeeNormalizer.normalize(notice.payeeRaw)
        return writeLock.withLock {
            val existing = recurringChargeDao.findByPayee(payeeNormalized)
            val change = mergeNotice(existing, NoticeInput(notice, payeeNormalized, System.currentTimeMillis()))
            if (applyChange(change)) NoticeResult.STORED else NoticeResult.UNCHANGED
        }
    }

    // one query, then the pure monthly check and merge per run; returns how many rows it wrote
    suspend fun refreshPatterns(now: Long): AppResult<Int> {
        return try {
            val since = now - TimeUnit.DAYS.toMillis(AppConfig.PATTERN_LOOKBACK_DAYS)
            val hits = recurringChargeDao.findPatternHits(since, AppConfig.PATTERN_MIN_HITS)
            var written = 0
            writeLock.withLock {
                for (pattern in findMonthlyPatterns(hits, now)) {
                    val existing = recurringChargeDao.findByPayee(pattern.payeeNormalized)
                    if (applyChange(mergePattern(existing, pattern, now))) written++
                }
            }
            AppResult.Success(written)
        } catch (error: Exception) {
            Log.e(TAG, "pattern refresh failed: ${error.javaClass.simpleName}")
            AppResult.Failure("pattern refresh failed")
        }
    }

    private suspend fun applyChange(change: ChargeChange): Boolean {
        when (change) {
            is ChargeChange.Insert -> recurringChargeDao.insert(change.charge)
            is ChargeChange.Update -> recurringChargeDao.update(change.charge)
            ChargeChange.NoChange -> return false
        }
        return true
    }
}
