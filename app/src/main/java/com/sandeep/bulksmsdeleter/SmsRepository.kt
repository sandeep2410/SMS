package com.sandeep.bulksmsdeleter

import android.Manifest
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class DeleteResult(
    val deletedCount: Int,
    val failedCount: Int,
    val lastError: String?
)

data class SendResult(
    val success: Boolean,
    val error: String? = null
)

data class SimChoice(
    val subscriptionId: Int,
    val label: String
)

object SmsRepository {

    private val contactCache = ConcurrentHashMap<String, String>()

    fun clearContactCache() {
        contactCache.clear()
    }

    fun resolveContactName(context: Context, address: String): String {
        val key = SmsClassifier.normalizeSenderKey(address)
        contactCache[key]?.let { return it }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return address
        }
        if (address.any { it.isLetter() }) {
            contactCache[key] = address
            return address
        }
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address))
            val name = context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
            val result = name?.takeIf { it.isNotBlank() } ?: address
            contactCache[key] = result
            result
        } catch (_: Exception) {
            address
        }
    }

    fun loadMessages(resolver: ContentResolver, context: Context? = null): List<SmsItem> {
        val items = mutableListOf<SmsItem>()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.READ,
            Telephony.Sms.STATUS
        )
        val hasContacts = context != null &&
            AppPrefs.isShowContactsEnabled(context) &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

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
            val readIdx = cursor.getColumnIndex(Telephony.Sms.READ)
            val statusIdx = cursor.getColumnIndex(Telephony.Sms.STATUS)
            if (idIdx < 0) return items

            while (cursor.moveToNext()) {
                val id = cursor.getString(idIdx) ?: continue
                val addr = if (addrIdx >= 0) cursor.getString(addrIdx) ?: "Unknown" else "Unknown"
                val body = if (bodyIdx >= 0) cursor.getString(bodyIdx) ?: "" else ""
                val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
                val isRead = if (readIdx >= 0) cursor.getInt(readIdx) != 0 else true
                val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
                val display = if (hasContacts && context != null) resolveContactName(context, addr) else addr
                items.add(
                    SmsItem(
                        id = id,
                        address = addr,
                        body = body,
                        dateMillis = date,
                        category = SmsClassifier.categorize(addr, body),
                        type = type,
                        isRead = isRead,
                        displayName = display,
                        status = status
                    )
                )
            }
        }
        return items
    }

    fun loadThreadMessages(resolver: ContentResolver, senderAddress: String, context: Context? = null): List<SmsItem> {
        val targetKey = SmsClassifier.normalizeSenderKey(senderAddress)
        return loadMessages(resolver, context)
            .filter { SmsClassifier.normalizeSenderKey(it.address) == targetKey }
            .sortedBy { it.dateMillis }
    }

    fun markMessagesRead(resolver: ContentResolver, ids: Collection<String>) {
        if (ids.isEmpty()) return
        val values = ContentValues().apply {
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
        }
        for (chunk in SmsClassifier.buildDeleteChunks(ids, 100)) {
            try {
                val placeholders = chunk.joinToString(",") { "?" }
                resolver.update(
                    Telephony.Sms.CONTENT_URI,
                    values,
                    "${Telephony.Sms._ID} IN ($placeholders)",
                    chunk.toTypedArray()
                )
            } catch (_: Exception) {
                // Only succeeds when holding default SMS role
            }
        }
    }

    fun markSenderUnreadAsRead(resolver: ContentResolver, senderAddress: String) {
        val targetKey = SmsClassifier.normalizeSenderKey(senderAddress)
        val unreadIds = mutableListOf<String>()
        try {
            resolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS),
                "${Telephony.Sms.READ} = 0",
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
                val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                if (idIdx < 0) return
                while (cursor.moveToNext()) {
                    val addr = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
                    if (SmsClassifier.normalizeSenderKey(addr) == targetKey) {
                        cursor.getString(idIdx)?.let { unreadIds.add(it) }
                    }
                }
            }
        } catch (_: Exception) {
            return
        }
        if (unreadIds.isNotEmpty()) {
            markMessagesRead(resolver, unreadIds)
        }
    }

    fun getActiveSims(context: Context): List<SimChoice> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        return try {
            val sm = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
            @Suppress("MissingPermission")
            val list = sm.activeSubscriptionInfoList ?: return emptyList()
            list.mapIndexed { idx, info ->
                val carrier = info.carrierName?.toString()?.take(10)?.ifBlank { null }
                val label = if (carrier != null) "SIM ${idx + 1} · $carrier" else "SIM ${idx + 1}"
                SimChoice(info.subscriptionId, label)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun sendSms(context: Context, recipient: String, body: String, subscriptionId: Int? = null): SendResult {
        val cleanRecipient = recipient.trim()
        val cleanBody = body.trim()
        if (cleanRecipient.isEmpty() || cleanBody.isEmpty()) {
            return SendResult(false, "Enter recipient and message")
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return SendResult(false, "Allow SMS permission first")
        }
        return try {
            val manager = if (subscriptionId != null && subscriptionId >= 0) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)?.createForSubscriptionId(subscriptionId)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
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
                // Only succeeds when default SMS app
            }
            SendResult(true)
        } catch (e: Exception) {
            SendResult(false, e.message ?: e.javaClass.simpleName)
        }
    }

    fun buildBackupJson(items: List<SmsItem>): String {
        val arr = JSONArray()
        for (item in items) {
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("address", item.address)
                put("body", item.body)
                put("date", item.dateMillis)
                put("type", item.type)
                put("category", item.category)
            })
        }
        return JSONObject().apply {
            put("app", "SMS")
            put("version", "3.2")
            put("exportedAt", System.currentTimeMillis())
            put("count", items.size)
            put("messages", arr)
        }.toString()
    }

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
