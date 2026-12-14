package com.moneytask.app.feature.home

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.data.repository.RoomAccountRepository
import com.moneytask.app.data.repository.RoomCategoryRepository
import com.moneytask.app.data.repository.RoomLedgerRepository
import com.moneytask.app.domain.model.AccountType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executor

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var db: MoneyTaskDatabase
    private lateinit var accountRepo: RoomAccountRepository
    private lateinit var categoryRepo: RoomCategoryRepository
    private lateinit var ledgerRepo: RoomLedgerRepository

    private val fixedClock = object : ClockProvider {
        override fun nowInstant(): Instant = Instant.ofEpochMilli(1_797_150_000_000L)
        override fun today(): LocalDate = LocalDate.of(2026, 12, 13)
        override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
    }
    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = testDispatcher
        override val io: CoroutineDispatcher = testDispatcher
        override val default: CoroutineDispatcher = testDispatcher
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directExecutor = Executor { it.run() }
        db = Room.inMemoryDatabaseBuilder(context, MoneyTaskDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .build()
        accountRepo = RoomAccountRepository(db, fixedClock, dispatchers)
        categoryRepo = RoomCategoryRepository(db, fixedClock, dispatchers)
        ledgerRepo = RoomLedgerRepository(db, fixedClock, dispatchers)
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `dashboard reconciles net worth period income expenses and excludes transfers`() = runTest {
        categoryRepo.seedDefaultCategories()
        val vm = HomeViewModel(accountRepo, categoryRepo, ledgerRepo, fixedClock)

        assertFalse(vm.uiState.value.isLoading)
        assertEquals(0L, vm.uiState.value.totalBalancePaise)
        assertTrue(vm.uiState.value.accounts.isEmpty())

        val hdfc = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 1_000_000L) as AppResult.Success).value
        val cash = (accountRepo.createAccount("Cash", AccountType.CASH, openingAmountPaise = 200_000L) as AppResult.Success).value

        ledgerRepo.recordIncomeOrExpense(true, 500_000L, hdfc.id, "cat_inc_salary", LocalDate.of(2026, 12, 5), "Salary")
        ledgerRepo.recordIncomeOrExpense(false, 120_000L, hdfc.id, "cat_exp_groceries", LocalDate.of(2026, 12, 10), "Groceries")
        // Prior month transaction should NOT appear in Dec 2026 period totals, though it affects net worth
        ledgerRepo.recordIncomeOrExpense(false, 80_000L, cash.id, "cat_exp_food", LocalDate.of(2026, 11, 28), "Nov meal")
        // Transfer between accounts must not change net worth or monthly income/expense
        ledgerRepo.transferBetweenAccounts(hdfc.id, cash.id, 100_000L, LocalDate.of(2026, 12, 12), "ATM")

        val state = vm.uiState.value
        assertEquals(1_500_000L, state.totalBalancePaise) // 10k + 2k + 5k - 1.2k - 0.8k
        assertEquals(500_000L, state.monthlyIncomePaise)
        assertEquals(120_000L, state.monthlyExpensePaise)
        assertEquals(2, state.accounts.size)
        assertEquals(5, state.recentActivity.size) // opening x2 + 3 others

        vm.toggleBalanceVisibility()
        assertTrue(vm.uiState.value.isBalanceHidden)
    }
}
