package com.moneytask.app.data.repository

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.data.local.entity.BudgetEntity
import com.moneytask.app.data.local.entity.ImportBatchEntity
import com.moneytask.app.data.local.entity.MoneyTaskEntity
import com.moneytask.app.data.local.entity.TaskPaymentEntity
import com.moneytask.app.data.local.entity.TransactionEntity
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.Budget
import com.moneytask.app.domain.model.BudgetPeriod
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.ImportBatch
import com.moneytask.app.domain.model.ImportStatus
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.PaymentStatus
import com.moneytask.app.domain.model.RecurrenceCalculator
import com.moneytask.app.domain.model.RecurrenceFrequency
import com.moneytask.app.domain.model.RecurringRule
import com.moneytask.app.domain.model.SavingsGoal
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.domain.model.TaskWorkflowStatus
import com.moneytask.app.domain.model.TransactionType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FinancialInvariantsTest {

    private lateinit var db: MoneyTaskDatabase
    private lateinit var accountRepo: RoomAccountRepository
    private lateinit var categoryRepo: RoomCategoryRepository
    private lateinit var ledgerRepo: RoomLedgerRepository
    private lateinit var taskRepo: RoomTaskRepository
    private lateinit var budgetRepo: RoomBudgetRepository
    private lateinit var goalRepo: RoomGoalRepository
    private lateinit var importBatchRepo: RoomImportBatchRepository

    private val fixedDate = LocalDate.of(2026, 12, 13)
    private val fixedClock = object : ClockProvider {
        override fun nowInstant(): Instant = Instant.ofEpochMilli(1_797_150_000_000L)
        override fun today(): LocalDate = fixedDate
        override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
    }
    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MoneyTaskDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(
                object : RoomDatabase.Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        db.execSQL("PRAGMA foreign_keys=ON;")
                    }
                },
            )
            .build()

        accountRepo = RoomAccountRepository(db, fixedClock, testDispatchers)
        categoryRepo = RoomCategoryRepository(db, fixedClock, testDispatchers)
        ledgerRepo = RoomLedgerRepository(db, fixedClock, testDispatchers)
        taskRepo = RoomTaskRepository(db, fixedClock, testDispatchers)
        budgetRepo = RoomBudgetRepository(db, testDispatchers)
        goalRepo = RoomGoalRepository(db, fixedClock, testDispatchers)
        importBatchRepo = RoomImportBatchRepository(db, testDispatchers)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `repeated category seeding is idempotent and preserves custom categories`() = runTest {
        categoryRepo.seedDefaultCategories()
        categoryRepo.seedDefaultCategories()
        categoryRepo.seedDefaultCategories()

        val defaults = categoryRepo.observeActiveCategories().first()
        assertEquals(18, defaults.size)
        assertEquals(12, defaults.count { it.categoryType == CategoryType.EXPENSE })
        assertEquals(6, defaults.count { it.categoryType == CategoryType.INCOME })

        val custom = categoryRepo.createCategory("Investments", CategoryType.EXPENSE, "trending_up", "emerald")
        assertTrue(custom is AppResult.Success)
        categoryRepo.seedDefaultCategories()

        val afterCustom = categoryRepo.observeActiveCategories().first()
        assertEquals(19, afterCustom.size)
        assertTrue(afterCustom.any { it.name == "Investments" && !it.isDefault })
    }

    @Test
    fun `opening balance is auditable ledger entry excluded from income and expense`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 10_000_000L) as AppResult.Success).value
        val card = (accountRepo.createAccount("Credit Card", AccountType.CREDIT_CARD, openingAmountPaise = 1_500_000L, openingIsLiability = true) as AppResult.Success).value

        val accounts = accountRepo.observeActiveAccounts().first()
        assertEquals(10_000_000L, accounts.first { it.id == bank.id }.derivedBalancePaise)
        assertEquals(-1_500_000L, accounts.first { it.id == card.id }.derivedBalancePaise)
        assertEquals(8_500_000L, accountRepo.observeNetWorthPaise().first())

        val (income, expense) = ledgerRepo.observePeriodIncomeExpense(fixedDate.minusDays(1), fixedDate.plusDays(1)).first()
        assertEquals(0L, income)
        assertEquals(0L, expense)

        val entries = ledgerRepo.observeTransactions().first()
        assertEquals(2, entries.size)
        assertTrue(entries.any { it.transactionType == TransactionType.OPENING_BALANCE })
        assertTrue(entries.any { it.transactionType == TransactionType.OPENING_LIABILITY })
    }

    @Test
    fun `income expense voiding and transfers maintain exact ledger balances and net worth`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("Bank", AccountType.BANK, openingAmountPaise = 5_000_000L) as AppResult.Success).value
        val cash = (accountRepo.createAccount("Cash", AccountType.CASH, openingAmountPaise = 1_000_000L) as AppResult.Success).value

        ledgerRepo.recordIncomeOrExpense(
            isIncome = true,
            amountPaise = 3_000_000L,
            accountId = bank.id,
            categoryId = "cat_inc_salary",
            transactionDate = fixedDate,
            description = "Salary",
        )
        val foodTx = (ledgerRepo.recordIncomeOrExpense(
            isIncome = false,
            amountPaise = 250_000L,
            accountId = bank.id,
            categoryId = "cat_exp_food",
            transactionDate = fixedDate,
            description = "Lunch",
            paymentMethod = PaymentMethod.UPI,
        ) as AppResult.Success).value

        ledgerRepo.transferBetweenAccounts(
            fromAccountId = bank.id,
            toAccountId = cash.id,
            amountPaise = 1_000_000L,
            transactionDate = fixedDate,
            description = "ATM withdrawal",
        )

        var accounts = accountRepo.observeActiveAccounts().first()
        // Bank: 50,000 + 30,000 - 2,500 - 10,000 = 67,500 -> 6,750,000 paise
        assertEquals(6_750_000L, accounts.first { it.id == bank.id }.derivedBalancePaise)
        // Cash: 10,000 + 10,000 = 20,000 -> 2,000,000 paise
        assertEquals(2_000_000L, accounts.first { it.id == cash.id }.derivedBalancePaise)
        // Net worth = 87,500 -> 8,750,000 paise (transfer did not alter net worth)
        assertEquals(8_750_000L, accountRepo.observeNetWorthPaise().first())

        val (income, expense) = ledgerRepo.observePeriodIncomeExpense(fixedDate, fixedDate).first()
        assertEquals(3_000_000L, income)
        assertEquals(250_000L, expense)

        // Failed transfer must leave both accounts untouched
        val failedTransfer = ledgerRepo.transferBetweenAccounts(bank.id, "missing-acc", 50_000L, fixedDate)
        assertTrue(failedTransfer is AppResult.Error)
        assertEquals(8_750_000L, accountRepo.observeNetWorthPaise().first())

        // Voiding expense restores bank balance and removes it from expense totals while preserving audit history
        ledgerRepo.voidTransaction(foodTx.id)
        accounts = accountRepo.observeActiveAccounts().first()
        assertEquals(7_000_000L, accounts.first { it.id == bank.id }.derivedBalancePaise)
        val (_, expenseAfterVoid) = ledgerRepo.observePeriodIncomeExpense(fixedDate, fixedDate).first()
        assertEquals(0L, expenseAfterVoid)
        assertEquals(1, ledgerRepo.observeTransactions(includeVoided = true).first().count { it.isVoided })
    }

    @Test
    fun `task completion is separate from payment partial payment and overpayment is blocked`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("Bank", AccountType.BANK, openingAmountPaise = 10_000_000L) as AppResult.Success).value
        val billTask = (taskRepo.createTask(
            title = "Electricity Bill",
            taskType = TaskType.BILL,
            expectedAmountPaise = 500_000L,
            dueDate = fixedDate.plusDays(2),
            defaultCategoryId = "cat_exp_utilities",
        ) as AppResult.Success).value

        // Completing task workflow does NOT mark bill paid
        taskRepo.setTaskCompleted(billTask.id, completed = true)
        var task = taskRepo.observeTasks().first().single()
        assertEquals(TaskWorkflowStatus.COMPLETED, task.workflowStatus)
        assertEquals(PaymentStatus.UNPAID, task.paymentStatus)
        assertEquals(500_000L, task.remainingAmountPaise)

        // Partial payment (2,000 of 5,000)
        val part1 = taskRepo.recordTaskPayment(
            taskId = billTask.id,
            accountId = bank.id,
            categoryId = "cat_exp_utilities",
            paymentAmountPaise = 200_000L,
            transactionDate = fixedDate,
        )
        assertTrue(part1 is AppResult.Success)

        task = taskRepo.observeTasks().first().single()
        assertEquals(PaymentStatus.PARTIALLY_PAID, task.paymentStatus)
        assertEquals(200_000L, task.paidAmountPaise)
        assertEquals(300_000L, task.remainingAmountPaise)

        // Overpayment (3,500 when 3,000 remains) MUST fail and keep ledger untouched
        val overpay = taskRepo.recordTaskPayment(
            taskId = billTask.id,
            accountId = bank.id,
            categoryId = "cat_exp_utilities",
            paymentAmountPaise = 350_000L,
            transactionDate = fixedDate,
        )
        assertTrue(overpay is AppResult.Error)
        assertEquals(9_800_000L, accountRepo.observeNetWorthPaise().first())

        // Remaining exact payment marks task PAID
        val part2 = taskRepo.recordTaskPayment(
            taskId = billTask.id,
            accountId = bank.id,
            categoryId = "cat_exp_utilities",
            paymentAmountPaise = 300_000L,
            transactionDate = fixedDate,
        )
        assertTrue(part2 is AppResult.Success)
        task = taskRepo.observeTasks().first().single()
        assertEquals(PaymentStatus.PAID, task.paymentStatus)
        assertEquals(0L, task.remainingAmountPaise)
        assertEquals(9_500_000L, accountRepo.observeNetWorthPaise().first())

        // Voiding one payment reverts task back to PARTIALLY_PAID
        ledgerRepo.voidTransaction((part2 as AppResult.Success).value.transactionId)
        task = taskRepo.observeTasks().first().single()
        assertEquals(PaymentStatus.PARTIALLY_PAID, task.paymentStatus)
        assertEquals(300_000L, task.remainingAmountPaise)
    }

    @Test
    fun `recurring rule generation is idempotent and handles month end clamping`() = runTest {
        categoryRepo.seedDefaultCategories()
        assertEquals(
            LocalDate.of(2026, 2, 28),
            RecurrenceCalculator.nextDate(LocalDate.of(2026, 1, 31), RecurrenceFrequency.MONTHLY, 1),
        )
        assertEquals(
            LocalDate.of(2024, 2, 29),
            RecurrenceCalculator.nextDate(LocalDate.of(2024, 1, 31), RecurrenceFrequency.MONTHLY, 1),
        )

        val rule = RecurringRule(
            id = "rule-rent",
            title = "Monthly Rent",
            taskType = TaskType.BILL,
            expectedAmountPaise = 2_000_000L,
            defaultCategoryId = "cat_exp_rent",
            frequency = RecurrenceFrequency.MONTHLY,
            interval = 1,
            startDate = LocalDate.of(2026, 1, 31),
            nextOccurrence = LocalDate.of(2026, 1, 31),
            timezone = "Asia/Kolkata",
            enabled = true,
        )
        taskRepo.saveRecurringRule(rule)

        val firstRun = (taskRepo.materializeDueRecurringTasks(LocalDate.of(2026, 3, 5)) as AppResult.Success).value
        assertEquals(2, firstRun) // Jan 31 and Feb 28
        val retryRun = (taskRepo.materializeDueRecurringTasks(LocalDate.of(2026, 3, 5)) as AppResult.Success).value
        assertEquals(0, retryRun)

        val tasks = taskRepo.observeTasks().first()
        assertEquals(2, tasks.size)
        assertEquals(listOf(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28)), tasks.map { it.dueDate })
        // Zero financial transactions auto-created by recurring task materialization
        assertEquals(0, ledgerRepo.observeTransactions().first().size)
    }

    @Test
    fun `budgets track only qualifying non voided category expenses and goals do not double count net worth`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("Bank", AccountType.BANK, openingAmountPaise = 10_000_000L) as AppResult.Success).value
        val savings = (accountRepo.createAccount("Savings", AccountType.SAVINGS, openingAmountPaise = 0L) as AppResult.Success).value

        budgetRepo.upsertBudget(
            Budget(
                id = "b-food",
                categoryId = "cat_exp_food",
                limitPaise = 500_000L,
                period = BudgetPeriod.MONTHLY,
                startDate = fixedDate.withDayOfMonth(1),
            ),
        )
        ledgerRepo.recordIncomeOrExpense(false, 120_000L, bank.id, "cat_exp_food", fixedDate)
        val voidedFood = (ledgerRepo.recordIncomeOrExpense(false, 80_000L, bank.id, "cat_exp_food", fixedDate) as AppResult.Success).value
        ledgerRepo.voidTransaction(voidedFood.id)
        ledgerRepo.transferBetweenAccounts(bank.id, savings.id, 3_000_000L, fixedDate)

        val budget = budgetRepo.observeBudgetsForRange(fixedDate.withDayOfMonth(1), fixedDate.withDayOfMonth(31)).first().single()
        assertEquals(120_000L, budget.spentPaise)
        assertEquals(380_000L, budget.remainingPaise)

        // Savings goal allocation does NOT alter net worth or account balances
        goalRepo.createGoal(SavingsGoal(id = "goal-ef", title = "Emergency Fund", targetPaise = 5_000_000L))
        goalRepo.recordAllocation("goal-ef", 3_000_000L)
        assertTrue(goalRepo.recordAllocation("goal-ef", -4_000_000L) is AppResult.Error)

        val goal = goalRepo.observeGoals().first().single()
        assertEquals(3_000_000L, goal.allocatedPaise)
        assertEquals(2_000_000L, goal.remainingPaise)
        assertEquals(9_880_000L, accountRepo.observeNetWorthPaise().first())
    }

    @Test
    fun `foreign key and unique constraints are enforced at SQLite level`() = runTest {
        categoryRepo.seedDefaultCategories()
        importBatchRepo.recordBatch(
            ImportBatch("batch-1", "hdfc.csv", 100L, 1, ImportStatus.COMPLETED),
        )
        assertEquals(1, importBatchRepo.observeBatches().first().size)

        // Foreign key failure: transaction referencing nonexistent account
        assertThrows(SQLiteConstraintException::class.java) {
            kotlinx.coroutines.runBlocking {
                db.transactionDao().insert(
                    TransactionEntity(
                        id = "bad-tx",
                        transactionType = TransactionType.EXPENSE,
                        amountPaise = 1000L,
                        accountId = "non-existent",
                        categoryId = "cat_exp_food",
                        transactionDate = fixedDate,
                        createdAt = 1L,
                        updatedAt = 1L,
                    ),
                )
            }
        }

        // Unique constraint on occurrence_key
        db.moneyTaskDao().insert(
            MoneyTaskEntity(
                id = "t1",
                title = "Task 1",
                taskType = TaskType.BILL,
                expectedAmountPaise = 100L,
                dueDate = fixedDate,
                occurrenceKey = "rule1:20000",
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )
        assertThrows(SQLiteConstraintException::class.java) {
            kotlinx.coroutines.runBlocking {
                db.moneyTaskDao().insert(
                    MoneyTaskEntity(
                        id = "t2",
                        title = "Task 2",
                        taskType = TaskType.BILL,
                        expectedAmountPaise = 100L,
                        dueDate = fixedDate,
                        occurrenceKey = "rule1:20000",
                        createdAt = 1L,
                        updatedAt = 1L,
                    ),
                )
            }
        }

        // Unique constraint on budgets (category_id, period, start_date)
        db.budgetDao().upsert(BudgetEntity("b1", "cat_exp_food", 1000L, "INR", BudgetPeriod.MONTHLY, fixedDate))
        // Unique constraint on task_payments (task_id, transaction_id)
        val bank = (accountRepo.createAccount("Bank", AccountType.BANK) as AppResult.Success).value
        val tx = (ledgerRepo.recordIncomeOrExpense(false, 100L, bank.id, "cat_exp_food", fixedDate) as AppResult.Success).value
        db.taskPaymentDao().insert(TaskPaymentEntity("tp1", "t1", tx.id, 100L, 1L))
        assertThrows(SQLiteConstraintException::class.java) {
            kotlinx.coroutines.runBlocking {
                db.taskPaymentDao().insert(TaskPaymentEntity("tp2", "t1", tx.id, 50L, 2L))
            }
        }
    }

    @Test
    fun `auditable edit voids original with replacement id and preserves ledger balance`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 1_000_000L) as AppResult.Success).value
        val orig = (ledgerRepo.recordIncomeOrExpense(
            isIncome = false,
            amountPaise = 150_000L,
            accountId = bank.id,
            categoryId = "cat_exp_food",
            transactionDate = fixedDate,
            description = "Dinner",
            paymentMethod = PaymentMethod.UPI,
            upiReference = "UPI-ORIG",
        ) as AppResult.Success).value

        val editedRes = ledgerRepo.editTransaction(
            transactionId = orig.id,
            amountPaise = 200_000L,
            accountId = bank.id,
            fromAccountId = null,
            toAccountId = null,
            categoryId = "cat_exp_groceries",
            transactionDate = fixedDate.minusDays(1),
            description = "Weekly groceries",
            paymentMethod = PaymentMethod.UPI,
            upiReference = "UPI-EDIT",
        )
        assertTrue(editedRes is AppResult.Success)
        val replacement = (editedRes as AppResult.Success).value

        // Active balance reflects only replacement (10,000 - 2,000 = 8,000)
        val updatedBank = accountRepo.observeActiveAccounts().first().first { it.id == bank.id }
        assertEquals(800_000L, updatedBank.derivedBalancePaise)

        // Voided audit trail contains original linking to replacement
        val allWithVoided = ledgerRepo.observeTransactions(includeVoided = true).first()
        val archivedOrig = allWithVoided.first { it.id == orig.id }
        assertTrue(archivedOrig.isVoided)
        assertEquals("Replaced by edit", archivedOrig.voidReason)
        assertEquals(replacement.id, archivedOrig.replacedByTransactionId)

        // Attempting to edit an already voided entry fails cleanly
        val doubleEdit = ledgerRepo.editTransaction(
            transactionId = orig.id,
            amountPaise = 50_000L,
            accountId = bank.id,
            fromAccountId = null,
            toAccountId = null,
            categoryId = "cat_exp_food",
            transactionDate = fixedDate,
            description = "Should fail",
            paymentMethod = PaymentMethod.CASH,
            upiReference = null,
        )
        assertTrue(doubleEdit is AppResult.Error)
    }

    @Test
    fun `search date range type filter and void reason filter accurately`() = runTest {
        categoryRepo.seedDefaultCategories()
        val hdfc = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 500_000L) as AppResult.Success).value
        val cash = (accountRepo.createAccount("Cash", AccountType.CASH) as AppResult.Success).value

        val tx1 = (ledgerRepo.recordIncomeOrExpense(
            isIncome = false,
            amountPaise = 45_000L,
            accountId = hdfc.id,
            categoryId = "cat_exp_food",
            transactionDate = LocalDate.of(2026, 12, 10),
            description = "Swiggy lunch",
            paymentMethod = PaymentMethod.UPI,
            upiReference = "4321998877",
        ) as AppResult.Success).value

        ledgerRepo.recordIncomeOrExpense(
            isIncome = false,
            amountPaise = 12_000L,
            accountId = cash.id,
            categoryId = "cat_exp_transport",
            transactionDate = LocalDate.of(2026, 11, 29),
            description = "Auto rickshaw",
            paymentMethod = PaymentMethod.CASH,
        )

        ledgerRepo.transferBetweenAccounts(hdfc.id, cash.id, 100_000L, LocalDate.of(2026, 12, 12), "ATM cash")

        // Search by UPI ref or note
        val upiMatches = ledgerRepo.observeTransactions(searchQuery = "432199").first()
        assertEquals(1, upiMatches.size)
        assertEquals(tx1.id, upiMatches.first().id)

        // Date boundary: Dec 1 to Dec 31 excludes Nov 29
        val decIncomeExpense = ledgerRepo.observePeriodIncomeExpense(
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
        ).first()
        assertEquals(0L to 45_000L, decIncomeExpense)

        // Void tx1 with explicit reason & confirm active query excludes it while includeVoided retains it
        val voidRes = ledgerRepo.voidTransaction(tx1.id, "Duplicate swipe")
        assertTrue(voidRes is AppResult.Success)

        val activeFiltered = ledgerRepo.observeTransactions(transactionType = TransactionType.EXPENSE, includeVoided = false).first()
        assertEquals(1, activeFiltered.size) // only Auto rickshaw

        val withVoided = ledgerRepo.observeTransactions(transactionType = TransactionType.EXPENSE, includeVoided = true).first()
        val voidedEntry = withVoided.first { it.id == tx1.id }
        assertEquals("Duplicate swipe", voidedEntry.voidReason)
    }

    @Test
    fun `account and category update archive and usage-aware delete protect referenced history`() = runTest {
        categoryRepo.seedDefaultCategories()
        val acc = (accountRepo.createAccount("ICICI", AccountType.BANK, openingAmountPaise = 100_000L) as AppResult.Success).value
        val unusedAcc = (accountRepo.createAccount("Temp Wallet", AccountType.WALLET) as AppResult.Success).value

        val customUsedCat = (categoryRepo.createCategory("Coffee", CategoryType.EXPENSE, "cafe", "amber") as AppResult.Success).value
        val customUnusedCat = (categoryRepo.createCategory("Hobbies", CategoryType.EXPENSE, "star", "blue") as AppResult.Success).value

        assertTrue(accountRepo.updateAccount(acc.id, "ICICI Salary", AccountType.BANK) is AppResult.Success)
        assertTrue(categoryRepo.updateCategory(customUsedCat.id, "Specialty Coffee", "cafe", "brown") is AppResult.Success)

        ledgerRepo.recordIncomeOrExpense(false, 25_000L, acc.id, customUsedCat.id, fixedDate, "Latte")

        // Archiving works cleanly and preserves derived net worth across archived accounts
        assertTrue(accountRepo.archiveAccount(acc.id) is AppResult.Success)
        assertTrue(accountRepo.observeActiveAccounts().first().none { it.id == acc.id })
        assertEquals(75_000L, accountRepo.observeNetWorthPaise().first())
        assertTrue(accountRepo.unarchiveAccount(acc.id) is AppResult.Success)
        assertEquals(1, accountRepo.observeActiveAccounts().first().count { it.id == acc.id })

        // Deleting referenced account/category fails; deleting unused succeeds
        assertTrue(accountRepo.deleteAccountIfUnused(acc.id) is AppResult.Error)
        assertTrue(accountRepo.deleteAccountIfUnused(unusedAcc.id) is AppResult.Success)

        assertTrue(categoryRepo.deleteCategoryIfUnused(customUsedCat.id) is AppResult.Error)
        assertTrue(categoryRepo.deleteCategoryIfUnused(customUnusedCat.id) is AppResult.Success)
    }

    @Test
    fun `concurrent writes across ledger reconcile exact derived balances`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("Concurrent Bank", AccountType.BANK, openingAmountPaise = 1_000_000L) as AppResult.Success).value

        val jobs = (1..20).map { i ->
            async {
                ledgerRepo.recordIncomeOrExpense(
                    isIncome = i % 2 == 0,
                    amountPaise = 10_000L,
                    accountId = bank.id,
                    categoryId = if (i % 2 == 0) "cat_inc_salary" else "cat_exp_food",
                    transactionDate = fixedDate,
                    description = "Tx $i",
                )
            }
        }
        val results = jobs.awaitAll()
        assertTrue(results.all { it is AppResult.Success })
        // 10 credits of 10,000 + 10 debits of 10,000 => net change 0 => balance stays 1,000,000
        assertEquals(1_000_000L, accountRepo.observeNetWorthPaise().first())
    }
}
