package com.moneytask.app.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.moneytask.app.MainActivity
import com.moneytask.app.R

object TaskNotificationDisplayer {

    const val CHANNEL_DUE_REMINDERS = "moneytask_due_reminders"
    const val CHANNEL_OVERDUE_REMINDERS = "moneytask_overdue_reminders"
    const val GROUP_KEY_TASKS = "com.moneytask.app.TASK_REMINDERS"
    const val EXTRA_OPEN_ROUTE = "moneytask_open_route"
    private const val SUMMARY_NOTIFICATION_ID = 41000

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val dueChannel = NotificationChannel(
            CHANNEL_DUE_REMINDERS,
            "Upcoming & Due Task Reminders",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Local reminders for upcoming and due-today financial tasks."
        }

        val overdueChannel = NotificationChannel(
            CHANNEL_OVERDUE_REMINDERS,
            "Overdue Financial Obligations",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts for unpaid or incomplete obligations past their due date."
        }

        manager.createNotificationChannel(dueChannel)
        manager.createNotificationChannel(overdueChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val managerEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!managerEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showReminderNotifications(
        context: Context,
        triggers: List<ReminderTrigger>,
        hideSensitiveDetails: Boolean,
    ): List<ReminderTrigger> {
        if (triggers.isEmpty()) return emptyList()
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return emptyList()

        val manager = NotificationManagerCompat.from(context)
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ROUTE, "tasks")
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            SUMMARY_NOTIFICATION_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val publicFallback = NotificationCompat.Builder(context, CHANNEL_DUE_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification_moneytask)
            .setContentTitle("MoneyTask reminder")
            .setContentText("Open MoneyTask to review your scheduled tasks.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val posted = mutableListOf<ReminderTrigger>()
        for (trigger in triggers) {
            val channelId = if (trigger.kind == ReminderTriggerKind.OVERDUE) {
                CHANNEL_OVERDUE_REMINDERS
            } else {
                CHANNEL_DUE_REMINDERS
            }
            val copy = TaskReminderEvaluator.buildCopy(trigger, hideSensitiveDetails)
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification_moneytask)
                .setContentTitle(copy.title)
                .setContentText(copy.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(copy.body))
                .setPriority(
                    if (trigger.kind == ReminderTriggerKind.OVERDUE) {
                        NotificationCompat.PRIORITY_HIGH
                    } else {
                        NotificationCompat.PRIORITY_DEFAULT
                    },
                )
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicFallback)
                .setGroup(GROUP_KEY_TASKS)
                .setContentIntent(contentPendingIntent)
                .setAutoCancel(true)
                .build()

            try {
                manager.notify(notificationIdFor(trigger.task.id), notification)
                posted.add(trigger)
            } catch (_: SecurityException) {
                return posted
            }
        }

        if (posted.size > 1) {
            val summary = NotificationCompat.Builder(context, CHANNEL_DUE_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification_moneytask)
                .setContentTitle("${posted.size} MoneyTask reminders")
                .setContentText("Open MoneyTask to review upcoming and overdue obligations.")
                .setGroup(GROUP_KEY_TASKS)
                .setGroupSummary(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicFallback)
                .setContentIntent(contentPendingIntent)
                .setAutoCancel(true)
                .build()
            try {
                manager.notify(SUMMARY_NOTIFICATION_ID, summary)
            } catch (_: SecurityException) {
                // Ignore if permission revoked mid-loop
            }
        }

        return posted
    }

    fun cancelTaskNotification(context: Context, taskId: String) {
        NotificationManagerCompat.from(context).cancel(notificationIdFor(taskId))
    }

    fun notificationIdFor(taskId: String): Int =
        10_000 + (taskId.hashCode() and 0x0FFF_FFFF)
}
