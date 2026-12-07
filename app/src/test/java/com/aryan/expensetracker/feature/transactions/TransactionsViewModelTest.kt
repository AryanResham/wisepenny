package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.feature.chat.testRow
import com.aryan.expensetracker.pipeline.FakePayeeRuleDao
import com.aryan.expensetracker.pipeline.FakePendingMessageDao
import com.aryan.expensetracker.pipeline.FakeTransactionDao
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModelTest {

    private val transactionDao = FakeTransactionDao()
    private val payeeRuleDao = FakePayeeRuleDao()

    // the view model launches on Main, so a test dispatcher stands in and runs those writes eagerly
    @Before
    fun useTestDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun releaseDispatcher() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(): TransactionsViewModel = TransactionsViewModel(
        transactionDao,
        payeeRuleDao,
        FakePendingMessageDao(emptyList()),
        CaptureMark { 0L },
        LogLink(),
    )

    // the fake serves rows when the view model is built, so rows are added first, dated now in the system zone
    @Test
    fun `received chip keeps only credits`() = runTest {
        val now = System.currentTimeMillis()
        val debit = testRow(1, 45000, "SWIGGY", "2026-10-17").copy(occurredAt = now)
        val credit = testRow(2, 60000, "RAVI", "2026-10-17")
            .copy(occurredAt = now, direction = AppConfig.DIRECTION_CREDIT, type = AppConfig.TYPE_RECEIVED)
        transactionDao.rows.add(debit)
        transactionDao.rows.add(credit)
        val viewModel = buildViewModel()

        viewModel.setFilter(LogFilter.RECEIVED)
        advanceUntilIdle()

        assertEquals(listOf(credit), viewModel.visibleRows.value)
    }

    @Test
    fun `the month total skips transfers and counts only the users share`() = runTest {
        val now = System.currentTimeMillis()
        transactionDao.rows.add(testRow(1, 1000, "SHOP", "2026-10-17").copy(occurredAt = now))
        transactionDao.rows.add(
            testRow(2, 5000, "WALLET", "2026-10-17").copy(occurredAt = now, type = AppConfig.TYPE_TRANSFER)
        )
        transactionDao.rows.add(
            testRow(3, 2000, "CAFE", "2026-10-17").copy(occurredAt = now, yourSharePaise = 500)
        )
        val viewModel = buildViewModel()
        advanceUntilIdle()

        assertEquals(1500L, viewModel.summary.value.spentPaise)
    }

    @Test
    fun `untagged count covers the current month only`() = runTest {
        val now = System.currentTimeMillis()
        val ninetyDaysAgo = now - Duration.ofDays(90).toMillis()
        transactionDao.rows.add(testRow(1, 45000, "SWIGGY", "2026-10-17").copy(occurredAt = now))
        transactionDao.rows.add(testRow(2, 30000, "ZOMATO", "2026-10-17", tag = "Food").copy(occurredAt = now))
        transactionDao.rows.add(testRow(3, 20000, "UBER", "2026-10-17").copy(occurredAt = ninetyDaysAgo))
        val viewModel = buildViewModel()
        advanceUntilIdle()

        assertEquals(1, viewModel.untaggedCount.value)

        viewModel.changeMonth(-1)
        advanceUntilIdle()

        assertNull(viewModel.untaggedCount.value)
    }

    @Test
    fun `search applied from the filters sheet narrows the list and is kept as the query`() = runTest {
        val now = System.currentTimeMillis()
        val swiggy = testRow(1, 45000, "SWIGGY", "2026-10-17").copy(occurredAt = now)
        transactionDao.rows.add(swiggy)
        transactionDao.rows.add(testRow(2, 30000, "ZOMATO", "2026-10-17").copy(occurredAt = now))
        val viewModel = buildViewModel()

        viewModel.applyFilters(AppliedFilters(null, null, NO_SHEET_FILTERS, "swig"))
        advanceUntilIdle()

        assertEquals("swig", viewModel.query.value)
        assertEquals(listOf(swiggy), viewModel.visibleRows.value)
    }
}
