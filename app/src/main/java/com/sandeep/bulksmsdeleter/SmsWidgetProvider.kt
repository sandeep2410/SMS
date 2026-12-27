package com.sandeep.bulksmsdeleter

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat

/**
 * Obsidian Steel home-screen widget showing unread count, latest message preview,
 * one-tap OTP copy, and quick New Message button. Strictly hides locked/hidden-preview senders.
 */
class SmsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_sms)

        val openMain = PendingIntent.getActivity(
            context, 10,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openNew = PendingIntent.getActivity(
            context, 11,
            Intent(context, ChatActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openMain)
        views.setOnClickPendingIntent(R.id.widget_btn_new, openNew)

        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            views.setTextViewText(R.id.widget_unread_badge, "Locked")
            views.setTextViewText(R.id.widget_sender, "Allow SMS access")
            views.setTextViewText(R.id.widget_preview, "Tap to finish setup")
            views.setViewVisibility(R.id.widget_btn_otp, View.GONE)
            manager.updateAppWidget(widgetId, views)
            return
        }

        val items = try {
            SmsRepository.loadMessages(context.contentResolver, context)
        } catch (_: Exception) {
            emptyList()
        }
        val locked = AppPrefs.getLockedKeys(context)
        val blocked = AppPrefs.getBlockedKeys(context)
        val visible = items.filter {
            val k = SmsClassifier.normalizeSenderKey(it.address)
            k !in blocked && k !in locked && !AppPrefs.isArchived(context, k)
        }
        val unread = visible.count { it.type == 1 && !it.isRead }
        val latest = visible.firstOrNull { it.type == 1 } ?: visible.firstOrNull()

        views.setTextViewText(R.id.widget_unread_badge, if (unread == 0) "All read" else "$unread unread")
        if (latest != null) {
            val key = SmsClassifier.normalizeSenderKey(latest.address)
            val hidePrev = AppPrefs.isHidePreviewForSender(context, key) || !AppPrefs.isNotifPreviewEnabled(context)
            views.setTextViewText(R.id.widget_sender, latest.displayName.ifBlank { latest.address })
            views.setTextViewText(
                R.id.widget_preview,
                if (hidePrev) "New message" else RichTextFormatter.stripFormatting(latest.body.replace("\n", " "))
            )
            val otp = if (!hidePrev) visible.take(5).firstNotNullOfOrNull { SmsClassifier.extractOtp(it.body) } else null
            if (otp != null) {
                views.setTextViewText(R.id.widget_btn_otp, "COPY $otp")
                views.setViewVisibility(R.id.widget_btn_otp, View.VISIBLE)
                val copyPi = PendingIntent.getBroadcast(
                    context, 12,
                    Intent(context, OtpCopyReceiver::class.java).apply {
                        putExtra(OtpCopyReceiver.EXTRA_OTP_CODE, otp)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_btn_otp, copyPi)
            } else {
                views.setViewVisibility(R.id.widget_btn_otp, View.GONE)
            }
        } else {
            views.setTextViewText(R.id.widget_sender, "Inbox clear")
            views.setTextViewText(R.id.widget_preview, "Tap to compose a message")
            views.setViewVisibility(R.id.widget_btn_otp, View.GONE)
        }

        manager.updateAppWidget(widgetId, views)
    }

    companion object {
        fun refreshAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, SmsWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val provider = SmsWidgetProvider()
                provider.onUpdate(context, manager, ids)
            } catch (_: Exception) {
                // Never crash caller if widget host is unavailable
            }
        }
    }
}
