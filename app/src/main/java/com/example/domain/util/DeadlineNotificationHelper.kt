package com.example.domain.util

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.LegalObligation
import java.util.concurrent.TimeUnit

object DeadlineNotificationHelper {

    const val CHANNEL_ID = "lexguard_legal_deadlines"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Legal Deadlines & Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Upcoming payment deadlines, contract renewals, expiry dates, and notice windows."
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun scheduleReminder(context: Context, obligation: LegalObligation): String {
        ensureChannel(context)
        val triggerTime = (obligation.dueTimestamp - TimeUnit.DAYS.toMillis(obligation.reminderDaysBefore.toLong()))
            .coerceAtLeast(System.currentTimeMillis() + 5_000L)

        val intent = Intent(context, DeadlineReminderReceiver::class.java).apply {
            putExtra(DeadlineReminderReceiver.EXTRA_TITLE, "${obligation.type.label}: ${obligation.title}")
            putExtra(
                DeadlineReminderReceiver.EXTRA_BODY,
                "${obligation.documentName} • Due: ${obligation.dueDateText}. ${obligation.description.take(120)}"
            )
            putExtra(DeadlineReminderReceiver.EXTRA_NOTIFICATION_ID, obligation.id.toInt().coerceAtLeast(100))
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            obligation.id.toInt().coerceAtLeast(100),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        alarmManager?.set(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)

        // Also post an immediate confirmation notification if permission is granted and due date is close
        val daysLeft = TimeUnit.MILLISECONDS.toDays(obligation.dueTimestamp - System.currentTimeMillis())
        if (hasNotificationPermission(context) && daysLeft <= obligation.reminderDaysBefore) {
            postImmediateReminder(
                context = context,
                title = "Upcoming ${obligation.type.label}",
                body = "${obligation.title} (${obligation.documentName}) — ${obligation.dueDateText}",
                notificationId = obligation.id.toInt().coerceAtLeast(200)
            )
        }

        return "Reminder set for ${obligation.reminderDaysBefore} day(s) before ${obligation.dueDateText}."
    }

    fun postImmediateReminder(
        context: Context,
        title: String,
        body: String,
        notificationId: Int = 9001
    ): Boolean {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return false
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        manager.notify(notificationId, notification)
        return true
    }
}
