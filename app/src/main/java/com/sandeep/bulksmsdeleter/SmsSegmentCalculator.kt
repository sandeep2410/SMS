package com.sandeep.bulksmsdeleter

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SmsSegmentInfo(
    val length: Int,
    val remaining: Int,
    val segments: Int,
    val isUnicode: Boolean,
    val perSegmentLimit: Int
) {
    fun formatLabel(): String =
        if (segments <= 1) "$length/$perSegmentLimit"
        else "$remaining/$perSegmentLimit · $segments SMS"
}

/**
 * Pure JVM SMS character/segment calculator (GSM-7 160/153 vs UCS-2 Unicode 70/67).
 */
object SmsSegmentCalculator {

    private const val GSM_BASIC =
        "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
    private const val GSM_EXT = "^{}\\[~]|€"

    fun measure(text: String): SmsSegmentInfo {
        if (text.isEmpty()) {
            return SmsSegmentInfo(0, 160, 1, false, 160)
        }
        var isUnicode = false
        var gsmUnits = 0
        for (ch in text) {
            when {
                GSM_BASIC.indexOf(ch) >= 0 -> gsmUnits += 1
                GSM_EXT.indexOf(ch) >= 0 -> gsmUnits += 2
                else -> {
                    isUnicode = true
                    break
                }
            }
        }
        return if (isUnicode) {
            val len = text.length
            if (len <= 70) {
                SmsSegmentInfo(len, 70 - len, 1, true, 70)
            } else {
                val segs = (len + 66) / 67
                val rem = segs * 67 - len
                SmsSegmentInfo(len, rem, segs, true, 67)
            }
        } else {
            if (gsmUnits <= 160) {
                SmsSegmentInfo(gsmUnits, 160 - gsmUnits, 1, false, 160)
            } else {
                val segs = (gsmUnits + 152) / 153
                val rem = segs * 153 - gsmUnits
                SmsSegmentInfo(gsmUnits, rem, segs, false, 153)
            }
        }
    }
}

/**
 * RFC-4180 compliant local CSV & plain-text exporter for SMS records (zero cloud upload).
 */
object CsvExporter {

    fun escapeCsv(value: String): String {
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        if (!needsQuote) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    fun toCsv(items: List<SmsItem>): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.append("Date,Direction,Category,Sender,Name,Kind,Body\n")
        for (item in items.sortedByDescending { it.dateMillis }) {
            val dir = if (item.type == 2) "SENT" else "RECEIVED"
            val kind = if (item.isMms) "MMS" else "SMS"
            val dateStr = if (item.dateMillis > 0L) fmt.format(Date(item.dateMillis)) else ""
            sb.append(escapeCsv(dateStr)).append(',')
                .append(dir).append(',')
                .append(escapeCsv(item.category)).append(',')
                .append(escapeCsv(item.address)).append(',')
                .append(escapeCsv(item.displayName)).append(',')
                .append(kind).append(',')
                .append(escapeCsv(item.body))
                .append('\n')
        }
        return sb.toString()
    }

    fun toReadableText(items: List<SmsItem>): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sb = StringBuilder()
        sb.append("SMS Local Export (").append(items.size).append(" messages)\n")
        sb.append("====================================\n\n")
        for (item in items.sortedBy { it.dateMillis }) {
            val dir = if (item.type == 2) "You" else item.displayName.ifBlank { item.address }
            val dateStr = if (item.dateMillis > 0L) fmt.format(Date(item.dateMillis)) else ""
            sb.append("[$dateStr] $dir (${item.category})\n")
            sb.append(item.body).append("\n\n")
        }
        return sb.toString()
    }
}
