package com.example.domain.util

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.R

class DeadlineReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "LexGuard Deadline Reminder"
        val body = intent.getStringExtra(EXTRA_BODY) ?: "You have an upcoming legal contract obligation."
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 1001)

        DeadlineNotificationHelper.ensureChannel(context)
        if (!DeadlineNotificationHelper.hasNotificationPermission(context)) return

        val notification = NotificationCompat.Builder(context, DeadlineNotificationHelper.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.notify(notifId, notification)
    }

    companion object {
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
