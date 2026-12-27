package com.sandeep.bulksmsdeleter

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import androidx.core.app.NotificationManagerCompat
import java.util.concurrent.Executors

/**
 * Handles the "Mark as read" action button directly from incoming SMS notifications.
 * Marks the specific inserted message (or unread messages from the sender) as READ & SEEN,
 * and immediately dismisses the notification.
 */
class MarkReadReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
        val sender = intent.getStringExtra(EXTRA_SENDER).orEmpty()
        val msgUriStr = intent.getStringExtra(EXTRA_MSG_URI).orEmpty()

        // Immediately dismiss notification for crisp UX
        if (notifId >= 0) {
            try {
                NotificationManagerCompat.from(context).cancel(notifId)
            } catch (_: SecurityException) {
            }
        }

        val pending = goAsync()
        val appCtx = context.applicationContext
        executor.execute {
            try {
                val values = ContentValues().apply {
                    put(Telephony.Sms.READ, 1)
                    put(Telephony.Sms.SEEN, 1)
                }
                if (msgUriStr.isNotEmpty()) {
                    try {
                        appCtx.contentResolver.update(Uri.parse(msgUriStr), values, null, null)
                    } catch (_: Exception) {
                        // Fall back to marking unread messages from sender
                    }
                }
                if (sender.isNotEmpty()) {
                    SmsRepository.markSenderUnreadAsRead(appCtx.contentResolver, sender)
                }
            } catch (_: Exception) {
                // Only succeeds when SMS holds the default SMS role
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        const val EXTRA_SENDER = "extra_sender"
        const val EXTRA_MSG_URI = "extra_msg_uri"
        private val executor = Executors.newSingleThreadExecutor()
    }
}
