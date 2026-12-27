package com.sandeep.bulksmsdeleter

import java.util.Locale

/**
 * Local, zero-cloud indexed message context interface.
 * Extracts actionable items (OTP codes, dates/plans, flights/PNR/tracking, bills/amounts)
 * strictly on-device so smart assistant actions work with zero data leaving the phone.
 */
interface MessageContextIndex {
    fun index(messages: List<SmsItem>): List<SmartInsight>
}

enum class InsightKind(val badge: String) {
    OTP("CODE"),
    FLIGHT("TRIP"),
    DELIVERY("PARCEL"),
    SPEND("SPEND"),
    PLAN("PLAN"),
    BILL("BILL")
}

data class SpendSummary(
    val debitedTotal: Double,
    val creditedTotal: Double,
    val transactionCount: Int,
    val currencySymbol: String = "₹"
)

data class SmartInsight(
    val kind: InsightKind,
    val title: String,
    val detail: String,
    val actionValue: String,
    val senderAddress: String,
    val senderDisplay: String,
    val dateMillis: Long
)

object SmartContextExtractor : MessageContextIndex {

    private val PNR_REGEX = Regex("(?i)\\b(?:pnr|booking(?:\\s*id)?|flight|order\\s*#?|awb|tracking)\\s*[:\\-#]?\\s*([A-Z0-9]{5,14})\\b")
    private val FLIGHT_CODE_REGEX = Regex("\\b([A-Z0-9]{2}-\\d{3,4}|6E\\d{3,4}|AI\\d{3,4}|UK\\d{3,4})\\b")
    private val AMOUNT_REGEX = Regex("(?i)(?:rs\\.?|inr|₹|\\$)\\s*([0-9,]+(?:\\.\\d{1,2})?)")
    private val PLAN_DATE_REGEX = Regex("(?i)\\b(tomorrow|today|\\d{1,2}\\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*|\\d{1,2}/\\d{1,2}(?:/\\d{2,4})?)\\b")
    private val TIME_REGEX = Regex("(?i)\\b(\\d{1,2}(?::\\d{2})?\\s?(?:am|pm))\\b")
    private val PLAN_KEYWORDS = listOf("meeting", "appointment", "interview", "call me", "dinner", "lunch", "party", "schedule", "reminder", "flight", "train", "departure")
    private val BILL_KEYWORDS = listOf("due", "bill", "emi", "payment", "pay before", "last date", "overdue")
    private val DELIVERY_KEYWORDS = listOf("out for delivery", "shipped", "dispatched", "delivered today", "parcel", "courier", "arriving today", "package")
    private val DEBIT_KEYWORDS = listOf("debited", "spent", "paid rs", "paid ₹", "withdrawn", "sent rs", "sent ₹")
    private val CREDIT_KEYWORDS = listOf("credited", "received rs", "received ₹", "refunded", "deposited")

    fun extractSpendSummary(messages: List<SmsItem>, windowDays: Int = 30, nowMillis: Long = System.currentTimeMillis()): SpendSummary {
        val cutoff = if (windowDays > 0) nowMillis - windowDays * 86_400_000L else 0L
        var debited = 0.0
        var credited = 0.0
        var count = 0
        var currency = "₹"

        for (item in messages) {
            if (item.dateMillis < cutoff && cutoff > 0L) continue
            if (item.category != SmsClassifier.CAT_BANK) continue
            val lower = item.body.lowercase(Locale.ROOT)
            val m = AMOUNT_REGEX.find(item.body) ?: continue
            val amt = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: continue
            if (amt <= 0.0) continue
            if (m.value.contains("$")) currency = "$"
            val isDebit = DEBIT_KEYWORDS.any { lower.contains(it) }
            val isCredit = CREDIT_KEYWORDS.any { lower.contains(it) }
            if (isDebit) {
                debited += amt
                count++
            } else if (isCredit) {
                credited += amt
                count++
            }
        }
        return SpendSummary(debited, credited, count, currency)
    }

    override fun index(messages: List<SmsItem>): List<SmartInsight> {
        val insights = mutableListOf<SmartInsight>()
        val recent = messages.sortedByDescending { it.dateMillis }.take(250)

        // 0. Monthly spend summary across recent bank SMS (if any transactions found)
        val spend = extractSpendSummary(recent, windowDays = 30, nowMillis = recent.firstOrNull()?.dateMillis ?: System.currentTimeMillis())
        if (spend.transactionCount > 0) {
            val debStr = String.format(Locale.US, "%,.0f", spend.debitedTotal)
            val crStr = String.format(Locale.US, "%,.0f", spend.creditedTotal)
            insights.add(
                SmartInsight(
                    kind = InsightKind.SPEND,
                    title = "Spent ${spend.currencySymbol}$debStr · In ${spend.currencySymbol}$crStr",
                    detail = "${spend.transactionCount} bank transaction${if (spend.transactionCount == 1) "" else "s"} in last 30 days",
                    actionValue = "Spent: ${spend.currencySymbol}$debStr, Credited: ${spend.currencySymbol}$crStr (${spend.transactionCount} txns)",
                    senderAddress = "",
                    senderDisplay = "Local Summary",
                    dateMillis = recent.firstOrNull()?.dateMillis ?: 0L
                )
            )
        }

        for (item in recent) {
            val body = item.body.trim()
            if (body.isEmpty()) continue
            val lower = body.lowercase(Locale.ROOT)
            val disp = item.displayName.ifBlank { item.address }

            // 1. OTP / verification codes
            val otp = SmsClassifier.extractOtp(body)
            if (otp != null) {
                insights.add(
                    SmartInsight(
                        kind = InsightKind.OTP,
                        title = "Code $otp",
                        detail = "From $disp · ${body.replace("\n", " ").take(64)}",
                        actionValue = otp,
                        senderAddress = item.address,
                        senderDisplay = disp,
                        dateMillis = item.dateMillis
                    )
                )
                continue
            }

            // 2. Flights, PNR & Tracking codes
            val flight = FLIGHT_CODE_REGEX.find(body)?.groupValues?.get(1)
            val pnr = PNR_REGEX.find(body)?.groupValues?.get(1)
            if (flight != null || pnr != null) {
                val code = flight ?: pnr!!
                val isDelivery = flight == null && DELIVERY_KEYWORDS.any { lower.contains(it) }
                val label = when {
                    flight != null -> "Flight $flight"
                    isDelivery -> "Parcel $pnr"
                    else -> "Ref $pnr"
                }
                insights.add(
                    SmartInsight(
                        kind = if (isDelivery) InsightKind.DELIVERY else InsightKind.FLIGHT,
                        title = label,
                        detail = "From $disp · ${body.replace("\n", " ").take(64)}",
                        actionValue = code,
                        senderAddress = item.address,
                        senderDisplay = disp,
                        dateMillis = item.dateMillis
                    )
                )
                continue
            }

            // 2b. Delivery status without tracking code
            if (DELIVERY_KEYWORDS.any { lower.contains(it) }) {
                insights.add(
                    SmartInsight(
                        kind = InsightKind.DELIVERY,
                        title = "Delivery update",
                        detail = "From $disp · ${body.replace("\n", " ").take(64)}",
                        actionValue = body.replace("\n", " ").take(120),
                        senderAddress = item.address,
                        senderDisplay = disp,
                        dateMillis = item.dateMillis
                    )
                )
                continue
            }

            // 3. Bills / Dues
            if (BILL_KEYWORDS.any { lower.contains(it) }) {
                val amt = AMOUNT_REGEX.find(body)?.value
                if (amt != null) {
                    insights.add(
                        SmartInsight(
                            kind = InsightKind.BILL,
                            title = "Due $amt",
                            detail = "From $disp · ${body.replace("\n", " ").take(64)}",
                            actionValue = amt,
                            senderAddress = item.address,
                            senderDisplay = disp,
                            dateMillis = item.dateMillis
                        )
                    )
                    continue
                }
            }

            // 4. Dates & Plans -> Add to Calendar action
            val dateMatch = PLAN_DATE_REGEX.find(body)?.groupValues?.get(1)
            val timeMatch = TIME_REGEX.find(body)?.groupValues?.get(1)
            if (dateMatch != null && (PLAN_KEYWORDS.any { lower.contains(it) } || timeMatch != null)) {
                val whenStr = if (timeMatch != null) "$dateMatch, $timeMatch" else dateMatch
                insights.add(
                    SmartInsight(
                        kind = InsightKind.PLAN,
                        title = "Plan · $whenStr",
                        detail = "From $disp · ${body.replace("\n", " ").take(64)}",
                        actionValue = body.replace("\n", " ").take(120),
                        senderAddress = item.address,
                        senderDisplay = disp,
                        dateMillis = item.dateMillis
                    )
                )
            }
        }
        return insights.take(30)
    }
}
