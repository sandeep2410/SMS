package com.sandeep.bulksmsdeleter

import android.Manifest
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.ContextCompat

data class DeleteResult(
    val deletedCount: Int,
    val failedCount: Int,
    val lastError: String?
)

data class SendResult(
    val success: Boolean,
    val error: String? = null
)

object SmsRepository {

    fun loadMessages(resolver: ContentResolver): List<SmsItem> {
        val items = mutableListOf<SmsItem>()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE
        )
        resolver.query(
            Telephony.Sms.CONTENT_URI,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
            val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
            val typeIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)
            if (idIdx < 0) return items

            while (cursor.moveToNext()) {
                val id = cursor.getString(idIdx) ?: continue
                val addr = if (addrIdx >= 0) cursor.getString(addrIdx) ?: "Unknown" else "Unknown"
                val body = if (bodyIdx >= 0) cursor.getString(bodyIdx) ?: "" else ""
                val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
                items.add(
                    SmsItem(
                        id = id,
                        address = addr,
                        body = body,
                        dateMillis = date,
                        category = SmsClassifier.categorize(addr, body),
                        type = type
                    )
                )
            }
        }
        return items
    }

    /**
     * Loads all incoming and outgoing SMS belonging to the same normalized sender/number,
     * sorted chronologically (oldest -> newest) for thread bubble view.
     */
    fun loadThreadMessages(resolver: ContentResolver, senderAddress: String): List<SmsItem> {
        val targetKey = SmsClassifier.normalizeSenderKey(senderAddress)
        return loadMessages(resolver)
            .filter { SmsClassifier.normalizeSenderKey(it.address) == targetKey }
            .sortedBy { it.dateMillis }
    }

    /**
     * Sends an SMS (supports long multi-part texts) and inserts it into the system Sent box
     * so it immediately shows inside the conversation thread.
     */
    fun sendSms(context: Context, recipient: String, body: String): SendResult {
        val cleanRecipient = recipient.trim()
        val cleanBody = body.trim()
        if (cleanRecipient.isEmpty() || cleanBody.isEmpty()) {
            return SendResult(false, "Enter recipient and message")
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return SendResult(false, "Allow SMS permission first")
        }
        return try {
            val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: return SendResult(false, "SMS service unavailable")

            val parts = manager.divideMessage(cleanBody)
            if (parts.size > 1) {
                manager.sendMultipartTextMessage(cleanRecipient, null, parts, null, null)
            } else {
                manager.sendTextMessage(cleanRecipient, null, cleanBody, null, null)
            }

            try {
                val values = ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, cleanRecipient)
                    put(Telephony.Sms.BODY, cleanBody)
                    put(Telephony.Sms.DATE, System.currentTimeMillis())
                    put(Telephony.Sms.READ, 1)
                    put(Telephony.Sms.SEEN, 1)
                    put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
                }
                context.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, values)
            } catch (_: Exception) {
                // Sent box insert only succeeds when holding default SMS role; SMS itself already sent
            }
            SendResult(true)
        } catch (e: Exception) {
            SendResult(false, e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * Deletes SMS messages safely in parameterized chunks of 100 to avoid SQLite
     * expression/length crashes when deleting thousands of messages at once.
     */
    fun deleteMessages(
        resolver: ContentResolver,
        ids: Collection<String>,
        onProgress: ((done: Int, total: Int) -> Unit)? = null
    ): DeleteResult {
        val chunks = SmsClassifier.buildDeleteChunks(ids, chunkSize = 100)
        val total = chunks.sumOf { it.size }
        var deletedTotal = 0
        var failedTotal = 0
        var processed = 0
        var lastError: String? = null

        for (chunk in chunks) {
            try {
                val placeholders = chunk.joinToString(",") { "?" }
                val deleted = resolver.delete(
                    Telephony.Sms.CONTENT_URI,
                    "${Telephony.Sms._ID} IN ($placeholders)",
                    chunk.toTypedArray()
                )
                deletedTotal += deleted.coerceAtLeast(0)
                if (deleted < chunk.size) {
                    failedTotal += (chunk.size - deleted.coerceAtLeast(0))
                }
            } catch (chunkError: Exception) {
                lastError = chunkError.message ?: chunkError.javaClass.simpleName
                for (id in chunk) {
                    try {
                        val uri = Uri.withAppendedPath(Telephony.Sms.CONTENT_URI, id)
                        val count = resolver.delete(uri, null, null)
                        if (count > 0) deletedTotal += count else failedTotal += 1
                    } catch (itemError: Exception) {
                        failedTotal += 1
                        lastError = itemError.message ?: itemError.javaClass.simpleName
                    }
                }
            }
            processed += chunk.size
            onProgress?.invoke(processed, total)
        }
        return DeleteResult(deletedTotal, failedTotal, lastError)
    }
}
