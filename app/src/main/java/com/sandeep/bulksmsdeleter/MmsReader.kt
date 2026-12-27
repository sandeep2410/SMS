package com.sandeep.bulksmsdeleter

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Telephony
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Lightweight, dependency-free reader for Android's built-in MMS provider (`content://mms`).
 * Reads text parts, image thumbnails, and attachment metadata safely without adding heavy PDU libraries.
 */
object MmsReader {

    private val MMS_CONTENT_URI = Uri.parse("content://mms")
    private val MMS_PART_URI = Uri.parse("content://mms/part")

    fun loadMmsMessages(resolver: ContentResolver, context: Context? = null, limit: Int = 80): List<SmsItem> {
        val out = mutableListOf<SmsItem>()
        val hasContacts = context != null && AppPrefs.isShowContactsEnabled(context)
        try {
            val projection = arrayOf("_id", "date", "msg_box", "read", "sub")
            resolver.query(MMS_CONTENT_URI, projection, null, null, "date DESC")?.use { c ->
                val idIdx = c.getColumnIndex("_id")
                val dateIdx = c.getColumnIndex("date")
                val boxIdx = c.getColumnIndex("msg_box")
                val readIdx = c.getColumnIndex("read")
                val subIdx = c.getColumnIndex("sub")
                if (idIdx < 0) return out

                var count = 0
                while (c.moveToNext() && count < limit) {
                    val mmsId = c.getString(idIdx) ?: continue
                    val rawDate = if (dateIdx >= 0) c.getLong(dateIdx) else 0L
                    // Android stores MMS dates in seconds since epoch
                    val dateMillis = if (rawDate in 1L..9_999_999_999L) rawDate * 1000L else rawDate
                    val msgBox = if (boxIdx >= 0) c.getInt(boxIdx) else 1
                    val isSent = msgBox == 2
                    val isRead = if (readIdx >= 0) c.getInt(readIdx) != 0 else true
                    val subject = if (subIdx >= 0) c.getString(subIdx).orEmpty().trim() else ""

                    val address = resolveMmsAddress(resolver, mmsId, isSent)
                    val partInfo = readParts(resolver, mmsId)
                    val bodyText = buildString {
                        if (subject.isNotEmpty() && !subject.equals("NoSubject", ignoreCase = true)) {
                            append(subject)
                            if (partInfo.text.isNotEmpty()) append(" — ")
                        }
                        append(partInfo.text)
                        if (isBlank() && partInfo.mediaMimeType != null) {
                            append(
                                when {
                                    partInfo.mediaMimeType.startsWith("image/") -> "[Photo]"
                                    partInfo.mediaMimeType.startsWith("video/") -> "[Video]"
                                    partInfo.mediaMimeType.startsWith("audio/") -> "[Audio]"
                                    else -> "[Attachment: ${partInfo.mediaName ?: "file"}]"
                                }
                            )
                        }
                    }.trim()

                    if (bodyText.isEmpty() && partInfo.mediaUri == null) continue
                    val display = if (hasContacts && context != null) {
                        SmsRepository.resolveContactName(context, address)
                    } else address

                    out.add(
                        SmsItem(
                            id = "mms_$mmsId",
                            address = address,
                            body = bodyText.ifEmpty { "[MMS]" },
                            dateMillis = dateMillis,
                            category = SmsClassifier.categorize(address, bodyText),
                            type = if (isSent) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_INBOX,
                            isRead = isRead,
                            displayName = display,
                            status = -1,
                            isMms = true,
                            mediaUri = partInfo.mediaUri,
                            mediaMimeType = partInfo.mediaMimeType,
                            mediaName = partInfo.mediaName
                        )
                    )
                    count++
                }
            }
        } catch (_: Exception) {
            // Gracefully skip on devices restricting MMS provider queries
        }
        return out
    }

    private data class PartInfo(
        val text: String = "",
        val mediaUri: String? = null,
        val mediaMimeType: String? = null,
        val mediaName: String? = null
    )

    private fun resolveMmsAddress(resolver: ContentResolver, mmsId: String, isSent: Boolean): String {
        val wantType = if (isSent) 151 else 137 // PduHeaders.TO=151, FROM=137
        return try {
            val uri = Uri.parse("content://mms/$mmsId/addr")
            var fallback = "Unknown"
            resolver.query(uri, arrayOf("address", "type"), null, null, null)?.use { c ->
                val aIdx = c.getColumnIndex("address")
                val tIdx = c.getColumnIndex("type")
                while (c.moveToNext()) {
                    val addr = if (aIdx >= 0) c.getString(aIdx).orEmpty().trim() else ""
                    val type = if (tIdx >= 0) c.getInt(tIdx) else 0
                    if (addr.isEmpty() || addr.equals("insert-address-token", ignoreCase = true)) continue
                    if (type == wantType) return addr
                    if (fallback == "Unknown") fallback = addr
                }
            }
            fallback
        } catch (_: Exception) {
            "Unknown"
        }
    }

    private fun readParts(resolver: ContentResolver, mmsId: String): PartInfo {
        val textParts = mutableListOf<String>()
        var mediaUri: String? = null
        var mediaMime: String? = null
        var mediaName: String? = null
        try {
            resolver.query(
                MMS_PART_URI,
                arrayOf("_id", "ct", "name", "fn", "text"),
                "mid=?",
                arrayOf(mmsId),
                null
            )?.use { c ->
                val idIdx = c.getColumnIndex("_id")
                val ctIdx = c.getColumnIndex("ct")
                val nameIdx = c.getColumnIndex("name")
                val fnIdx = c.getColumnIndex("fn")
                val textIdx = c.getColumnIndex("text")
                while (c.moveToNext()) {
                    val pId = if (idIdx >= 0) c.getString(idIdx) ?: continue else continue
                    val ct = if (ctIdx >= 0) c.getString(ctIdx).orEmpty() else ""
                    when {
                        ct == "text/plain" -> {
                            val inlineText = if (textIdx >= 0) c.getString(textIdx) else null
                            val body = inlineText ?: readTextPartStream(resolver, pId)
                            if (body.isNotBlank()) textParts.add(body.trim())
                        }
                        ct.startsWith("image/") || ct.startsWith("video/") || ct.startsWith("audio/") || ct == "application/pdf" -> {
                            if (mediaUri == null) {
                                mediaUri = "content://mms/part/$pId"
                                mediaMime = ct
                                val name = if (nameIdx >= 0) c.getString(nameIdx) else null
                                val fn = if (fnIdx >= 0) c.getString(fnIdx) else null
                                mediaName = name?.takeIf { it.isNotBlank() } ?: fn?.takeIf { it.isNotBlank() }
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore unreadable MMS part
        }
        return PartInfo(textParts.joinToString("\n"), mediaUri, mediaMime, mediaName)
    }

    private fun readTextPartStream(resolver: ContentResolver, partId: String): String {
        return try {
            resolver.openInputStream(Uri.parse("content://mms/part/$partId"))?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            }.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    /** Safe memory-bounded bitmap decoder for inline MMS photo thumbnails. */
    fun decodeThumbnail(resolver: ContentResolver, uriString: String, maxSizePx: Int = 520): Bitmap? {
        return try {
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > maxSizePx || bounds.outHeight / sample > maxSizePx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (_: Exception) {
            null
        }
    }
}
