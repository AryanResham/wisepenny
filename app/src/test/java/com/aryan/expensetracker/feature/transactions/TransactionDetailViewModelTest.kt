package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.PayeeRuleEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.chat.FakeChatDao
import com.aryan.expensetracker.feature.chat.TEST_ZONE
import com.aryan.expensetracker.feature.chat.testRow
import com.aryan.expensetracker.pipeline.FakePayeeRuleDao
import com.aryan.expensetracker.pipeline.FakeTransactionDao
import com.aryan.expensetracker.pipeline.tagging.AutoTagger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionDetailViewModelTest {

    private val transactionDao = FakeTransactionDao()

    // the view model launches on Main, so a test dispatcher stands in and runs those writes eagerly
    @Before
    fun useTestDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun releaseDispatcher() {
        Dispatchers.resetMain()
    }

    // the fake emits once, so the row is stored before the view model is built and each test saves once
    private fun buildViewModel(
        row: TransactionEntity,
        payeeRuleDao: FakePayeeRuleDao = FakePayeeRuleDao(),
    ): TransactionDetailViewModel {
        transactionDao.rows.add(row)
        return TransactionDetailViewModel(row.id, transactionDao, payeeRuleDao, FakeChatDao(), TEST_ZONE)
    }

    @Test
    fun `starting an edit fills the form and cancelling returns to view mode`() = runTest {
        val viewModel = buildViewModel(testRow(1, 45_000, "SWIGGY", "2026-12-01"))

        viewModel.startEdit()
        assertEquals("450", viewModel.form.value?.amountText)

        viewModel.cancelEdit()
        assertNull(viewModel.form.value)
    }

    @Test
    fun `saving a new tag writes it and teaches the payee rule`() = runTest {
        val payeeRuleDao = FakePayeeRuleDao()
        val viewModel = buildViewModel(testRow(1, 45_000, "SWIGGY", "2026-12-01"), payeeRuleDao)

        viewModel.startEdit()
        viewModel.updateForm(viewModel.form.value!!.copy(tag = "Food"))
        viewModel.save()
        advanceUntilIdle()

        assertEquals("Food", transactionDao.rows[0].tag)
        assertEquals("Food", AutoTagger(payeeRuleDao, transactionDao).tagFor("SWIGGY", 45_000))
        assertNull(viewModel.form.value)
    }

    @Test
    fun `clearing the tag deletes the rule, so the next message is not tagged Food`() = runTest {
        val payeeRuleDao = FakePayeeRuleDao(listOf(PayeeRuleEntity("SWIGGY", "Food", 0L)))
        val viewModel = buildViewModel(testRow(1, 45_000, "SWIGGY", "2026-12-01", tag = "Food"), payeeRuleDao)

        viewModel.startEdit()
        viewModel.updateForm(viewModel.form.value!!.copy(tag = null))
        viewModel.save()
        advanceUntilIdle()

        assertNotEquals("Food", AutoTagger(payeeRuleDao, transactionDao).tagFor("SWIGGY", 45_000))
        assertNull(transactionDao.rows[0].tag)
    }

    @Test
    fun `a bad amount sets the error, keeps the stored row and stays in edit mode`() = runTest {
        val original = testRow(1, 45_000, "SWIGGY", "2026-12-01")
        val viewModel = buildViewModel(original)

        viewModel.startEdit()
        viewModel.updateForm(viewModel.form.value!!.copy(amountText = "abc"))
        viewModel.save()
        advanceUntilIdle()

        assertNotNull(viewModel.error.value)
        assertEquals(original, transactionDao.rows[0])
        assertNotNull(viewModel.form.value)
    }

    @Test
    fun `re-typing a debit sms row stores received and keeps the bank's direction`() = runTest {
        val viewModel = buildViewModel(testRow(1, 45_000, "SWIGGY", "2026-12-01"))

        viewModel.startEdit()
        viewModel.updateForm(viewModel.form.value!!.copy(type = AppConfig.TYPE_RECEIVED))
        viewModel.save()
        advanceUntilIdle()

        assertEquals(AppConfig.TYPE_RECEIVED, transactionDao.rows[0].type)
        assertEquals(AppConfig.DIRECTION_DEBIT, transactionDao.rows[0].direction)
    }

    @Test
    fun `deleting an sms row leaves it in place`() = runTest {
        val viewModel = buildViewModel(testRow(1, 45_000, "SWIGGY", "2026-12-01"))

        viewModel.delete()
        advanceUntilIdle()

        assertEquals(1, transactionDao.rows.size)
        assertFalse(viewModel.isDeleted.value)
    }

    @Test
    fun `deleting a cash row removes it and reports the deletion`() = runTest {
        val cashRow = testRow(1, 45_000, "TEA STALL", "2026-12-01").copy(entrySource = AppConfig.ENTRY_CASH)
        val viewModel = buildViewModel(cashRow)

        viewModel.delete()
        advanceUntilIdle()

        assertTrue(transactionDao.rows.isEmpty())
        assertTrue(viewModel.isDeleted.value)
    }
}
