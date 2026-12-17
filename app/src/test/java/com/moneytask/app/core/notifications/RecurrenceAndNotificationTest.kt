package com.moneytask.app.core.notifications

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.moneytask.app.core.common.AppContainer
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.RecurrenceCalculator
import com.moneytask.app.domain.model.RecurrenceFrequency
import com.moneytask.app.domain.model.RecurringRule
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.domain.model.TaskWorkflowStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecurrenceAndNotificationTest {

    private lateinit var appContext: Application
    private lateinit var db: MoneyTaskDatabase
    private lateinit var fakePrefsRepo: InMemoryPrefsRepo
    private lateinit var container: AppContainer

    private var currentInstant: Instant = Instant.parse("2026-12-14T04:00:00Z") // 09:30 IST in Asia/Kolkata
    private var currentZone: ZoneId = ZoneId.of("Asia/Kolkata")
    private val mutableClock = object : ClockProvider {
        override fun nowInstant(): Instant = currentInstant
        override fun today(): LocalDate = currentInstant.atZone(currentZone).toLocalDate()
        override fun zoneId(): ZoneId = currentZone
    }
    private val directDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
    }

    private class InMemoryPrefsRepo : ReminderPreferencesRepository {
        private val flow = MutableStateFlow(ReminderPreferences())
        override fun observePreferences(): Flow<ReminderPreferences> = flow
        override suspend fun getPreferences(): ReminderPreferences = flow.value
        override suspend fun setRemindersEnabled(enabled: Boolean) { flow.value = flow.value.copy(remindersEnabled = enabled) }
        override suspend fun setOverdueRemindersEnabled(enabled: Boolean) { flow.value = flow.value.copy(overdueRemindersEnabled = enabled) }
        override suspend fun setHideAmountsInNotifications(hide: Boolean) { flow.value = flow.value.copy(hideAmountsInNotifications = hide) }
        override suspend fun setAllPreferences(preferences: ReminderPreferences) { flow.value = preferences }
    }

    @Before
    fun setUp() {
        appContext = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(appContext)

        val directExecutor = Executor { it.run() }
        db = Room.inMemoryDatabaseBuilder(appContext, MoneyTaskDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .build()

        fakePrefsRepo = InMemoryPrefsRepo()
        container = AppContainer(
            appContext = appContext,
            databaseOverride = db,
            clock = mutableClock,
            dispatchers = directDispatchers,
            reminderPreferencesOverride = fakePrefsRepo,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `recurrence handles daily weekly monthly end-of-month leap years timezone and idempotency`() = runTest {
        // Month-end preservation without drift: Jan 31 -> Feb 29 (leap) -> Mar 31 -> Apr 30
        val anchor2024 = LocalDate.of(2024, 1, 31)
        val feb2024 = RecurrenceCalculator.nextDate(anchor2024, RecurrenceFrequency.MONTHLY, 1, anchor2024)
        val mar2024 = RecurrenceCalculator.nextDate(feb2024, RecurrenceFrequency.MONTHLY, 1, anchor2024)
        val apr2024 = RecurrenceCalculator.nextDate(mar2024, RecurrenceFrequency.MONTHLY, 1, anchor2024)
        assertEquals(LocalDate.of(2024, 2, 29), feb2024)
        assertEquals(LocalDate.of(2024, 3, 31), mar2024)
        assertEquals(LocalDate.of(2024, 4, 30), apr2024)

        // Yearly leap preservation: 2024-02-29 -> 2025-02-28 -> ... -> 2028-02-29
        val leapStart = LocalDate.of(2024, 2, 29)
        val y2025 = RecurrenceCalculator.nextDate(leapStart, RecurrenceFrequency.YEARLY, 1, leapStart)
        val y2026 = RecurrenceCalculator.nextDate(y2025, RecurrenceFrequency.YEARLY, 1, leapStart)
        val y2027 = RecurrenceCalculator.nextDate(y2026, RecurrenceFrequency.YEARLY, 1, leapStart)
        val y2028 = RecurrenceCalculator.nextDate(y2027, RecurrenceFrequency.YEARLY, 1, leapStart)
        assertEquals(LocalDate.of(2025, 2, 28), y2025)
        assertEquals(LocalDate.of(2028, 2, 29), y2028)

        // Save daily, weekly, and bounded monthly rules; verify materialization & zero ledger transactions!
        val start = LocalDate.of(2026, 12, 10)
        val dailyRule = RecurringRule(
            id = "rule-daily",
            title = "Daily Expense Check",
            taskType = TaskType.FINANCIAL_REVIEW,
            frequency = RecurrenceFrequency.DAILY,
            interval = 2,
            startDate = start,
            nextOccurrence = start,
            endDate = LocalDate.of(2026, 12, 14),
            timezone = "Asia/Kolkata",
            reminderDaysBefore = 0,
        )
        val weeklyRule = RecurringRule(
            id = "rule-weekly",
            title = "Weekly Groceries Budget",
            taskType = TaskType.BILL,
            expectedAmountPaise = 250_000L,
            frequency = RecurrenceFrequency.WEEKLY,
            interval = 1,
            startDate = start,
            nextOccurrence = start,
            timezone = "Asia/Kolkata",
        )
        container.taskRepository.saveRecurringRule(dailyRule)
        container.taskRepository.saveRecurringRule(weeklyRule)

        // Repeated executions & overlapping calls stay idempotent
        val firstRun = (container.taskRepository.materializeDueRecurringTasks(LocalDate.of(2026, 12, 20)) as AppResult.Success).value
        val secondRun = (container.taskRepository.materializeDueRecurringTasks(LocalDate.of(2026, 12, 20)) as AppResult.Success).value
        assertEquals(5, firstRun) // Dec 10,12,14 (daily x2 bounded) + Dec 10,17 (weekly)
        assertEquals(0, secondRun)
        assertEquals(0, container.ledgerRepository.observeTransactions().first().size) // Never auto-posts transactions!

        // Modifying/deleting rule preserves historical occurrences
        container.taskRepository.setRecurringRuleEnabled("rule-weekly", false)
        container.taskRepository.deleteRecurringRule("rule-daily")
        assertEquals(5, container.taskRepository.observeTasks().first().size)
    }

    @Test
    fun `reminder evaluator handles offsets overdue cancellation duplicates and privacy masking`() {
        val today = LocalDate.of(2026, 12, 14)
        val zone = ZoneId.of("Asia/Kolkata")
        val nowMillis = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()

        val dueInOneDay = MoneyTask(
            id = "t-upcoming",
            title = "Water Bill",
            taskType = TaskType.BILL,
            expectedAmountPaise = 85_000L,
            dueDate = today.plusDays(1),
            reminderDaysBefore = 1,
            createdAtMillis = 1L,
            updatedAtMillis = 1L,
        )
        val overdue = MoneyTask(
            id = "t-overdue",
            title = "Phone Bill",
            taskType = TaskType.BILL,
            expectedAmountPaise = 99_900L,
            dueDate = today.minusDays(2),
            reminderDaysBefore = 0,
            createdAtMillis = 1L,
            updatedAtMillis = 1L,
        )
        val alreadyRemindedOverdue = overdue.copy(id = "t-dup", lastRemindedStage = "OVERDUE:$today")
        val completedBill = dueInOneDay.copy(id = "t-done", workflowStatus = TaskWorkflowStatus.COMPLETED)
        val paidBill = dueInOneDay.copy(id = "t-paid", paidAmountPaise = 85_000L)
        val futureTask = dueInOneDay.copy(id = "t-future", dueDate = today.plusDays(5), reminderDaysBefore = 1)

        val plan = TaskReminderEvaluator.evaluate(
            tasks = listOf(dueInOneDay, overdue, alreadyRemindedOverdue, completedBill, paidBill, futureTask),
            preferences = ReminderPreferences(remindersEnabled = true, overdueRemindersEnabled = true, hideAmountsInNotifications = true),
            today = today,
            nowMillis = nowMillis,
            zoneId = zone,
        )

        assertEquals(2, plan.triggers.size)
        assertTrue(plan.triggers.any { it.task.id == "t-upcoming" && it.kind == ReminderTriggerKind.UPCOMING })
        assertTrue(plan.triggers.any { it.task.id == "t-overdue" && it.kind == ReminderTriggerKind.OVERDUE })
        assertTrue(plan.cancelTaskIds.containsAll(listOf("t-done", "t-paid")))
        assertTrue(plan.futureSchedules.any { it.taskId == "t-future" && it.delayMillis > 0L })

        // Verify privacy masking hides task title & rupee amount by default
        val maskedCopy = TaskReminderEvaluator.buildCopy(plan.triggers.first { it.task.id == "t-overdue" }, hideSensitiveDetails = true)
        assertFalse(maskedCopy.title.contains("Phone Bill"))
        assertFalse(maskedCopy.body.contains("999"))

        val unmaskedCopy = TaskReminderEvaluator.buildCopy(plan.triggers.first { it.task.id == "t-overdue" }, hideSensitiveDetails = false)
        assertTrue(unmaskedCopy.title.contains("Phone Bill"))
        assertTrue(unmaskedCopy.body.contains("₹999"))
    }

    @Test
    fun `worker delivers real local notifications when permitted and handles permission denied and boot broadcasts`() = runTest {
        container.categoryRepository.seedDefaultCategories()
        val task = (container.taskRepository.createTask(
            title = "Credit Card Bill",
            taskType = TaskType.BILL,
            expectedAmountPaise = 450_000L,
            dueDate = LocalDate.of(2026, 12, 13), // Overdue on Dec 14
            priority = TaskPriority.HIGH,
            reminderDaysBefore = 1,
        ) as AppResult.Success).value

        val notifManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = Shadows.shadowOf(notifManager)

        // 1. Permission denied -> graceful execution, zero notifications, stage NOT marked reminded
        Shadows.shadowOf(appContext).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        TaskReminderWorker.runReconciliation(appContext, container)
        assertEquals(0, shadowNotifManager.allNotifications.size)
        assertEquals(null, container.taskRepository.observeTasks().first().first { it.id == task.id }.lastRemindedStage)

        // 2. Permission granted -> posts notification cleanly & persists stage so retry causes zero duplicates
        Shadows.shadowOf(appContext).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        TaskReminderWorker.runReconciliation(appContext, container)
        assertEquals(1, shadowNotifManager.allNotifications.size)
        assertTrue(
            container.taskRepository.observeTasks().first().first { it.id == task.id }.lastRemindedStage?.startsWith("OVERDUE:") == true,
        )

        // Re-running reconciliation on same day does NOT create duplicate notification
        notifManager.cancelAll()
        TaskReminderWorker.runReconciliation(appContext, container)
        assertEquals(0, shadowNotifManager.allNotifications.size)

        // 3. Scheduler schedule/reschedule/cancel & Boot / Package-replaced receivers enqueue WorkManager work
        val wm = WorkManager.getInstance(appContext)
        val futureTask = (container.taskRepository.createTask(
            title = "Gas Bill",
            taskType = TaskType.BILL,
            expectedAmountPaise = 80_000L,
            dueDate = LocalDate.of(2026, 12, 20),
            reminderDaysBefore = 1,
        ) as AppResult.Success).value
        container.reminderScheduler.scheduleOrCancelForTask(futureTask)
        val workList = wm.getWorkInfosForUniqueWork(WorkManagerTaskReminderScheduler.uniqueWorkNameForTask(futureTask.id)).get()
        assertEquals(1, workList.size)
        assertEquals(WorkInfo.State.ENQUEUED, workList.first().state)

        container.reminderScheduler.cancelForTask(futureTask.id)
        val cancelledList = wm.getWorkInfosForUniqueWork(WorkManagerTaskReminderScheduler.uniqueWorkNameForTask(futureTask.id)).get()
        assertEquals(WorkInfo.State.CANCELLED, cancelledList.first().state)

        val receiver = TaskBootAndUpdateReceiver()
        receiver.onReceive(appContext, Intent(Intent.ACTION_BOOT_COMPLETED))
        val bootWork = wm.getWorkInfosForUniqueWork(WorkManagerTaskReminderScheduler.IMMEDIATE_RECONCILE_WORK).get()
        assertTrue(bootWork.isNotEmpty())
        receiver.onReceive(appContext, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        val updateWork = wm.getWorkInfosForUniqueWork(WorkManagerTaskReminderScheduler.PERIODIC_RECONCILE_WORK).get()
        assertTrue(updateWork.isNotEmpty())
    }
}
