package com.moneytask.app.core.notifications

import com.moneytask.app.core.formatting.InrFormatter
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.PaymentStatus
import com.moneytask.app.domain.model.TaskReminderSchedule
import com.moneytask.app.domain.model.TaskWorkflowStatus
import java.time.LocalDate
import java.time.ZoneId

enum class ReminderTriggerKind {
    UPCOMING,
    DUE_TODAY,
    OVERDUE,
}

data class ReminderTrigger(
    val task: MoneyTask,
    val stage: String,
    val kind: ReminderTriggerKind,
)

data class ScheduledTaskReminder(
    val taskId: String,
    val delayMillis: Long,
)

data class ReminderEvaluationPlan(
    val triggers: List<ReminderTrigger>,
    val futureSchedules: List<ScheduledTaskReminder>,
    val cancelTaskIds: List<String>,
)

data class NotificationCopy(
    val title: String,
    val body: String,
)

/**
 * Pure deterministic evaluator deciding which task reminders should fire now,
 * which future WorkManager delays should be scheduled, and which reminders should cancel.
 */
object TaskReminderEvaluator {

    fun evaluate(
        tasks: List<MoneyTask>,
        preferences: ReminderPreferences,
        today: LocalDate,
        nowMillis: Long,
        zoneId: ZoneId,
    ): ReminderEvaluationPlan {
        if (!preferences.remindersEnabled) {
            return ReminderEvaluationPlan(
                triggers = emptyList(),
                futureSchedules = emptyList(),
                cancelTaskIds = tasks.map { it.id },
            )
        }

        val triggers = mutableListOf<ReminderTrigger>()
        val futureSchedules = mutableListOf<ScheduledTaskReminder>()
        val cancelTaskIds = mutableListOf<String>()

        for (task in tasks) {
            if (task.isArchived || task.workflowStatus != TaskWorkflowStatus.PENDING) {
                cancelTaskIds.add(task.id)
                continue
            }

            // If a monetary obligation is already fully paid, do not nag with due/overdue bill reminders.
            if (task.paymentStatus == PaymentStatus.PAID) {
                cancelTaskIds.add(task.id)
                continue
            }

            val daysBefore = task.reminderDaysBefore
            if (daysBefore == null) {
                // Even if advance reminder wasn't picked, overdue alerts can still fire if overdueRemindersEnabled
                if (preferences.overdueRemindersEnabled && task.dueDate.isBefore(today)) {
                    val stage = "OVERDUE:$today"
                    if (task.lastRemindedStage != stage) {
                        triggers.add(ReminderTrigger(task = task, stage = stage, kind = ReminderTriggerKind.OVERDUE))
                    }
                } else {
                    cancelTaskIds.add(task.id)
                }
                continue
            }

            val reminderAtMillis = task.reminderAtMillis
                ?: TaskReminderSchedule.computeReminderAtMillis(task.dueDate, daysBefore, zoneId)
            val isDueOrPast = !task.dueDate.isAfter(today)

            when {
                task.dueDate.isBefore(today) -> {
                    if (preferences.overdueRemindersEnabled) {
                        val stage = "OVERDUE:$today"
                        if (task.lastRemindedStage != stage) {
                            triggers.add(
                                ReminderTrigger(
                                    task = task,
                                    stage = stage,
                                    kind = ReminderTriggerKind.OVERDUE,
                                ),
                            )
                        }
                    }
                }

                task.dueDate == today -> {
                    val dueTriggerAt = reminderAtMillis ?: nowMillis
                    if (nowMillis >= dueTriggerAt || daysBefore == 0) {
                        val stage = "DUE:$today"
                        if (task.lastRemindedStage != stage) {
                            triggers.add(
                                ReminderTrigger(
                                    task = task,
                                    stage = stage,
                                    kind = ReminderTriggerKind.DUE_TODAY,
                                ),
                            )
                        }
                    } else {
                        futureSchedules.add(
                            ScheduledTaskReminder(
                                taskId = task.id,
                                delayMillis = (dueTriggerAt - nowMillis).coerceAtLeast(1_000L),
                            ),
                        )
                    }
                }

                reminderAtMillis != null && nowMillis >= reminderAtMillis -> {
                    val triggerDate = task.dueDate.minusDays(daysBefore.toLong())
                    val stage = "UPCOMING:$triggerDate"
                    if (task.lastRemindedStage != stage) {
                        triggers.add(
                            ReminderTrigger(
                                task = task,
                                stage = stage,
                                kind = ReminderTriggerKind.UPCOMING,
                            ),
                        )
                    }
                    // Also schedule due-date check if the advance reminder fired on an earlier day
                    val dueDayMillis = TaskReminderSchedule.computeReminderAtMillis(task.dueDate, 0, zoneId)
                    if (dueDayMillis != null && dueDayMillis > nowMillis) {
                        futureSchedules.add(
                            ScheduledTaskReminder(
                                taskId = task.id,
                                delayMillis = dueDayMillis - nowMillis,
                            ),
                        )
                    }
                }

                reminderAtMillis != null && reminderAtMillis > nowMillis -> {
                    futureSchedules.add(
                        ScheduledTaskReminder(
                            taskId = task.id,
                            delayMillis = reminderAtMillis - nowMillis,
                        ),
                    )
                }

                !isDueOrPast -> Unit
            }
        }

        return ReminderEvaluationPlan(
            triggers = triggers,
            futureSchedules = futureSchedules,
            cancelTaskIds = cancelTaskIds,
        )
    }

    fun buildCopy(
        trigger: ReminderTrigger,
        hideSensitiveDetails: Boolean,
    ): NotificationCopy {
        if (hideSensitiveDetails) {
            return when (trigger.kind) {
                ReminderTriggerKind.UPCOMING -> NotificationCopy(
                    title = "Upcoming money obligation",
                    body = "You have an upcoming financial task scheduled soon. Open MoneyTask to inspect.",
                )
                ReminderTriggerKind.DUE_TODAY -> NotificationCopy(
                    title = "Financial obligation due today",
                    body = "A financial task or bill is due today. Open MoneyTask to review or record payment.",
                )
                ReminderTriggerKind.OVERDUE -> NotificationCopy(
                    title = "Overdue money obligation",
                    body = "One or more financial tasks are overdue. Open MoneyTask to review status.",
                )
            }
        }

        val task = trigger.task
        val amountSuffix = if (task.isMonetary) {
            val remaining = task.remainingAmountPaise
            if (remaining > 0L) " · ${InrFormatter.format(remaining)} remaining" else ""
        } else {
            ""
        }
        return when (trigger.kind) {
            ReminderTriggerKind.UPCOMING -> NotificationCopy(
                title = "Upcoming: ${task.title}",
                body = "Due ${task.dueDate}$amountSuffix",
            )
            ReminderTriggerKind.DUE_TODAY -> NotificationCopy(
                title = "Due today: ${task.title}",
                body = "${task.taskType.label}$amountSuffix",
            )
            ReminderTriggerKind.OVERDUE -> NotificationCopy(
                title = "Overdue: ${task.title}",
                body = "Was due ${task.dueDate}$amountSuffix",
            )
        }
    }
}
