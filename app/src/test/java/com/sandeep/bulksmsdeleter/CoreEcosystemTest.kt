package com.sandeep.bulksmsdeleter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive JVM unit test suite verifying core messaging, security,
 * smart insights, export, segmentation, and ecosystem invariants.
 */
class CoreEcosystemTest {

    // --- SMS Segment Calculator (GSM-7 & Unicode) ---

    @Test
    fun segmentEmptyString() {
        val info = SmsSegmentCalculator.measure("")
        assertEquals(0, info.length)
        assertEquals(160, info.remaining)
        assertEquals(1, info.segments)
        assertFalse(info.isUnicode)
    }

    @Test
    fun segmentExactGsmSingleLimit() {
        val info = SmsSegmentCalculator.measure("a".repeat(160))
        assertEquals(160, info.length)
        assertEquals(0, info.remaining)
        assertEquals(1, info.segments)
        assertFalse(info.isUnicode)
        assertEquals("160/160", info.formatLabel())
    }

    @Test
    fun segmentGsmMultipartRollsOverAt161() {
        val info = SmsSegmentCalculator.measure("a".repeat(161))
        assertEquals(2, info.segments)
        assertEquals(153, info.perSegmentLimit)
        assertEquals(145, info.remaining)
        assertTrue(info.formatLabel().contains("2 SMS"))
    }

    @Test
    fun segmentGsmExtendedCharsCountDouble() {
        val info = SmsSegmentCalculator.measure("€€€")
        assertEquals(6, info.length)
        assertFalse(info.isUnicode)
        assertEquals(1, info.segments)
    }

    @Test
    fun segmentUnicodeSingleLimit() {
        val info = SmsSegmentCalculator.measure("नमस्ते".repeat(10)) // 60 UTF-16 code units
        assertTrue(info.isUnicode)
        assertEquals(1, info.segments)
        assertEquals(70, info.perSegmentLimit)
        assertEquals(10, info.remaining)
    }

    @Test
    fun segmentUnicodeMultipartAt71Chars() {
        val info = SmsSegmentCalculator.measure("ह".repeat(71))
        assertTrue(info.isUnicode)
        assertEquals(2, info.segments)
        assertEquals(67, info.perSegmentLimit)
    }

    @Test
    fun segmentEmojiTriggersUnicode() {
        val info = SmsSegmentCalculator.measure("Hello 😀")
        assertTrue(info.isUnicode)
        assertEquals(1, info.segments)
    }

    // --- CSV & Readable Text Exporter ---

    @Test
    fun csvEscapesCommasQuotesAndNewlines() {
        assertEquals("plain", CsvExporter.escapeCsv("plain"))
        assertEquals("\"a,b\"", CsvExporter.escapeCsv("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvExporter.escapeCsv("say \"hi\""))
        assertEquals("\"line1\nline2\"", CsvExporter.escapeCsv("line1\nline2"))
    }

    @Test
    fun csvExportContainsHeaderAndMmsKind() {
        val items = listOf(
            SmsItem("1", "+919876543210", "Hello, \"friend\"", 1_700_000_000_000L, SmsClassifier.CAT_PERSONAL, type = 1, displayName = "Asha"),
            SmsItem("mms_7", "+919999988888", "[Photo]", 1_700_000_100_000L, SmsClassifier.CAT_PERSONAL, type = 2, displayName = "Dev", isMms = true, mediaMimeType = "image/jpeg")
        )
        val csv = CsvExporter.toCsv(items)
        val lines = csv.trim().lines()
        assertEquals("Date,Direction,Category,Sender,Name,Kind,Body", lines.first())
        assertTrue(csv.contains(",MMS,[Photo]"))
        assertTrue(csv.contains("\"Hello, \"\"friend\"\"\""))
    }

    @Test
    fun readableTextExportIncludesCountAndSenders() {
        val items = listOf(
            SmsItem("1", "HDFC", "Rs.100 debited", 1_700_000_000_000L, SmsClassifier.CAT_BANK, type = 1),
            SmsItem("2", "Mom", "On my way", 1_700_000_060_000L, SmsClassifier.CAT_PERSONAL, type = 2)
        )
        val txt = CsvExporter.toReadableText(items)
        assertTrue(txt.contains("2 messages"))
        assertTrue(txt.contains("HDFC (BANK)"))
        assertTrue(txt.contains("You (PERSONAL)"))
    }

    // --- SmartContextExtractor v3.4 (Spend Summary + Deliveries) ---

    @Test
    fun extractsMonthlySpendSummaryAccurately() {
        val now = 1_700_000_000_000L
        val msgs = listOf(
            SmsItem("1", "AD-HDFC", "Rs.1,500.00 debited from A/C XX1234", now - 86_400_000L, SmsClassifier.CAT_BANK),
            SmsItem("2", "AD-HDFC", "INR 500 spent on card", now - 2 * 86_400_000L, SmsClassifier.CAT_BANK),
            SmsItem("3", "AD-HDFC", "Rs.10,000 credited to your account", now - 3 * 86_400_000L, SmsClassifier.CAT_BANK),
            SmsItem("4", "AD-HDFC", "Rs.9,999 debited old", now - 45 * 86_400_000L, SmsClassifier.CAT_BANK) // outside 30d window
        )
        val summary = SmartContextExtractor.extractSpendSummary(msgs, windowDays = 30, nowMillis = now)
        assertEquals(2000.0, summary.debitedTotal, 0.01)
        assertEquals(10000.0, summary.creditedTotal, 0.01)
        assertEquals(3, summary.transactionCount)
        assertEquals("₹", summary.currencySymbol)
    }

    @Test
    fun spendSummaryHandlesUsdCurrency() {
        val now = 1_700_000_000_000L
        val msgs = listOf(
            SmsItem("1", "CHASE", "Your account debited \$42.50 today", now - 1000L, SmsClassifier.CAT_BANK)
        )
        val summary = SmartContextExtractor.extractSpendSummary(msgs, windowDays = 30, nowMillis = now)
        assertEquals("$", summary.currencySymbol)
        assertEquals(42.5, summary.debitedTotal, 0.01)
    }

    @Test
    fun extractsDeliveryWithAndWithoutTrackingCode() {
        val now = 1_700_000_000_000L
        val msgs = listOf(
            SmsItem("1", "BLUEDART", "Your parcel is out for delivery. AWB: BD123456", now, SmsClassifier.CAT_OTHER),
            SmsItem("2", "AMAZON", "Your package is arriving today before 9pm", now - 1000L, SmsClassifier.CAT_OTHER)
        )
        val insights = SmartContextExtractor.index(msgs)
        assertTrue(insights.any { it.kind == InsightKind.DELIVERY && it.actionValue == "BD123456" })
        assertTrue(insights.any { it.kind == InsightKind.DELIVERY && it.title == "Delivery update" })
    }

    @Test
    fun spendSummaryInsightAppearsAtTopWhenBankTxnsPresent() {
        val now = 1_700_000_000_000L
        val msgs = listOf(
            SmsItem("1", "HDFC", "Rs.250 debited via UPI", now, SmsClassifier.CAT_BANK)
        )
        val insights = SmartContextExtractor.index(msgs)
        assertEquals(InsightKind.SPEND, insights.first().kind)
        assertTrue(insights.first().title.contains("250"))
    }

    @Test
    fun emptyMessagesProduceNoSmartInsights() {
        assertTrue(SmartContextExtractor.index(emptyList()).isEmpty())
    }

    // --- LinkSafety Edge Cases ---

    @Test
    fun linkSafetyFlagsIpAddressUrls() {
        val assess = LinkSafety.assess("http://192.168.1.50/login", "UNKNOWN", "Verify http://192.168.1.50/login", isKnownContact = false)
        assertEquals(LinkSafety.RiskLevel.HIGH, assess.level)
    }

    @Test
    fun linkSafetyFlagsUnencryptedHttpFromUnknownSender() {
        val assess = LinkSafety.assess("http://some-site.org/deal", "9999988888", "Check http://some-site.org/deal", isKnownContact = false)
        assertTrue(assess.level == LinkSafety.RiskLevel.MEDIUM || assess.level == LinkSafety.RiskLevel.HIGH)
    }

    @Test
    fun linkSafetyRecognizesAlphanumericBrandSender() {
        val assess = LinkSafety.assess("https://example.org", "AD-HDFCBK", "Info https://example.org", isKnownContact = false)
        assertNotNull(assess.domain)
        assertTrue(assess.reasons.isNotEmpty())
    }

    @Test
    fun linkSafetyHandlesShortenerDomains() {
        val assess = LinkSafety.assess("https://tinyurl.com/abc123", "+919876543210", "See https://tinyurl.com/abc123", isKnownContact = false)
        assertTrue(assess.reasons.any { it.contains("Shortened", ignoreCase = true) || it.contains("short", ignoreCase = true) })
    }

    // --- RichTextFormatter Edge Cases ---

    @Test
    fun markdownPreservesCodeAndBullets() {
        val md = "Use `git status` and:\n- first\n- second"
        assertTrue(RichTextFormatter.hasMarkdown(md))
        assertEquals("Use git status and:\n• first\n• second", RichTextFormatter.stripFormatting(md))
    }

    @Test
    fun markdownStripsNestedStylesCleanly() {
        assertEquals("bold italic strike", RichTextFormatter.stripFormatting("**bold** *italic* ~~strike~~"))
    }

    @Test
    fun markdownLeavesNormalPunctuationUntouched() {
        assertFalse(RichTextFormatter.hasMarkdown("Call me at 5pm tomorrow."))
        assertEquals("2 * 3 = 6", RichTextFormatter.stripFormatting("2 * 3 = 6"))
    }

    // --- AppSecurity Edge Cases ---

    @Test
    fun securityRejectsShortChannelPin() {
        assertNull(AppSecurity.deriveChannelKey(""))
        assertNull(AppSecurity.deriveChannelKey("12"))
        assertNull(AppSecurity.deriveChannelKey("123"))
        assertNotNull(AppSecurity.deriveChannelKey("1234"))
    }

    @Test
    fun securityRejectsTruncatedCiphertext() {
        val key = AppSecurity.deriveChannelKey("4321")!!
        val shortBuf = ByteArray(10)
        assertNull(AppSecurity.decryptPacket(shortBuf, shortBuf.size, key))
    }

    @Test
    fun securityDifferentPinsProduceDifferentCiphertexts() {
        val k1 = AppSecurity.deriveChannelKey("1234")!!
        val k2 = AppSecurity.deriveChannelKey("5678")!!
        val plain = "secret-sms-backup-json".toByteArray(Charsets.UTF_8)
        val c1 = AppSecurity.encryptPacket(plain, k1)
        val c2 = AppSecurity.encryptPacket(plain, k2)
        assertFalse(c1.contentEquals(c2))
        assertEquals("secret-sms-backup-json", String(AppSecurity.decryptPacket(c1, c1.size, k1)!!, Charsets.UTF_8))
        assertNull(AppSecurity.decryptPacket(c1, c1.size, k2))
    }

    @Test
    fun securityRejectsEmptyPayloadAndRoundTripsSingleByte() {
        val key = AppSecurity.deriveChannelKey("9999")!!
        val encEmpty = AppSecurity.encryptPacket(ByteArray(0), key)
        assertNull(AppSecurity.decryptPacket(encEmpty, encEmpty.size, key))
        val encOne = AppSecurity.encryptPacket(byteArrayOf(42), key)
        val decOne = AppSecurity.decryptPacket(encOne, encOne.size, key)
        assertNotNull(decOne)
        assertEquals(1, decOne!!.size)
        assertEquals(42.toByte(), decOne[0])
    }

    // --- SmsClassifier Additional Edge Cases ---

    @Test
    fun classifierHandlesEmptyInputsSafely() {
        assertEquals("unknown", SmsClassifier.normalizeSenderKey("   "))
        assertEquals(SmsClassifier.CAT_OTHER, SmsClassifier.categorize("", ""))
        assertNull(SmsClassifier.extractOtp(""))
    }

    @Test
    fun classifierPreservesAlphanumericSenderLowercase() {
        assertEquals("ad-hdfcbk", SmsClassifier.normalizeSenderKey("  AD-HDFCBK  "))
        assertEquals("9876543210", SmsClassifier.normalizeSenderKey("+91 (98765) 432-10"))
        assertEquals("9876543210", SmsClassifier.normalizeSenderKey("00919876543210"))
    }

    @Test
    fun classifierExtracts4To8DigitOtp() {
        assertEquals("4829", SmsClassifier.extractOtp("Your OTP is 4829"))
        assertEquals("84729104", SmsClassifier.extractOtp("Use verification code 84729104 to login"))
        assertNull(SmsClassifier.extractOtp("Order delivered at gate 12"))
    }

    @Test
    fun classifierCategorizesBankStatementsAndEmi() {
        assertEquals(SmsClassifier.CAT_BANK, SmsClassifier.categorize("ICICI", "Your EMI of Rs.4,500 is due."))
        assertEquals(SmsClassifier.CAT_BANK, SmsClassifier.categorize("SBI", "Available balance is INR 9,200.50"))
    }

    @Test
    fun deleteChunksSkipBlankAndDuplicates() {
        val chunks = SmsClassifier.buildDeleteChunks(listOf("1", "1", " ", "", "2", "3"), chunkSize = 2)
        assertEquals(listOf(listOf("1", "2"), listOf("3")), chunks)
    }

    // --- Themes, Fonts & FeatureFlags Sanity ---

    @Test
    fun themesHaveUniqueIdsAndValidHexAccents() {
        val ids = AppPrefs.ALL_THEMES.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (t in AppPrefs.ALL_THEMES) {
            assertTrue("Bad accent hex for ${t.id}: ${t.accentHex}", t.accentHex.matches(Regex("^#[0-9A-Fa-f]{6}$")))
            assertTrue(t.label.isNotBlank())
            assertTrue(t.shortLabel.isNotBlank())
        }
    }

    @Test
    fun folderColorsAreValidHex() {
        assertTrue(AppPrefs.FOLDER_COLORS.size >= 6)
        for ((hex, name) in AppPrefs.FOLDER_COLORS) {
            assertTrue(name.isNotBlank())
            assertTrue(hex.matches(Regex("^#[0-9A-Fa-f]{6}$")))
        }
    }

    @Test
    fun featureFlagsKeepCloudSyncExplicitlyOff() {
        assertFalse(FeatureFlags.MULTI_DEVICE_SYNC)
        assertTrue(FeatureFlags.CUSTOM_FOLDERS)
        assertTrue(FeatureFlags.RICH_TEXT_MARKDOWN)
        assertTrue(FeatureFlags.LOCKED_CHATS_AND_PRIVACY)
        assertTrue(FeatureFlags.PER_CONTACT_SMS_ONLY)
    }

    @Test
    fun mmsFieldsDefaultCleanlyWithoutBreakingSmsItem() {
        val sms = SmsItem("10", "12345", "Hi", 100L, SmsClassifier.CAT_PERSONAL)
        assertFalse(sms.isMms)
        assertNull(sms.mediaUri)
        val mms = sms.copy(id = "mms_10", isMms = true, mediaUri = "content://mms/part/9", mediaMimeType = "image/png", mediaName = "pic.png")
        assertTrue(mms.isMms)
        assertEquals("image/png", mms.mediaMimeType)
    }
}
