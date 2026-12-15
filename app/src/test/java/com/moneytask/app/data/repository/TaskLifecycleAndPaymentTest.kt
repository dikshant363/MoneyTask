package com.moneytask.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.PaymentStatus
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TaskLifecycleAndPaymentTest {

    private lateinit var db: MoneyTaskDatabase
    private lateinit var accountRepo: RoomAccountRepository
    private lateinit var categoryRepo: RoomCategoryRepository
    private lateinit var ledgerRepo: RoomLedgerRepository
    private lateinit var taskRepo: RoomTaskRepository

    private val fixedDate = LocalDate.of(2026, 12, 14)
    private val fixedClock = object : ClockProvider {
        override fun nowInstant(): Instant = Instant.ofEpochMilli(1_797_236_400_000L)
        override fun today(): LocalDate = fixedDate
        override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
    }
    private val directDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directExecutor = Executor { it.run() }
        db = Room.inMemoryDatabaseBuilder(context, MoneyTaskDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .addCallback(
                object : RoomDatabase.Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        db.execSQL("PRAGMA foreign_keys=ON;")
                    }
                },
            )
            .build()

        accountRepo = RoomAccountRepository(db, fixedClock, directDispatchers)
        categoryRepo = RoomCategoryRepository(db, fixedClock, directDispatchers)
        ledgerRepo = RoomLedgerRepository(db, fixedClock, directDispatchers)
        taskRepo = RoomTaskRepository(db, fixedClock, directDispatchers)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `task lifecycle edit cancel archive reopen and invalid state guards work strictly`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 500_000L) as AppResult.Success).value

        val created = (taskRepo.createTask(
            title = "Electricity Bill",
            description = "BESCOM Dec",
            taskType = TaskType.BILL,
            expectedAmountPaise = 200_000L,
            dueDate = fixedDate.plusDays(2),
            priority = TaskPriority.MEDIUM,
            defaultCategoryId = "cat_exp_utilities",
            reminderDaysBefore = 1,
        ) as AppResult.Success).value

        // Mark reminded stage, then edit dueDate -> resets lastRemindedStage
        taskRepo.markReminderStage(created.id, "UPCOMING:2026-12-15")
        val updated = (taskRepo.updateTask(
            taskId = created.id,
            title = "Electricity Bill Revised",
            description = "Updated meter reading",
            taskType = TaskType.BILL,
            expectedAmountPaise = 250_000L,
            dueDate = fixedDate.plusDays(4),
            priority = TaskPriority.URGENT,
            defaultCategoryId = "cat_exp_utilities",
            reminderDaysBefore = 3,
        ) as AppResult.Success).value
        assertEquals(TaskPriority.URGENT, updated.priority)
        assertNull(updated.lastRemindedStage)
        assertNotNull(updated.reminderAtMillis)

        // Complete without payment -> stays UNPAID
        assertTrue(taskRepo.setTaskCompleted(created.id, true) is AppResult.Success)
        val afterComplete = taskRepo.observeTasks().first().first { it.id == created.id }
        assertEquals(TaskWorkflowStatus.COMPLETED, afterComplete.workflowStatus)
        assertEquals(PaymentStatus.UNPAID, afterComplete.paymentStatus)

        // Partial payment while task is reopened
        assertTrue(taskRepo.reopenTask(created.id) is AppResult.Success)
        assertTrue(
            taskRepo.recordTaskPayment(
                taskId = created.id,
                accountId = bank.id,
                categoryId = "cat_exp_utilities",
                paymentAmountPaise = 100_000L,
                transactionDate = fixedDate,
            ) is AppResult.Success,
        )

        // Lowering expected amount below paid amount must fail cleanly
        assertTrue(
            taskRepo.updateTask(
                taskId = created.id,
                title = "Electricity Bill Revised",
                taskType = TaskType.BILL,
                expectedAmountPaise = 50_000L,
                dueDate = fixedDate.plusDays(4),
            ) is AppResult.Error,
        )

        // Cancelling keeps linked payment history & derived paid amount intact
        assertTrue(taskRepo.cancelTask(created.id) is AppResult.Success)
        val cancelled = taskRepo.observeTasks().first().first { it.id == created.id }
        assertEquals(TaskWorkflowStatus.CANCELLED, cancelled.workflowStatus)
        assertEquals(100_000L, cancelled.paidAmountPaise)
        assertEquals(PaymentStatus.PARTIALLY_PAID, cancelled.paymentStatus)

        // Cannot complete or pay a cancelled task without reopening
        assertTrue(taskRepo.setTaskCompleted(created.id, true) is AppResult.Error)
        assertTrue(
            taskRepo.recordTaskPayment(created.id, bank.id, "cat_exp_utilities", 50_000L, fixedDate) is AppResult.Error,
        )

        // Archive hides from default observeTasks() but keeps historically inspectable with includeArchived = true
        assertTrue(taskRepo.setTaskArchived(created.id, true) is AppResult.Success)
        assertTrue(taskRepo.observeTasks(includeArchived = false).first().isEmpty())
        val archivedList = taskRepo.observeTasks(includeArchived = true).first()
        assertEquals(1, archivedList.size)
        assertTrue(archivedList.first().isArchived)

        // Editing or completing archived task must be rejected
        assertTrue(taskRepo.setTaskCompleted(created.id, false) is AppResult.Error)
        assertTrue(
            taskRepo.updateTask(created.id, "X", "", TaskType.BILL, 250_000L, fixedDate) is AppResult.Error,
        )
    }

    @Test
    fun `partial payments full payment voiding overpayment rollback and savings transfer reconcile ledger`() = runTest {
        categoryRepo.seedDefaultCategories()
        val checking = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 1_000_000L) as AppResult.Success).value
        val savings = (accountRepo.createAccount("Emergency Savings", AccountType.SAVINGS, openingAmountPaise = 500_000L) as AppResult.Success).value
        val archivedAcc = (accountRepo.createAccount("Old Card", AccountType.CREDIT_CARD) as AppResult.Success).value
        accountRepo.archiveAccount(archivedAcc.id)

        val bill = (taskRepo.createTask(
            title = "Internet & TV",
            taskType = TaskType.BILL,
            expectedAmountPaise = 300_000L,
            dueDate = fixedDate,
            defaultCategoryId = "cat_exp_utilities",
        ) as AppResult.Success).value

        // Reject archived account, wrong category type, non-existent category (must roll back transaction!)
        assertTrue(taskRepo.recordTaskPayment(bill.id, archivedAcc.id, "cat_exp_utilities", 50_000L, fixedDate) is AppResult.Error)
        assertTrue(taskRepo.recordTaskPayment(bill.id, checking.id, "cat_inc_salary", 50_000L, fixedDate) is AppResult.Error)
        assertTrue(taskRepo.recordTaskPayment(bill.id, checking.id, "non-existent-cat", 50_000L, fixedDate) is AppResult.Error)
        assertEquals(2, ledgerRepo.observeTransactions().first().size) // only the 2 opening balances remain

        // Partial payments 1 & 2
        val p1 = (taskRepo.recordTaskPayment(bill.id, checking.id, "cat_exp_utilities", 120_000L, fixedDate, "Part 1") as AppResult.Success).value
        val p2 = (taskRepo.recordTaskPayment(bill.id, checking.id, "cat_exp_utilities", 180_000L, fixedDate, "Part 2") as AppResult.Success).value

        val paidTask = taskRepo.observeTasks().first().first { it.id == bill.id }
        assertEquals(PaymentStatus.PAID, paidTask.paymentStatus)
        assertEquals(TaskWorkflowStatus.PENDING, paidTask.workflowStatus) // Paid != Completed
        assertEquals(0L, paidTask.remainingAmountPaise)

        // Overpayment rejected
        assertTrue(taskRepo.recordTaskPayment(bill.id, checking.id, "cat_exp_utilities", 1L, fixedDate) is AppResult.Error)

        // Editing a transaction linked to task_payments is blocked
        assertTrue(
            ledgerRepo.editTransaction(
                transactionId = p1.transactionId,
                amountPaise = 100_000L,
                accountId = checking.id,
                fromAccountId = null,
                toAccountId = null,
                categoryId = "cat_exp_utilities",
                transactionDate = fixedDate,
                description = "Edit blocked",
                paymentMethod = PaymentMethod.UPI,
                upiReference = null,
            ) is AppResult.Error,
        )

        // Voiding p2 recalculates paid sum to 120_000, remaining to 180_000, status to PARTIALLY_PAID & updates bank balance
        assertTrue(taskRepo.voidLinkedPaymentTransaction(p2.transactionId, "Bounced") is AppResult.Success)
        val afterVoid = taskRepo.observeTasks().first().first { it.id == bill.id }
        assertEquals(PaymentStatus.PARTIALLY_PAID, afterVoid.paymentStatus)
        assertEquals(180_000L, afterVoid.remainingAmountPaise)

        val paymentHistory = taskRepo.observeTaskPayments(bill.id).first()
        assertEquals(2, paymentHistory.size) // Both active & voided audit row preserved
        assertEquals(1, paymentHistory.count { it.isVoided })

        // Savings task records TRANSFER without inflating expenses or altering total net worth
        val saveTask = (taskRepo.createTask(
            title = "Monthly Emergency Transfer",
            taskType = TaskType.SAVINGS,
            expectedAmountPaise = 200_000L,
            dueDate = fixedDate,
        ) as AppResult.Success).value
        assertTrue(
            taskRepo.recordTaskPayment(
                taskId = saveTask.id,
                accountId = checking.id,
                categoryId = "",
                paymentAmountPaise = 200_000L,
                transactionDate = fixedDate,
                paymentMethod = PaymentMethod.BANK_TRANSFER,
                toAccountId = savings.id,
            ) is AppResult.Success,
        )

        val accountsAfter = accountRepo.observeActiveAccounts().first().associateBy { it.id }
        assertEquals(680_000L, accountsAfter[checking.id]?.derivedBalancePaise) // 10k - 1.2k - 2k
        assertEquals(700_000L, accountsAfter[savings.id]?.derivedBalancePaise) // 5k + 2k
        assertEquals(1_380_000L, accountRepo.observeNetWorthPaise().first())

        val periodTotals = ledgerRepo.observePeriodIncomeExpense(fixedDate.withDayOfMonth(1), fixedDate).first()
        assertEquals(0L to 120_000L, periodTotals) // Savings transfer did NOT count as Expense!
    }

    @Test
    fun `concurrent partial payment attempts cannot exceed expected bill amount`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 1_000_000L) as AppResult.Success).value
        val bill = (taskRepo.createTask(
            title = "Concurrent Bill",
            taskType = TaskType.BILL,
            expectedAmountPaise = 100_000L,
            dueDate = fixedDate,
            defaultCategoryId = "cat_exp_utilities",
        ) as AppResult.Success).value

        val results = (1..4).map {
            async {
                taskRepo.recordTaskPayment(bill.id, bank.id, "cat_exp_utilities", 60_000L, fixedDate)
            }
        }.awaitAll()

        assertEquals(1, results.count { it is AppResult.Success })
        assertEquals(3, results.count { it is AppResult.Error })
        val task = taskRepo.observeTasks().first().first { it.id == bill.id }
        assertEquals(60_000L, task.paidAmountPaise)
        assertEquals(40_000L, task.remainingAmountPaise)
    }
}
