package com.sandeep.bulksmsdeleter

import android.content.ContentResolver
import android.net.Uri
import android.provider.Telephony

data class DeleteResult(
    val deletedCount: Int,
    val failedCount: Int,
    val lastError: String?
)

object SmsRepository {

    fun loadMessages(resolver: ContentResolver): List<SmsItem> {
        val items = mutableListOf<SmsItem>()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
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
            if (idIdx < 0) return items

            while (cursor.moveToNext()) {
                val id = cursor.getString(idIdx) ?: continue
                val addr = if (addrIdx >= 0) cursor.getString(addrIdx) ?: "Unknown" else "Unknown"
                val body = if (bodyIdx >= 0) cursor.getString(bodyIdx) ?: "" else ""
                val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                items.add(
                    SmsItem(
                        id = id,
                        address = addr,
                        body = body,
                        dateMillis = date,
                        category = SmsClassifier.categorize(addr, body)
                    )
                )
            }
        }
        return items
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
                // Fallback: delete one-by-one via item URI so a single bad ID does not abort the batch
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
