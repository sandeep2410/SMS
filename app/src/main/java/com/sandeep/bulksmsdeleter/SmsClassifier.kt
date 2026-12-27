package com.sandeep.bulksmsdeleter

import java.util.Locale

data class SmsItem(
    val id: String,
    val address: String,
    val body: String,
    val dateMillis: Long,
    val category: String,
    val type: Int = 1 // 1 = received (inbox), 2 = sent
)

data class SmsRow(
    val key: String,
    val representative: SmsItem,
    val ids: List<String>,
    val isGrouped: Boolean
) {
    val count: Int get() = ids.size
}

object SmsClassifier {

    const val CAT_ALL = "ALL"
    const val CAT_PROMO = "PROMO"
    const val CAT_OTP = "OTP"
    const val CAT_BANK = "BANK"
    const val CAT_PERSONAL = "PERSONAL"
    const val CAT_OTHER = "OTHER"

    val ALL_CATEGORIES = listOf(CAT_ALL, CAT_PROMO, CAT_OTP, CAT_BANK, CAT_PERSONAL, CAT_OTHER)

    private val PHONE_REGEX = Regex("^\\+?\\d{10,15}$")

    private val OTP_KEYWORDS = listOf(
        "otp",
        "verification code",
        "verify code",
        "one time password",
        "one-time password",
        "login code",
        "security code",
        "passcode",
        "auth code",
        "2fa",
        "is your code",
        "pin is"
    )

    private val BANK_KEYWORDS = listOf(
        "debited",
        "credited",
        "upi",
        "neft",
        "imps",
        "rtgs",
        "a/c",
        "acct",
        "avl bal",
        "available balance",
        "account balance",
        "transaction",
        "txn",
        "emi",
        "ifsc",
        "bank",
        "card ending",
        "statement",
        "withdrawn",
        "payment received",
        "sent rs",
        "received rs",
        "inr "
    )

    private val PROMO_KEYWORDS = listOf(
        "offer",
        "sale",
        "discount",
        "coupon",
        "cashback",
        "% off",
        "flat rs",
        "flat ₹",
        "limited time",
        "shop now",
        "buy now",
        "exclusive deal",
        "promo code",
        "free delivery",
        "unsubscribe",
        "mega deal",
        "order now",
        "claim now",
        "voucher",
        "win rs"
    )

    /**
     * Normalizes sender IDs so "+91 98765-43210", "09876543210", and "9876543210"
     * all group cleanly into one single conversation thread.
     */
    fun normalizeSenderKey(address: String): String {
        val trimmed = address.trim()
        if (trimmed.isEmpty()) return "unknown"
        val stripped = trimmed.replace(Regex("[\\s\\-()]"), "")
        val digitsOnly = stripped.removePrefix("+")
        return if (digitsOnly.length >= 10 && digitsOnly.all { it.isDigit() }) {
            digitsOnly.takeLast(10)
        } else {
            trimmed.lowercase(Locale.ROOT)
        }
    }

    fun categorize(address: String, body: String): String {
        val text = body.lowercase(Locale.ROOT)
        val cleanAddr = address.replace(Regex("[\\s\\-()]"), "")

        return when {
            OTP_KEYWORDS.any { text.contains(it) } -> CAT_OTP
            BANK_KEYWORDS.any { text.contains(it) } -> CAT_BANK
            PROMO_KEYWORDS.any { text.contains(it) } -> CAT_PROMO
            PHONE_REGEX.matches(cleanAddr) -> CAT_PERSONAL
            else -> CAT_OTHER
        }
    }

    fun buildDeleteChunks(ids: Collection<String>, chunkSize: Int = 100): List<List<String>> {
        val safeSize = chunkSize.coerceAtLeast(1)
        return ids.filter { it.isNotBlank() }.distinct().chunked(safeSize)
    }

    fun matchesFilters(
        item: SmsItem,
        category: String,
        query: String,
        minAgeDays: Int,
        nowMillis: Long
    ): Boolean {
        if (category != CAT_ALL && item.category != category) return false
        if (minAgeDays > 0) {
            val cutoffMillis = nowMillis - (minAgeDays * 86_400_000L)
            if (item.dateMillis > cutoffMillis) return false
        }
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isNotEmpty()) {
            val hitAddr = item.address.lowercase(Locale.ROOT).contains(q)
            val hitBody = item.body.lowercase(Locale.ROOT).contains(q)
            if (!hitAddr && !hitBody) return false
        }
        return true
    }

    fun groupRowsBySender(items: List<SmsItem>): List<SmsRow> {
        val buckets = linkedMapOf<String, MutableList<SmsItem>>()
        for (item in items) {
            val key = normalizeSenderKey(item.address)
            buckets.getOrPut(key) { mutableListOf() }.add(item)
        }
        return buckets.entries
            .map { (key, list) ->
                val newest = list.maxByOrNull { it.dateMillis } ?: list.first()
                SmsRow(
                    key = "grp:$key",
                    representative = newest,
                    ids = list.map { it.id },
                    isGrouped = true
                )
            }
            .sortedByDescending { it.representative.dateMillis }
    }

    fun toFlatRows(items: List<SmsItem>): List<SmsRow> =
        items.map { item ->
            SmsRow(key = "msg:${item.id}", representative = item, ids = listOf(item.id), isGrouped = false)
        }
}
