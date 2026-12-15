package com.moneytask.app.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.moneytask.app.MoneyTaskApplication
import com.moneytask.app.core.common.AppContainer
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.TaskWorkflowStatus
import java.util.concurrent.TimeUnit

interface ReminderScheduler {
    fun ensurePeriodicReconciliation()
    fun scheduleOrCancelForTask(task: MoneyTask)
    fun cancelForTask(taskId: String)
    fun triggerImmediateReconciliation()
}

class WorkManagerTaskReminderScheduler(
    private val appContext: Context,
) : ReminderScheduler {

    private val workManager: WorkManager
        get() = WorkManager.getInstance(appContext)

    override fun ensurePeriodicReconciliation() {
        val periodic = PeriodicWorkRequestBuilder<TaskReminderWorker>(
            12,
            TimeUnit.HOURS,
        ).build()

        workManager.enqueueUniquePeriodicWork(
            PERIODIC_RECONCILE_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            periodic,
        )
    }

    override fun scheduleOrCancelForTask(task: MoneyTask) {
        if (task.isArchived || task.workflowStatus != TaskWorkflowStatus.PENDING || task.reminderDaysBefore == null) {
            cancelForTask(task.id)
            return
        }
        val now = System.currentTimeMillis()
        val delayMillis = ((task.reminderAtMillis ?: now) - now).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<TaskReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkNameForTask(task.id),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun cancelForTask(taskId: String) {
        workManager.cancelUniqueWork(uniqueWorkNameForTask(taskId))
        TaskNotificationDisplayer.cancelTaskNotification(appContext, taskId)
    }

    override fun triggerImmediateReconciliation() {
        val request = OneTimeWorkRequestBuilder<TaskReminderWorker>().build()
        workManager.enqueueUniqueWork(
            IMMEDIATE_RECONCILE_WORK,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    companion object {
        const val PERIODIC_RECONCILE_WORK = "moneytask_periodic_reminder_reconcile"
        const val IMMEDIATE_RECONCILE_WORK = "moneytask_immediate_reminder_reconcile"
        fun uniqueWorkNameForTask(taskId: String): String = "moneytask_reminder_$taskId"
    }
}

class TaskReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? MoneyTaskApplication ?: return Result.success()
        val container = app.appContainer
        return runReconciliation(applicationContext, container)
    }

    companion object {
        suspend fun runReconciliation(
            context: Context,
            container: AppContainer,
        ): Result {
            // 1. Materialize due recurring tasks idempotently (never creates financial transactions)
            container.taskRepository.materializeDueRecurringTasks(upToDate = null)

            // 2. Evaluate active pending tasks against current clock & preferences
            val prefs = container.reminderPreferencesRepository.getPreferences()
            val pendingTasks = container.taskRepository.getPendingActiveTasksForReminders()
            val plan = TaskReminderEvaluator.evaluate(
                tasks = pendingTasks,
                preferences = prefs,
                today = container.clock.today(),
                nowMillis = container.clock.nowEpochMillis(),
                zoneId = container.clock.zoneId(),
            )

            // 3. Cancel dismissed/paid/archived notifications & deliver due reminders safely
            plan.cancelTaskIds.forEach { taskId ->
                TaskNotificationDisplayer.cancelTaskNotification(context, taskId)
            }

            if (plan.triggers.isNotEmpty() && TaskNotificationDisplayer.hasNotificationPermission(context)) {
                val postedTriggers = TaskNotificationDisplayer.showReminderNotifications(
                    context = context,
                    triggers = plan.triggers,
                    hideSensitiveDetails = prefs.hideAmountsInNotifications,
                )
                postedTriggers.forEach { trigger ->
                    container.taskRepository.markReminderStage(trigger.task.id, trigger.stage)
                }
            }

            // 4. Schedule upcoming WorkManager triggers cleanly without duplicating work
            val workManager = WorkManager.getInstance(context.applicationContext)
            for (schedule in plan.futureSchedules) {
                val req = OneTimeWorkRequestBuilder<TaskReminderWorker>()
                    .setInitialDelay(schedule.delayMillis, TimeUnit.MILLISECONDS)
                    .build()
                workManager.enqueueUniqueWork(
                    WorkManagerTaskReminderScheduler.uniqueWorkNameForTask(schedule.taskId),
                    ExistingWorkPolicy.KEEP,
                    req,
                )
            }

            return Result.success()
        }
    }
}

class TaskBootAndUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            TaskNotificationDisplayer.ensureChannels(context)
            val scheduler = WorkManagerTaskReminderScheduler(context.applicationContext)
            scheduler.ensurePeriodicReconciliation()
            scheduler.triggerImmediateReconciliation()
        }
    }
}
