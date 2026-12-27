package com.sandeep.bulksmsdeleter

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.concurrent.Executors

/**
 * Sends a locally scheduled SMS at the exact user-picked time via AlarmManager.
 */
class ScheduledSmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val id = intent.getIntExtra(EXTRA_ID, -1)
        val recipient = intent.getStringExtra(EXTRA_RECIPIENT).orEmpty()
        val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
        val subId = intent.getIntExtra(EXTRA_SUB_ID, -1).takeIf { it >= 0 }
        if (recipient.isEmpty() || body.isEmpty()) return

        val pending = goAsync()
        val appCtx = context.applicationContext
        executor.execute {
            try {
                SmsRepository.sendSms(appCtx, recipient, body, subId)
                if (id >= 0) AppPrefs.removeScheduled(appCtx, id)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_ID = "extra_sched_id"
        const val EXTRA_RECIPIENT = "extra_sched_recipient"
        const val EXTRA_BODY = "extra_sched_body"
        const val EXTRA_SUB_ID = "extra_sched_sub_id"
        private val executor = Executors.newSingleThreadExecutor()

        fun schedule(context: Context, item: ScheduledSms) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = buildPendingIntent(context, item)
            AppPrefs.addScheduled(context, item)
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.sendAtMillis, pi)
            } catch (_: SecurityException) {
                am.set(AlarmManager.RTC_WAKEUP, item.sendAtMillis, pi)
            }
        }

        fun cancel(context: Context, item: ScheduledSms) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            am.cancel(buildPendingIntent(context, item))
            AppPrefs.removeScheduled(context, item.id)
        }

        private fun buildPendingIntent(context: Context, item: ScheduledSms): PendingIntent {
            val intent = Intent(context, ScheduledSmsReceiver::class.java).apply {
                putExtra(EXTRA_ID, item.id)
                putExtra(EXTRA_RECIPIENT, item.recipient)
                putExtra(EXTRA_BODY, item.body)
                putExtra(EXTRA_SUB_ID, item.subscriptionId ?: -1)
            }
            return PendingIntent.getBroadcast(
                context,
                item.id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
