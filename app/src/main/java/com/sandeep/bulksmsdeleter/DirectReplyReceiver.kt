package com.sandeep.bulksmsdeleter

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import java.util.concurrent.Executors

/**
 * Handles inline SMS replies submitted directly from the Android notification shade.
 */
class DirectReplyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val replyText = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(KEY_TEXT_REPLY)
            ?.toString()
            ?.trim()
            .orEmpty()
        val sender = intent.getStringExtra(EXTRA_SENDER).orEmpty()
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
        if (replyText.isEmpty() || sender.isEmpty()) return

        if (notifId >= 0) {
            try { NotificationManagerCompat.from(context).cancel(notifId) } catch (_: SecurityException) {}
        }

        val pending = goAsync()
        val appCtx = context.applicationContext
        executor.execute {
            try {
                SmsRepository.sendSms(appCtx, sender, replyText)
                SmsRepository.markSenderUnreadAsRead(appCtx.contentResolver, sender)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val KEY_TEXT_REPLY = "key_sms_direct_reply"
        const val EXTRA_SENDER = "extra_sender"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        private val executor = Executors.newSingleThreadExecutor()
    }
}
