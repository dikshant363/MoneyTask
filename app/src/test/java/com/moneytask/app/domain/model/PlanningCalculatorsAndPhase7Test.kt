package com.moneytask.app.domain.model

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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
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
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.Executor

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlanningCalculatorsAndPhase7Test {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var db: MoneyTaskDatabase
    private lateinit var accountRepo: RoomAccountRepository
    private lateinit var categoryRepo: RoomCategoryRepository
    private lateinit var ledgerRepo: RoomLedgerRepository
    private lateinit var taskRepo: RoomTaskRepository
    private lateinit var budgetRepo: RoomBudgetRepository
    private lateinit var goalRepo: RoomGoalRepository

    private val fixedDate = LocalDate.of(2026, 3, 15)
    private val fixedClock = object : ClockProvider {
        override fun nowInstant(): Instant = Instant.ofEpochMilli(1_773_570_000_000L)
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
        budgetRepo = RoomBudgetRepository(db, dispatchers)
        goalRepo = RoomGoalRepository(db, fixedClock, dispatchers)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `budget calculator handles monthly clamping weekly windows and rollover policies in integer paise`() {
        val anchor = LocalDate.of(2026, 1, 31)
        val (s0, e0) = BudgetCalculator.cycleBounds(anchor, BudgetPeriod.MONTHLY, 0)
        val (s1, e1) = BudgetCalculator.cycleBounds(anchor, BudgetPeriod.MONTHLY, 1)
        val (s2, e2) = BudgetCalculator.cycleBounds(anchor, BudgetPeriod.MONTHLY, 2)
        assertEquals(LocalDate.of(2026, 1, 31) to LocalDate.of(2026, 2, 27), s0 to e0)
        assertEquals(LocalDate.of(2026, 2, 28) to LocalDate.of(2026, 3, 30), s1 to e1)
        assertEquals(LocalDate.of(2026, 3, 31) to LocalDate.of(2026, 4, 29), s2 to e2)

        // Weekly bounds check
        val (w0Start, w0End) = BudgetCalculator.cycleBounds(LocalDate.of(2026, 3, 2), BudgetPeriod.WEEKLY, 0)
        val (w1Start, w1End) = BudgetCalculator.cycleBounds(LocalDate.of(2026, 3, 2), BudgetPeriod.WEEKLY, 1)
        assertEquals(LocalDate.of(2026, 3, 2) to LocalDate.of(2026, 3, 8), w0Start to w0End)
        assertEquals(LocalDate.of(2026, 3, 9) to LocalDate.of(2026, 3, 15), w1Start to w1End)

        val janFood = expenseTx("tx1", 300_000L, "cat_exp_food", LocalDate.of(2026, 1, 15))
        val febFoodOverspent = expenseTx("tx2", 650_000L, "cat_exp_food", LocalDate.of(2026, 2, 10))
        val marFood = expenseTx("tx3", 100_000L, "cat_exp_food", LocalDate.of(2026, 3, 5))
        val marVoided = expenseTx("tx4", 900_000L, "cat_exp_food", LocalDate.of(2026, 3, 6), voidedAt = 999L)
        val txs = listOf(janFood, febFoodOverspent, marFood, marVoided)

        val base = Budget(
            id = "b1",
            categoryId = "cat_exp_food",
            limitPaise = 500_000L,
            period = BudgetPeriod.MONTHLY,
            startDate = LocalDate.of(2026, 1, 1),
        )

        // NONE in March: clean 500k limit, 100k spent
        val evalNone = BudgetCalculator.evaluate(base.copy(rolloverPolicy = RolloverPolicy.NONE), txs, LocalDate.of(2026, 3, 15))
        assertEquals(0L, evalNone.rolloverDeltaPaise)
        assertEquals(500_000L, evalNone.effectiveLimitPaise)
        assertEquals(100_000L, evalNone.spentPaise)

        // CARRY_UNUSED: Jan surplus +200k -> Feb limit 700k -> Feb spent 650k -> Feb surplus +50k -> Mar limit 550k
        val evalCarryUnused = BudgetCalculator.evaluate(base.copy(rolloverPolicy = RolloverPolicy.CARRY_UNUSED), txs, LocalDate.of(2026, 3, 15))
        assertEquals(50_000L, evalCarryUnused.rolloverDeltaPaise)
        assertEquals(550_000L, evalCarryUnused.effectiveLimitPaise)
        assertEquals(450_000L, evalCarryUnused.remainingPaise)

        // CARRY_ALL when Feb had 800k spent: Jan +200k -> Feb limit 700k -> Feb deficit -100k -> Mar limit 400k
        val febHeavy = expenseTx("tx2", 800_000L, "cat_exp_food", LocalDate.of(2026, 2, 10))
        val evalCarryAll = BudgetCalculator.evaluate(
            base.copy(rolloverPolicy = RolloverPolicy.CARRY_ALL),
            listOf(janFood, febHeavy, marFood),
            LocalDate.of(2026, 3, 15),
        )
        assertEquals(-100_000L, evalCarryAll.rolloverDeltaPaise)
        assertEquals(400_000L, evalCarryAll.effectiveLimitPaise)
    }

    @Test
    fun `budget repository validates expense categories and prevents duplicate keys`() = runTest {
        categoryRepo.seedDefaultCategories()
        val incomeBudgetRes = budgetRepo.upsertBudget(
            Budget("b-bad", "cat_inc_salary", 100_000L, period = BudgetPeriod.MONTHLY, startDate = fixedDate.withDayOfMonth(1)),
        )
        assertTrue(incomeBudgetRes is AppResult.Error)

        val valid = budgetRepo.upsertBudget(
            Budget("b-1", "cat_exp_food", 400_000L, period = BudgetPeriod.MONTHLY, startDate = fixedDate.withDayOfMonth(1)),
        )
        assertTrue(valid is AppResult.Success)

        val dupKey = budgetRepo.upsertBudget(
            Budget("b-2", "cat_exp_food", 600_000L, period = BudgetPeriod.MONTHLY, startDate = fixedDate.withDayOfMonth(1)),
        )
        assertTrue(dupKey is AppResult.Error)
    }

    @Test
    fun `transfer and allocate to goal moves funds atomically and reconciles when transfer is voided`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 1_000_000L) as AppResult.Success).value
        val savings = (accountRepo.createAccount("Liquid", AccountType.SAVINGS, openingAmountPaise = 0L) as AppResult.Success).value
        goalRepo.createGoal(SavingsGoal("g-laptop", "Laptop", targetPaise = 800_000L))

        val res = goalRepo.transferAndAllocateToGoal(
            goalId = "g-laptop",
            fromAccountId = bank.id,
            toAccountId = savings.id,
            amountPaise = 250_000L,
            transactionDate = fixedDate,
            description = "Laptop reserve",
        )
        assertTrue(res is AppResult.Success)
        val alloc = (res as AppResult.Success).value

        // Net worth unchanged; zero expense inflated; savings account credited; goal allocated
        assertEquals(1_000_000L, accountRepo.observeNetWorthPaise().first())
        val periodFlow = ledgerRepo.observePeriodIncomeExpense(fixedDate.withDayOfMonth(1), fixedDate.withDayOfMonth(31)).first()
        assertEquals(0L to 0L, periodFlow)
        assertEquals(250_000L, goalRepo.observeGoals().first().single().allocatedPaise)

        // Voiding the linked transfer automatically reconciles the goal's active allocation sum back to 0
        ledgerRepo.voidTransaction(alloc.linkedTransactionId!!)
        assertEquals(0L, goalRepo.observeGoals().first().single().allocatedPaise)
        assertEquals(1_000_000L, accountRepo.observeNetWorthPaise().first())
    }

    @Test
    fun `financial calendar and insights calculators exclude transfers voided entries and report null savings rate on zero income`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("Bank", AccountType.BANK, openingAmountPaise = 500_000L) as AppResult.Success).value
        val cash = (accountRepo.createAccount("Cash", AccountType.CASH, openingAmountPaise = 100_000L) as AppResult.Success).value

        ledgerRepo.recordIncomeOrExpense(false, 120_000L, bank.id, "cat_exp_food", LocalDate.of(2026, 3, 15))
        ledgerRepo.transferBetweenAccounts(bank.id, cash.id, 50_000L, LocalDate.of(2026, 3, 15))
        taskRepo.createTask(
            title = "Power Bill",
            taskType = TaskType.BILL,
            expectedAmountPaise = 80_000L,
            dueDate = LocalDate.of(2026, 3, 15),
        )

        val txs = ledgerRepo.observeTransactions(includeVoided = false).first()
        val tasks = taskRepo.observeTasks(includeArchived = false).first()
        val categories = categoryRepo.observeCategoriesWithUsage(null, true).first().map { it.category }

        val cal = FinancialCalendarCalculator.summarizeMonth(YearMonth.of(2026, 3), fixedDate, txs, tasks)
        assertEquals(0L, cal.monthIncomePaise)
        assertEquals(120_000L, cal.monthExpensePaise)
        assertEquals(80_000L, cal.scheduledObligationsRemainingPaise)
        val day15 = cal.daysByDate[LocalDate.of(2026, 3, 15)]!!
        assertEquals(1, day15.transferCount)
        assertEquals(120_000L, day15.expensePaise)
        assertEquals(1, day15.pendingTasksCount)

        val insights = InsightsCalculator.calculate(
            period = InsightsPeriod.THIS_MONTH,
            today = fixedDate,
            transactions = txs,
            categories = categories,
            budgets = emptyList(),
            goals = emptyList(),
            netWorthPaise = 480_000L,
        )
        assertEquals(0L, insights.incomePaise)
        assertEquals(120_000L, insights.expensePaise)
        assertNull(insights.savingsRateBasisPoints)
        assertEquals("N/A", InsightsCalculator.formatBasisPointsPercent(insights.savingsRateBasisPoints))
    }

    private fun expenseTx(
        id: String,
        amountPaise: Long,
        categoryId: String,
        date: LocalDate,
        voidedAt: Long? = null,
    ): LedgerTransaction = LedgerTransaction(
        id = id,
        transactionType = TransactionType.EXPENSE,
        amountPaise = amountPaise,
        accountId = "acc-1",
        categoryId = categoryId,
        transactionDate = date,
        createdAtMillis = 1L,
        updatedAtMillis = 1L,
        voidedAtMillis = voidedAt,
    )
}
