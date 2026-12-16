package com.moneytask.app.feature.home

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
import com.moneytask.app.data.repository.RoomTaskRepository
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.Budget
import com.moneytask.app.domain.model.BudgetPeriod
import com.moneytask.app.domain.model.SavingsGoal
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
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
    private lateinit var taskRepo: RoomTaskRepository
    private lateinit var goalRepo: RoomGoalRepository

    private val fixedDate = LocalDate.of(2026, 12, 13)
    private val fixedClock = object : ClockProvider {
        override fun nowInstant(): Instant = Instant.ofEpochMilli(1_797_150_000_000L)
        override fun today(): LocalDate = fixedDate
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
        taskRepo = RoomTaskRepository(db, fixedClock, dispatchers)
        goalRepo = RoomGoalRepository(db, fixedClock, dispatchers)
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `dashboard reconciles net worth period income expenses obligations and excludes goal allocations`() = runTest {
        categoryRepo.seedDefaultCategories()
        val budgetRepo = RoomBudgetRepository(db, dispatchers)
        val vm = HomeViewModel(accountRepo, categoryRepo, ledgerRepo, taskRepo, fixedClock, budgetRepo, goalRepo)

        assertFalse(vm.uiState.value.isLoading)
        assertEquals(0L, vm.uiState.value.totalBalancePaise)
        assertTrue(vm.uiState.value.accounts.isEmpty())

        val hdfc = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 1_000_000L) as AppResult.Success).value
        val cash = (accountRepo.createAccount("Cash", AccountType.CASH, openingAmountPaise = 200_000L) as AppResult.Success).value

        ledgerRepo.recordIncomeOrExpense(true, 500_000L, hdfc.id, "cat_inc_salary", LocalDate.of(2026, 12, 5), "Salary")
        ledgerRepo.recordIncomeOrExpense(false, 120_000L, hdfc.id, "cat_exp_groceries", LocalDate.of(2026, 12, 10), "Groceries")
        ledgerRepo.recordIncomeOrExpense(false, 80_000L, cash.id, "cat_exp_food", LocalDate.of(2026, 11, 28), "Nov meal")
        ledgerRepo.transferBetweenAccounts(hdfc.id, cash.id, 100_000L, LocalDate.of(2026, 12, 12), "ATM")

        // Create overdue, upcoming, and completed bills + savings goal allocation (must NOT count as bill payment!)
        val overdueBill = (taskRepo.createTask(
            title = "Internet Bill",
            taskType = TaskType.BILL,
            expectedAmountPaise = 100_000L,
            dueDate = fixedDate.minusDays(2),
            priority = TaskPriority.HIGH,
            defaultCategoryId = "cat_exp_utilities",
        ) as AppResult.Success).value
        val partialBill = (taskRepo.createTask(
            title = "Credit Card",
            taskType = TaskType.PAYMENT,
            expectedAmountPaise = 300_000L,
            dueDate = fixedDate.plusDays(3),
            priority = TaskPriority.URGENT,
            defaultCategoryId = "cat_exp_other",
        ) as AppResult.Success).value
        taskRepo.recordTaskPayment(partialBill.id, hdfc.id, "cat_exp_other", 100_000L, fixedDate)

        val doneReview = (taskRepo.createTask(
            title = "Weekly Review",
            taskType = TaskType.FINANCIAL_REVIEW,
            expectedAmountPaise = null,
            dueDate = fixedDate,
        ) as AppResult.Success).value
        taskRepo.setTaskCompleted(doneReview.id, true)

        goalRepo.createGoal(SavingsGoal("g-1", "Emergency Fund", 500_000L))
        goalRepo.recordAllocation("g-1", 50_000L, null)
        budgetRepo.upsertBudget(
            Budget("b-groc", "cat_exp_groceries", 300_000L, period = BudgetPeriod.MONTHLY, startDate = fixedDate.withDayOfMonth(1)),
        )

        val state = vm.uiState.value
        assertEquals(1_400_000L, state.totalBalancePaise) // 10k + 2k + 5k - 1.2k - 0.8k - 1k task payment
        assertEquals(500_000L, state.monthlyIncomePaise)
        assertEquals(220_000L, state.monthlyExpensePaise) // 120k + 100k task payment
        assertEquals(1, state.overdueTasks.size)
        assertEquals(overdueBill.id, state.overdueTasks.first().id)
        assertEquals(1, state.upcomingTasks.size)
        assertEquals(300_000L, state.unpaidObligationsTotalPaise) // 100k + (300k - 100k)
        assertEquals(1, state.partiallyPaidCount)
        assertEquals(1, state.recentlyCompletedTasks.size)
        assertEquals(1, state.budgetEvaluations.size)
        assertEquals(120_000L, state.budgetEvaluations.first().spentPaise)
        assertEquals(50_000L, state.totalEarmarkedGoalsPaise)

        vm.toggleBalanceVisibility()
        assertTrue(vm.uiState.value.isBalanceHidden)
    }
}
