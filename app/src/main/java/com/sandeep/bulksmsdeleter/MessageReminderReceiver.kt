package com.sandeep.bulksmsdeleter

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Fires local reply reminder notifications scheduled from a conversation message.
 */
class MessageReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val sender = intent.getStringExtra(EXTRA_SENDER) ?: return
        val display = intent.getStringExtra(EXTRA_DISPLAY) ?: sender
        val snippet = intent.getStringExtra(EXTRA_SNIPPET) ?: "Follow up on this message"
        val notifId = intent.getIntExtra(EXTRA_ID, (System.currentTimeMillis() % 100000).toInt().coerceAtLeast(100))

        ensureChannel(context)
        val openIntent = Intent(context, ChatActivity::class.java).apply {
            putExtra(ChatActivity.EXTRA_ADDRESS, sender)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context, notifId, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sms_notif)
            .setContentTitle("Reminder · $display")
            .setContentText(snippet)
            .setStyle(NotificationCompat.BigTextStyle().bigText(snippet))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notifId, notif)
        } catch (_: SecurityException) {
            // Permission revoked
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Message Reminders", NotificationManager.IMPORTANCE_HIGH)
                )
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "sms_reminders_channel"
        const val EXTRA_SENDER = "rem_sender"
        const val EXTRA_DISPLAY = "rem_display"
        const val EXTRA_SNIPPET = "rem_snippet"
        const val EXTRA_ID = "rem_id"

        fun schedule(context: Context, sender: String, displayName: String, snippet: String, delayMillis: Long) {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val id = ((System.currentTimeMillis() % 500_000L).toInt() + 2000)
            val intent = Intent(context, MessageReminderReceiver::class.java).apply {
                putExtra(EXTRA_SENDER, sender)
                putExtra(EXTRA_DISPLAY, displayName)
                putExtra(EXTRA_SNIPPET, snippet.take(140))
                putExtra(EXTRA_ID, id)
            }
            val pi = PendingIntent.getBroadcast(
                context, id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAt = System.currentTimeMillis() + delayMillis
            try {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } catch (_: SecurityException) {
                alarm.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }
}
