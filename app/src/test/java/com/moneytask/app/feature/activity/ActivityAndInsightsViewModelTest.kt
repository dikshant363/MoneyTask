package com.moneytask.app.feature.activity

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.data.repository.RoomAccountRepository
import com.moneytask.app.data.repository.RoomBudgetRepository
import com.moneytask.app.data.repository.RoomCategoryRepository
import com.moneytask.app.data.repository.RoomGoalRepository
import com.moneytask.app.data.repository.RoomLedgerRepository
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.InsightsCalculator
import com.moneytask.app.domain.model.InsightsPeriod
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.feature.insights.InsightsViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class ActivityAndInsightsViewModelTest {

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
    fun `activity view model groups searches filters and voids with audit trail`() = runTest {
        categoryRepo.seedDefaultCategories()
        val vm = ActivityViewModel(ledgerRepo, accountRepo, categoryRepo, fixedClock)
        assertTrue(vm.uiState.value.groups.isEmpty())

        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK) as AppResult.Success).value
        val wallet = (accountRepo.createAccount("UPI Lite", AccountType.WALLET) as AppResult.Success).value

        val txCoffee = (ledgerRepo.recordIncomeOrExpense(
            isIncome = false,
            amountPaise = 22_000L,
            accountId = bank.id,
            categoryId = "cat_exp_food",
            transactionDate = LocalDate.of(2026, 12, 13),
            description = "Third Wave Coffee",
            paymentMethod = PaymentMethod.UPI,
            upiReference = "UTR998811",
        ) as AppResult.Success).value

        ledgerRepo.recordIncomeOrExpense(
            isIncome = true,
            amountPaise = 300_000L,
            accountId = bank.id,
            categoryId = "cat_inc_freelance",
            transactionDate = LocalDate.of(2026, 12, 12),
            description = "Design sprint",
        )

        ledgerRepo.transferBetweenAccounts(bank.id, wallet.id, 50_000L, LocalDate.of(2026, 12, 10), "Top up")

        assertEquals(3, vm.uiState.value.totalVisibleCount)
        assertEquals(3, vm.uiState.value.groups.size)
        assertTrue(vm.uiState.value.groups.first().dateLabel.startsWith("Today"))

        vm.updateSearchQuery("UTR998811")
        assertEquals(1, vm.uiState.value.totalVisibleCount)

        vm.clearFilters()
        vm.selectType(ActivityFilterType.TRANSFER)
        assertEquals(1, vm.uiState.value.totalVisibleCount)

        vm.clearFilters()
        vm.openTransactionDetail(txCoffee.id)
        vm.voidSelectedTransaction("Cancelled order")
        assertNull(vm.uiState.value.selectedTransaction)
        assertEquals(2, vm.uiState.value.totalVisibleCount)

        vm.setIncludeVoided(true)
        assertEquals(3, vm.uiState.value.totalVisibleCount)
    }

    @Test
    fun `insights view model aggregates real ledger cashflow excludes transfers and formats savings rate`() = runTest {
        categoryRepo.seedDefaultCategories()
        val budgetRepo = RoomBudgetRepository(db, dispatchers)
        val goalRepo = RoomGoalRepository(db, fixedClock, dispatchers)
        val vm = InsightsViewModel(
            ledgerRepository = ledgerRepo,
            categoryRepository = categoryRepo,
            budgetRepository = budgetRepo,
            goalRepository = goalRepo,
            accountRepository = accountRepo,
            clock = fixedClock,
        )

        assertEquals(0L, vm.uiState.value.summary?.incomePaise)
        assertEquals(0L, vm.uiState.value.summary?.expensePaise)
        assertNull(vm.uiState.value.summary?.savingsRateBasisPoints)
        assertEquals("N/A", InsightsCalculator.formatBasisPointsPercent(vm.uiState.value.summary?.savingsRateBasisPoints))

        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 1_000_000L) as AppResult.Success).value
        val cash = (accountRepo.createAccount("Cash", AccountType.CASH, openingAmountPaise = 100_000L) as AppResult.Success).value
        ledgerRepo.recordIncomeOrExpense(true, 1_000_000L, bank.id, "cat_inc_salary", LocalDate.of(2026, 12, 2))
        ledgerRepo.recordIncomeOrExpense(false, 250_000L, bank.id, "cat_exp_food", LocalDate.of(2026, 12, 10))
        ledgerRepo.recordIncomeOrExpense(false, 100_000L, bank.id, "cat_exp_utilities", LocalDate.of(2026, 11, 20))
        ledgerRepo.transferBetweenAccounts(bank.id, cash.id, 300_000L, LocalDate.of(2026, 12, 11))

        val decSummary = vm.uiState.value.summary!!
        assertEquals(1_000_000L, decSummary.incomePaise)
        assertEquals(250_000L, decSummary.expensePaise)
        assertEquals(750_000L, decSummary.netCashflowPaise)
        assertEquals(7500L, decSummary.savingsRateBasisPoints) // 75.0%
        assertEquals("75.0%", InsightsCalculator.formatBasisPointsPercent(decSummary.savingsRateBasisPoints))
        assertEquals(1, decSummary.categoryBreakdown.size)
        assertEquals("Food", decSummary.categoryBreakdown.first().categoryName)

        vm.selectPeriod(InsightsPeriod.THREE_MONTHS)
        assertEquals(InsightsPeriod.THREE_MONTHS, vm.uiState.value.selectedPeriod)
        assertEquals(350_000L, vm.uiState.value.summary?.expensePaise)
    }
}
