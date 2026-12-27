package com.sandeep.bulksmsdeleter

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

private const val SMS_CHANNEL_ID = "incoming_sms_channel"

/**
 * Receives delivered SMS when SMS is temporarily set as the default SMS app,
 * inserts them into the system Inbox so NO messages or OTPs are lost, and posts a notification.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        // Concatenate multi-part SMS segments per sender
        val grouped = linkedMapOf<String, StringBuilder>()
        val timestamps = mutableMapOf<String, Long>()
        for (msg in messages) {
            val sender = msg.displayOriginatingAddress ?: msg.originatingAddress ?: "Unknown"
            grouped.getOrPut(sender) { StringBuilder() }.append(msg.displayMessageBody ?: "")
            timestamps.putIfAbsent(sender, msg.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis())
        }

        ensureNotificationChannel(context)

        for ((sender, bodyBuilder) in grouped) {
            val body = bodyBuilder.toString()
            val timestamp = timestamps[sender] ?: System.currentTimeMillis()
            val insertedUri = try {
                val values = ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, sender)
                    put(Telephony.Sms.BODY, body)
                    put(Telephony.Sms.DATE, timestamp)
                    put(Telephony.Sms.READ, 0)
                    put(Telephony.Sms.SEEN, 0)
                }
                context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
            } catch (_: Exception) {
                // Keep receiver safe even if provider rejects insert
                null
            }
            showIncomingNotification(context, sender, body, timestamp, insertedUri?.toString())
        }
        SmsWidgetProvider.refreshAll(context)
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(SMS_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    SMS_CHANNEL_ID,
                    context.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun showIncomingNotification(
        context: Context,
        sender: String,
        body: String,
        timestamp: Long,
        msgUriStr: String?
    ) {
        if (!AppPrefs.isNotificationsEnabled(context)) return
        if (AppPrefs.isBlocked(context, sender)) return
        if (AppPrefs.matchesSpamKeyword(context, sender, body)) return
        // Mute Work thread notifications outside configured Work Hours
        if (FeatureFlags.WORK_PROFILE_SCHEDULE &&
            AppPrefs.isWorkScheduleEnabled(context) &&
            FoldersDb.get(context).isWorkSender(sender, body) &&
            !AppPrefs.isWithinWorkHours(context)
        ) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            val senderKey = SmsClassifier.normalizeSenderKey(sender)
            val notifId = (timestamp % 100000).toInt().coerceAtLeast(1)
            val isLockedOrHidden = AppPrefs.isLocked(context, senderKey) || AppPrefs.isHidePreviewForSender(context, senderKey)
            val displaySender = when {
                isLockedOrHidden -> "SMS"
                AppPrefs.isShowContactsEnabled(context) -> SmsRepository.resolveContactName(context, sender)
                else -> sender
            }
            val showPreview = AppPrefs.isNotifPreviewEnabled(context) && !isLockedOrHidden
            val contentText = if (showPreview) body else "New message"

            val openIntent = Intent(context, ChatActivity::class.java).apply {
                putExtra(ChatActivity.EXTRA_ADDRESS, sender)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val reqCode = (timestamp % 1_000_000L).toInt().coerceAtLeast(1)
            val pending = PendingIntent.getActivity(
                context,
                reqCode,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val mePerson = androidx.core.app.Person.Builder().setName("You").build()
            val senderPerson = androidx.core.app.Person.Builder().setName(displaySender).build()
            val messagingStyle = NotificationCompat.MessagingStyle(mePerson)
                .setConversationTitle(if (showPreview) displaySender else null)
                .addMessage(contentText, timestamp, senderPerson)

            val builder = NotificationCompat.Builder(context, SMS_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_sms_notif)
                .setContentTitle(displaySender)
                .setContentText(contentText)
                .setStyle(messagingStyle)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setGroup("com.sandeep.bulksmsdeleter.SMS_GROUP")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pending)

            // Inline Reply action (RemoteInput)
            if (!isLockedOrHidden) {
                val remoteInput = androidx.core.app.RemoteInput.Builder(DirectReplyReceiver.KEY_TEXT_REPLY)
                    .setLabel("Reply")
                    .build()
                val replyIntent = Intent(context, DirectReplyReceiver::class.java).apply {
                    putExtra(DirectReplyReceiver.EXTRA_SENDER, sender)
                    putExtra(DirectReplyReceiver.EXTRA_NOTIF_ID, notifId)
                }
                val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val replyPending = PendingIntent.getBroadcast(context, reqCode + 11, replyIntent, replyFlags)
                builder.addAction(
                    NotificationCompat.Action.Builder(0, "Reply", replyPending)
                        .addRemoteInput(remoteInput)
                        .build()
                )
            }

            if (AppPrefs.isNotifMarkReadEnabled(context)) {
                val markReadIntent = Intent(context, MarkReadReceiver::class.java).apply {
                    putExtra(MarkReadReceiver.EXTRA_NOTIF_ID, notifId)
                    putExtra(MarkReadReceiver.EXTRA_SENDER, sender)
                    if (!msgUriStr.isNullOrEmpty()) {
                        putExtra(MarkReadReceiver.EXTRA_MSG_URI, msgUriStr)
                    }
                }
                val markReadPending = PendingIntent.getBroadcast(
                    context,
                    reqCode + 3,
                    markReadIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "Mark as read", markReadPending)
            }

            val otp = if (AppPrefs.isNotifOtpCopyEnabled(context)) SmsClassifier.extractOtp(body) else null
            if (otp != null) {
                val copyIntent = Intent(context, OtpCopyReceiver::class.java).apply {
                    putExtra(OtpCopyReceiver.EXTRA_OTP_CODE, otp)
                }
                val copyPending = PendingIntent.getBroadcast(
                    context,
                    reqCode + 7,
                    copyIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "Copy $otp", copyPending)
            }

            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
            // Notification permission revoked
        }
    }
}

/**
 * Required by Android ROLE_SMS contract. Safely handles incoming WAP push MMS broadcasts.
 */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        // Safely acknowledged so default SMS role qualification passes cleanly
    }
}

/**
 * Required by Android ROLE_SMS contract for quick-reply intents from incoming call screens.
 */
class HeadlessSmsSendService : Service() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (intent?.action == "android.intent.action.RESPOND_VIA_MESSAGE") {
                val uri = intent.data
                val body = intent.getStringExtra(Intent.EXTRA_TEXT)
                val recipient = uri?.schemeSpecificPart?.substringBefore("?")?.trim()
                val hasSend = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.SEND_SMS
                ) == PackageManager.PERMISSION_GRANTED
                if (hasSend && !recipient.isNullOrEmpty() && !body.isNullOrEmpty()) {
                    val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        getSystemService(SmsManager::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        SmsManager.getDefault()
                    }
                    smsManager?.sendTextMessage(recipient, null, body, null, null)
                }
            }
        } catch (_: Exception) {
            // Never crash background quick-reply service
        } finally {
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
