package com.sandeep.bulksmsdeleter

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import java.util.concurrent.Executors

/**
 * Tracks real SMS sent and delivery confirmation callbacks from Android's SmsManager.
 * Updates the persisted message row status in Telephony.Sms so corner receipts reflect reality.
 */
class SmsStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val msgUriStr = intent.getStringExtra(EXTRA_MSG_URI) ?: return
        val isDelivery = intent.action == ACTION_SMS_DELIVERED
        val ok = resultCode == Activity.RESULT_OK

        val pending = goAsync()
        val appCtx = context.applicationContext
        executor.execute {
            try {
                val values = ContentValues().apply {
                    when {
                        isDelivery && ok -> put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_COMPLETE)
                        isDelivery && !ok -> put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_FAILED)
                        !isDelivery && ok -> put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_NONE)
                        else -> {
                            put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_FAILED)
                            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_FAILED)
                        }
                    }
                }
                appCtx.contentResolver.update(Uri.parse(msgUriStr), values, null, null)
            } catch (_: Exception) {
                // Only succeeds when SMS holds default SMS role
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_SMS_SENT = "com.sandeep.bulksmsdeleter.ACTION_SMS_SENT"
        const val ACTION_SMS_DELIVERED = "com.sandeep.bulksmsdeleter.ACTION_SMS_DELIVERED"
        const val EXTRA_MSG_URI = "extra_msg_uri"
        private val executor = Executors.newSingleThreadExecutor()
    }
}
