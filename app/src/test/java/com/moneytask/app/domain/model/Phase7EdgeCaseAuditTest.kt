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
import com.moneytask.app.feature.budgets.BudgetsViewModel
import com.moneytask.app.feature.insights.InsightsViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class Phase7EdgeCaseAuditTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var db: MoneyTaskDatabase
    private lateinit var accountRepo: RoomAccountRepository
    private lateinit var categoryRepo: RoomCategoryRepository
    private lateinit var ledgerRepo: RoomLedgerRepository
    private lateinit var taskRepo: RoomTaskRepository
    private lateinit var budgetRepo: RoomBudgetRepository
    private lateinit var goalRepo: RoomGoalRepository

    private var currentToday = LocalDate.of(2026, 5, 15)
    private var currentZone = ZoneId.of("Asia/Kolkata")
    private val mutableClock = object : ClockProvider {
        override fun nowInstant(): Instant = Instant.ofEpochMilli(1_778_840_000_000L)
        override fun today(): LocalDate = currentToday
        override fun zoneId(): ZoneId = currentZone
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
        accountRepo = RoomAccountRepository(db, mutableClock, dispatchers)
        categoryRepo = RoomCategoryRepository(db, mutableClock, dispatchers)
        ledgerRepo = RoomLedgerRepository(db, mutableClock, dispatchers)
        taskRepo = RoomTaskRepository(db, mutableClock, dispatchers)
        budgetRepo = RoomBudgetRepository(db, dispatchers)
        goalRepo = RoomGoalRepository(db, mutableClock, dispatchers)
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `budget anchor days 28 to 31 leap years weekly cross year and 150 cycle rollover remain consistent`() {
        // Anchor days 28, 29, 30, 31 across leap year 2024 vs non-leap 2025 -> zero gaps or overlaps
        for (year in listOf(2024, 2025)) {
            for (day in listOf(28, 29, 30, 31)) {
                val anchor = LocalDate.of(year, 1, day)
                var prevEnd: LocalDate? = null
                for (cycle in 0..12) {
                    val (start, end) = BudgetCalculator.cycleBounds(anchor, BudgetPeriod.MONTHLY, cycle)
                    assertFalse("Start $start must not be after end $end", start.isAfter(end))
                    prevEnd?.let { pe ->
                        assertEquals("Contiguous cycle boundary for $anchor cycle $cycle", pe.plusDays(1), start)
                    }
                    assertEquals(cycle, BudgetCalculator.cycleIndexForDate(anchor, BudgetPeriod.MONTHLY, start))
                    assertEquals(cycle, BudgetCalculator.cycleIndexForDate(anchor, BudgetPeriod.MONTHLY, end))
                    prevEnd = end
                }
            }
        }
        // Leap day exact check (2024-02-29 cycle start)
        assertEquals(
            LocalDate.of(2024, 2, 29) to LocalDate.of(2024, 3, 30),
            BudgetCalculator.cycleBounds(LocalDate.of(2024, 1, 31), BudgetPeriod.MONTHLY, 1),
        )
        // Weekly across year boundary
        val wAnchor = LocalDate.of(2025, 12, 29)
        assertEquals(
            LocalDate.of(2025, 12, 29) to LocalDate.of(2026, 1, 4),
            BudgetCalculator.cycleBounds(wAnchor, BudgetPeriod.WEEKLY, 0),
        )
        assertEquals(
            LocalDate.of(2026, 1, 5) to LocalDate.of(2026, 1, 11),
            BudgetCalculator.cycleBounds(wAnchor, BudgetPeriod.WEEKLY, 1),
        )

        // >120 consecutive weekly rollover periods (150 weeks of 1000 paise limit with zero spend -> carry 150,000)
        val longWeekly = Budget(
            id = "b-long",
            categoryId = "cat_exp_food",
            limitPaise = 1_000L,
            period = BudgetPeriod.WEEKLY,
            startDate = LocalDate.of(2023, 1, 2),
            rolloverPolicy = RolloverPolicy.CARRY_UNUSED,
        )
        val week150Date = LocalDate.of(2023, 1, 2).plusWeeks(150)
        val eval150 = BudgetCalculator.evaluate(longWeekly, emptyList(), week150Date)
        assertEquals(150_000L, eval150.rolloverDeltaPaise)
        assertEquals(151_000L, eval150.effectiveLimitPaise)
    }

    @Test
    fun `budget handles consecutive multi month rollovers limit edits closed period voiding category archive delete and overflow`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("Bank", AccountType.BANK, openingAmountPaise = 10_000_000L) as AppResult.Success).value
        val budget = Budget(
            id = "b-food",
            categoryId = "cat_exp_food",
            limitPaise = 100_000L,
            period = BudgetPeriod.MONTHLY,
            startDate = LocalDate.of(2026, 1, 1),
            rolloverPolicy = RolloverPolicy.CARRY_ALL,
        )
        assertTrue(budgetRepo.upsertBudget(budget) is AppResult.Success)

        // Jan: spend 60k (+40k surplus -> Feb limit 140k)
        val janTx = (ledgerRepo.recordIncomeOrExpense(false, 60_000L, bank.id, "cat_exp_food", LocalDate.of(2026, 1, 10)) as AppResult.Success).value
        // Feb: spend 180k (-40k deficit -> Mar limit 60k)
        ledgerRepo.recordIncomeOrExpense(false, 180_000L, bank.id, "cat_exp_food", LocalDate.of(2026, 2, 12))
        // Mar: spend 100k (-40k deficit -> Apr limit 60k)
        ledgerRepo.recordIncomeOrExpense(false, 100_000L, bank.id, "cat_exp_food", LocalDate.of(2026, 3, 20))
        // Apr: spend 20k (+40k surplus -> May limit 140k)
        ledgerRepo.recordIncomeOrExpense(false, 20_000L, bank.id, "cat_exp_food", LocalDate.of(2026, 4, 5))

        val mayEvalBeforeVoid = budgetRepo.observeBudgetEvaluations(LocalDate.of(2026, 5, 15)).first().single()
        assertEquals(40_000L, mayEvalBeforeVoid.rolloverDeltaPaise)
        assertEquals(140_000L, mayEvalBeforeVoid.effectiveLimitPaise)

        // Void Jan expense AFTER Jan closed -> Jan surplus +100k -> Feb 200k (+20k) -> Mar 120k (+20k) -> Apr 120k (+100k) -> May 200k
        assertTrue(ledgerRepo.voidTransaction(janTx.id, "Refunded later") is AppResult.Success)
        val mayEvalAfterVoid = budgetRepo.observeBudgetEvaluations(LocalDate.of(2026, 5, 15)).first().single()
        assertEquals(100_000L, mayEvalAfterVoid.rolloverDeltaPaise)
        assertEquals(200_000L, mayEvalAfterVoid.effectiveLimitPaise)

        // Budget limit change updates effective limit & negative carry clamps effectiveLimit at 0 without overflow
        assertTrue(budgetRepo.upsertBudget(budget.copy(limitPaise = 20_000L)) is AppResult.Success)
        // With 20k/mo limit over Jan-Apr total limit 80k vs 300k spent -> carry -220k -> effectiveLimit clamped to 0L
        val evalNegativeCarry = budgetRepo.observeBudgetEvaluations(LocalDate.of(2026, 5, 15)).first().single()
        assertEquals(-220_000L, evalNegativeCarry.rolloverDeltaPaise)
        assertEquals(0L, evalNegativeCarry.effectiveLimitPaise)

        // Category referenced by budget cannot be deleted; archiving keeps budget labeled "(Archived)"
        assertTrue(categoryRepo.deleteCategoryIfUnused("cat_exp_food") is AppResult.Error)
        assertTrue(categoryRepo.setCategoryArchived("cat_exp_food", true) is AppResult.Success)
        val budgetsVm = BudgetsViewModel(budgetRepo, categoryRepo, mutableClock)
        assertEquals("Food (Archived)", budgetsVm.uiState.value.items.single().categoryName)

        // Large Long values never silently overflow utilizationPercent or carry addition
        val hugeBudget = Budget("b-huge", "cat_exp_food", 5_000_000_000_000_000L, period = BudgetPeriod.MONTHLY, startDate = LocalDate.of(2026, 4, 1), rolloverPolicy = RolloverPolicy.CARRY_UNUSED)
        val hugeEval = BudgetCalculator.evaluate(
            hugeBudget,
            listOf(
                LedgerTransaction("tx-huge", TransactionType.EXPENSE, 4_500_000_000_000_000L, "acc", transactionDate = LocalDate.of(2026, 5, 2), categoryId = "cat_exp_food", createdAtMillis = 1L, updatedAtMillis = 1L),
            ),
            LocalDate.of(2026, 5, 15),
        )
        // Apr unspent 5e15 + May limit 5e15 -> saturates safely at Long.MAX_VALUE (~9.22e18); 4.5e15 / 9.22e18 < 1%
        assertTrue(hugeEval.effectiveLimitPaise > 0L)
        val singlePeriodHuge = BudgetCalculator.evaluate(hugeBudget.copy(rolloverPolicy = RolloverPolicy.NONE), listOf(LedgerTransaction("tx-h2", TransactionType.EXPENSE, 4_500_000_000_000_000L, "acc", transactionDate = LocalDate.of(2026, 5, 2), categoryId = "cat_exp_food", createdAtMillis = 1L, updatedAtMillis = 1L)), LocalDate.of(2026, 5, 15))
        assertEquals(90, singlePeriodHuge.utilizationPercent)
    }

    @Test
    fun `savings goals handle multi goal single account partial release voided transfer archive target cut and over allocation`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 1_000_000L) as AppResult.Success).value
        val savings = (accountRepo.createAccount("Liquid", AccountType.SAVINGS, openingAmountPaise = 0L) as AppResult.Success).value

        goalRepo.createGoal(SavingsGoal("g1", "Emergency", targetPaise = 600_000L))
        goalRepo.createGoal(SavingsGoal("g2", "Bike", targetPaise = 500_000L))

        val t1 = (goalRepo.transferAndAllocateToGoal("g1", bank.id, savings.id, 300_000L, currentToday, "G1") as AppResult.Success).value
        goalRepo.transferAndAllocateToGoal("g2", bank.id, savings.id, 200_000L, currentToday, "G2")
        goalRepo.recordAllocation("g1", 250_000L)
        goalRepo.recordAllocation("g1", -100_000L) // Partial release: 300k + 250k - 100k = 450k

        // Releasing beyond allocated balance rejected
        assertTrue(goalRepo.recordAllocation("g1", -500_000L) is AppResult.Error)
        // Net worth stays 1,000,000; bank = 500k, savings = 500k
        assertEquals(1_000_000L, accountRepo.observeNetWorthPaise().first())
        val accounts = accountRepo.observeActiveAccounts().first().associateBy { it.id }
        assertEquals(500_000L, accounts[bank.id]!!.derivedBalancePaise)
        assertEquals(500_000L, accounts[savings.id]!!.derivedBalancePaise)

        // Void linked transfer t1 -> g1 drops by 300k (450k -> 150k); releasing 200k now rejected!
        ledgerRepo.voidTransaction(t1.linkedTransactionId!!)
        var g1 = goalRepo.observeGoals().first().first { it.id == "g1" }
        assertEquals(150_000L, g1.allocatedPaise)
        assertTrue(goalRepo.recordAllocation("g1", -200_000L) is AppResult.Error)

        // Target reduction below allocated (150k allocated, cut target to 100k -> remaining 0, progress 150%)
        assertTrue(goalRepo.updateGoal(g1.copy(targetPaise = 100_000L)) is AppResult.Success)
        g1 = goalRepo.observeGoals().first().first { it.id == "g1" }
        assertEquals(0L, g1.remainingPaise)
        assertEquals(150, g1.progressPercent)

        // Allocate beyond net worth (>1,000,000 total earmarked) -> allowed as earmark, unallocated wealth negative, net worth unchanged
        goalRepo.recordAllocation("g2", 1_200_000L)
        val insightsWithBoth = InsightsCalculator.calculate(
            InsightsPeriod.THIS_MONTH,
            currentToday,
            ledgerRepo.observeTransactions().first(),
            emptyList(),
            emptyList(),
            goalRepo.observeGoals().first(),
            accountRepo.observeNetWorthPaise().first(),
        )
        // g1 (150k) + g2 (200k + 1200k = 1400k) = 1,550k earmarked vs 1,000k net worth -> -550k unallocated
        assertEquals(1_550_000L, insightsWithBoth.totalEarmarkedPaise)
        assertEquals(-550_000L, insightsWithBoth.unallocatedWealthPaise)
        assertEquals(1_000_000L, accountRepo.observeNetWorthPaise().first())

        // Archive g2 -> excluded from active earmarked total
        assertTrue(goalRepo.updateGoalStatus("g2", GoalStatus.ARCHIVED) is AppResult.Success)
        val insightsAfterArchive = InsightsCalculator.calculate(
            InsightsPeriod.THIS_MONTH,
            currentToday,
            ledgerRepo.observeTransactions().first(),
            emptyList(),
            emptyList(),
            goalRepo.observeGoals().first(),
            accountRepo.observeNetWorthPaise().first(),
        )
        assertEquals(150_000L, insightsAfterArchive.totalEarmarkedPaise)
        assertEquals(850_000L, insightsAfterArchive.unallocatedWealthPaise)
    }

    @Test
    fun `insights numerical audit handles zero expense negative cashflow over 100 percent large Long and Jan to Dec rollover`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 5_000_000L) as AppResult.Success).value
        val card = (accountRepo.createAccount("Card", AccountType.CREDIT_CARD, openingAmountPaise = 200_000L) as AppResult.Success).value

        // Zero expenses (income only) -> 100.0% savings rate
        ledgerRepo.recordIncomeOrExpense(true, 100_000L, bank.id, "cat_inc_salary", LocalDate.of(2026, 5, 2))
        // Transfer, opening balance/liability, voided expense must NOT affect income/expense
        ledgerRepo.transferBetweenAccounts(bank.id, card.id, 50_000L, LocalDate.of(2026, 5, 3))
        val voided = (ledgerRepo.recordIncomeOrExpense(false, 999_999L, bank.id, "cat_exp_food", LocalDate.of(2026, 5, 4)) as AppResult.Success).value
        ledgerRepo.voidTransaction(voided.id)

        val txs1 = ledgerRepo.observeTransactions().first()
        val zeroExp = InsightsCalculator.calculate(InsightsPeriod.THIS_MONTH, currentToday, txs1, emptyList(), emptyList(), emptyList(), accountRepo.observeNetWorthPaise().first())
        assertEquals(100_000L, zeroExp.incomePaise)
        assertEquals(0L, zeroExp.expensePaise)
        assertEquals(10_000L, zeroExp.savingsRateBasisPoints)
        assertEquals("100.0%", InsightsCalculator.formatBasisPointsPercent(zeroExp.savingsRateBasisPoints))

        // Negative net cashflow (income 100k, expense 350k -> net -250k -> -250.0% unclamped!)
        ledgerRepo.recordIncomeOrExpense(false, 350_000L, bank.id, "cat_exp_food", LocalDate.of(2026, 5, 6))
        val negFlow = InsightsCalculator.calculate(
            InsightsPeriod.THIS_MONTH,
            currentToday,
            ledgerRepo.observeTransactions().first(),
            emptyList(),
            emptyList(),
            emptyList(),
            accountRepo.observeNetWorthPaise().first(),
        )
        assertEquals(-250_000L, negFlow.netCashflowPaise)
        assertEquals(-25_000L, negFlow.savingsRateBasisPoints)
        assertEquals("-250.0%", InsightsCalculator.formatBasisPointsPercent(negFlow.savingsRateBasisPoints))

        // Unclamped >100% formatting check
        assertEquals("142.5%", InsightsCalculator.formatBasisPointsPercent(14_250L))

        // Large Long values (10^15 paise) without multiplication overflow
        val bigTxs = listOf(
            LedgerTransaction("b1", TransactionType.INCOME, 1_000_000_000_000_000L, "a", transactionDate = LocalDate.of(2026, 5, 1), categoryId = "cat_inc_salary", createdAtMillis = 1L, updatedAtMillis = 1L),
            LedgerTransaction("b2", TransactionType.EXPENSE, 250_000_000_000_000L, "a", transactionDate = LocalDate.of(2026, 5, 2), categoryId = "cat_exp_food", createdAtMillis = 1L, updatedAtMillis = 1L),
        )
        val bigRes = InsightsCalculator.calculate(InsightsPeriod.THIS_MONTH, currentToday, bigTxs, emptyList(), emptyList(), emptyList(), 750_000_000_000_000L)
        assertEquals(7500L, bigRes.savingsRateBasisPoints)
        assertEquals(100, bigRes.categoryBreakdown.single().sharePercent)

        // Year boundary LAST_MONTH (Jan 2026 -> Dec 2025) & missing pre-app historical months = 0
        val (lmStart, lmEnd) = InsightsCalculator.dateRangeFor(InsightsPeriod.LAST_MONTH, LocalDate.of(2026, 1, 15))
        assertEquals(LocalDate.of(2025, 12, 1) to LocalDate.of(2025, 12, 31), lmStart to lmEnd)
        val (yrStart, yrEnd) = InsightsCalculator.dateRangeFor(InsightsPeriod.THIS_YEAR, LocalDate.of(2026, 1, 15))
        assertEquals(LocalDate.of(2026, 1, 1) to LocalDate.of(2026, 12, 31), yrStart to yrEnd)
    }

    @Test
    fun `calendar audit handles completed unpaid partial full paid archived voided due date change and timezone`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 5_000_000L) as AppResult.Success).value
        val cash = (accountRepo.createAccount("Cash", AccountType.CASH, openingAmountPaise = 100_000L) as AppResult.Success).value
        val day15 = LocalDate.of(2026, 5, 15)

        // Completed unpaid bill (₹2,000) -> MUST count ₹2,000 in unpaid due
        val completedUnpaid = (taskRepo.createTask("Completed Unpaid", taskType = TaskType.BILL, expectedAmountPaise = 200_000L, dueDate = day15) as AppResult.Success).value
        taskRepo.setTaskCompleted(completedUnpaid.id, true)

        // Partially paid bill (₹3,000 expected, ₹1,200 paid -> remaining ₹1,800 counts, NOT ₹3,000)
        val partialBill = (taskRepo.createTask("Partial Bill", taskType = TaskType.BILL, expectedAmountPaise = 300_000L, dueDate = day15, defaultCategoryId = "cat_exp_utilities") as AppResult.Success).value
        taskRepo.recordTaskPayment(partialBill.id, bank.id, "cat_exp_utilities", 120_000L, day15)

        // Fully paid bill (₹1,000 paid -> 0 remaining)
        val fullBill = (taskRepo.createTask("Full Bill", taskType = TaskType.BILL, expectedAmountPaise = 100_000L, dueDate = day15, defaultCategoryId = "cat_exp_utilities") as AppResult.Success).value
        taskRepo.recordTaskPayment(fullBill.id, bank.id, "cat_exp_utilities", 100_000L, day15)

        // Archived task (excluded)
        val archivedBill = (taskRepo.createTask("Archived Bill", taskType = TaskType.BILL, expectedAmountPaise = 500_000L, dueDate = day15) as AppResult.Success).value
        taskRepo.setTaskArchived(archivedBill.id, true)

        // Due-date change from day 15 -> day 20
        val movedBill = (taskRepo.createTask("Moved Bill", taskType = TaskType.BILL, expectedAmountPaise = 70_000L, dueDate = day15) as AppResult.Success).value
        taskRepo.updateTask(movedBill.id, movedBill.title, "", TaskType.BILL, 70_000L, LocalDate.of(2026, 5, 20))

        // Voided expense & transfer on day 15
        val voidTx = (ledgerRepo.recordIncomeOrExpense(false, 90_000L, bank.id, "cat_exp_food", day15) as AppResult.Success).value
        ledgerRepo.voidTransaction(voidTx.id)
        ledgerRepo.transferBetweenAccounts(bank.id, cash.id, 40_000L, day15)

        val cal = FinancialCalendarCalculator.summarizeMonth(
            month = YearMonth.of(2026, 5),
            today = day15,
            transactions = ledgerRepo.observeTransactions(includeVoided = false).first(),
            tasks = taskRepo.observeTasks(includeArchived = false).first(),
        )
        // Expenses on day 15: 120k + 100k = 220k (voided 90k & transfer 40k excluded)
        assertEquals(220_000L, cal.monthExpensePaise)
        // Unpaid obligations remaining: 200k (completed unpaid) + 180k (partial remaining) + 70k (moved on day 20) = 450k
        assertEquals(450_000L, cal.scheduledObligationsRemainingPaise)

        val summary15 = cal.daysByDate[day15]!!
        assertEquals(380_000L, summary15.pendingObligationsPaise) // 200k + 180k
        assertEquals(1, summary15.completedUnpaidTasksCount)
        assertEquals(1, summary15.transferCount)
        assertTrue(summary15.hasUnpaidObligation)

        val summary20 = cal.daysByDate[LocalDate.of(2026, 5, 20)]!!
        assertEquals(70_000L, summary20.pendingObligationsPaise)

        // Timezone switch does not alter LocalDate epoch-day matching
        currentZone = ZoneId.of("America/Los_Angeles")
        assertEquals(day15, ledgerRepo.observeTransactions().first().first().transactionDate)
    }
}
