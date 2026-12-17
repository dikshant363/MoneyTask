package com.moneytask.app.feature.tasks

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.core.notifications.ReminderPreferencesRepository
import com.moneytask.app.core.notifications.ReminderScheduler
import com.moneytask.app.data.repository.RoomAccountRepository
import com.moneytask.app.data.repository.RoomCategoryRepository
import com.moneytask.app.data.repository.RoomTaskRepository
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.PaymentStatus
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.domain.model.TaskWorkflowStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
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
class TasksViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var db: MoneyTaskDatabase
    private lateinit var accountRepo: RoomAccountRepository
    private lateinit var categoryRepo: RoomCategoryRepository
    private lateinit var taskRepo: RoomTaskRepository
    private val cancelledTaskIds = mutableListOf<String>()
    private val scheduledTasks = mutableListOf<String>()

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
    private val fakePrefsRepo = object : ReminderPreferencesRepository {
        private val flow = MutableStateFlow(ReminderPreferences())
        override fun observePreferences(): Flow<ReminderPreferences> = flow
        override suspend fun getPreferences(): ReminderPreferences = flow.value
        override suspend fun setRemindersEnabled(enabled: Boolean) { flow.value = flow.value.copy(remindersEnabled = enabled) }
        override suspend fun setOverdueRemindersEnabled(enabled: Boolean) { flow.value = flow.value.copy(overdueRemindersEnabled = enabled) }
        override suspend fun setHideAmountsInNotifications(hide: Boolean) { flow.value = flow.value.copy(hideAmountsInNotifications = hide) }
        override suspend fun setAllPreferences(preferences: ReminderPreferences) { flow.value = preferences }
    }
    private val fakeScheduler = object : ReminderScheduler {
        override fun ensurePeriodicReconciliation() = Unit
        override fun scheduleOrCancelForTask(task: MoneyTask) { scheduledTasks.add(task.id) }
        override fun cancelForTask(taskId: String) { cancelledTaskIds.add(taskId) }
        override fun triggerImmediateReconciliation() = Unit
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
        taskRepo = RoomTaskRepository(db, fixedClock, dispatchers)
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `completing bill keeps payment unpaid and recording partial payment preserves pending workflow`() = runTest {
        categoryRepo.seedDefaultCategories()
        val bank = (accountRepo.createAccount("HDFC", AccountType.BANK, openingAmountPaise = 1_000_000L) as AppResult.Success).value
        val bill = (taskRepo.createTask(
            title = "Rent Invoice",
            taskType = TaskType.BILL,
            expectedAmountPaise = 500_000L,
            dueDate = fixedDate.minusDays(1),
            defaultCategoryId = "cat_exp_rent",
            reminderDaysBefore = 1,
        ) as AppResult.Success).value

        val vm = TasksViewModel(taskRepo, accountRepo, categoryRepo, fakePrefsRepo, fakeScheduler, fixedClock)

        // Overdue filter catches it
        vm.selectFilter(TaskFilterTab.OVERDUE)
        assertEquals(1, vm.uiState.value.visibleCount)

        // Complete task -> cancels reminder, moves to COMPLETED tab, MUST stay UNPAID
        vm.toggleTaskCompletion(bill)
        assertTrue(cancelledTaskIds.contains(bill.id))
        vm.selectFilter(TaskFilterTab.COMPLETED)
        val completedRow = vm.uiState.value.sections.first().items.first().task
        assertEquals(TaskWorkflowStatus.COMPLETED, completedRow.workflowStatus)
        assertEquals(PaymentStatus.UNPAID, completedRow.paymentStatus)

        // Reopen and record partial payment via TasksViewModel keypad -> PARTIALLY_PAID & stays PENDING
        vm.toggleTaskCompletion(completedRow)
        vm.selectFilter(TaskFilterTab.PENDING)
        val reopened = vm.uiState.value.sections.first().items.first().task
        vm.openPaymentSheet(reopened)
        vm.onPaymentClearAmount()
        "2000".forEach { vm.onPaymentDigit(it) }
        vm.submitTaskPayment()

        val afterPay = vm.uiState.value.sections.first().items.first().task
        assertEquals(TaskWorkflowStatus.PENDING, afterPay.workflowStatus)
        assertEquals(PaymentStatus.PARTIALLY_PAID, afterPay.paymentStatus)
        assertEquals(300_000L, afterPay.remainingAmountPaise)
    }
}
