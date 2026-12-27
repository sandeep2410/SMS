package com.sandeep.bulksmsdeleter

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Handles the one-tap "Copy OTP" action button right inside incoming SMS notifications.
 */
class OtpCopyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val code = intent.getStringExtra(EXTRA_OTP_CODE).orEmpty().trim()
        if (code.isEmpty()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("OTP", code))
        Toast.makeText(context, "Copied OTP: $code", Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val EXTRA_OTP_CODE = "extra_otp_code"
    }
}
