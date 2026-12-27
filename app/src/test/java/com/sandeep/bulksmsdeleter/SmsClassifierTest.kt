package com.sandeep.bulksmsdeleter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsClassifierTest {

    @Test
    fun categorizesOtpMessages() {
        assertEquals(SmsClassifier.CAT_OTP, SmsClassifier.categorize("VK-AMAZON", "Your OTP for login is 482910."))
        assertEquals(SmsClassifier.CAT_OTP, SmsClassifier.categorize("GOOGLE", "G-123456 is your Google verification code."))
    }

    @Test
    fun categorizesBankMessages() {
        assertEquals(SmsClassifier.CAT_BANK, SmsClassifier.categorize("AD-HDFCBK", "Rs.500.00 debited from A/C XX1234 via UPI."))
        assertEquals(SmsClassifier.CAT_BANK, SmsClassifier.categorize("VM-ICICIB", "Avl Bal INR 12,340.50 in your account."))
    }

    @Test
    fun categorizesPromoMessages() {
        assertEquals(SmsClassifier.CAT_PROMO, SmsClassifier.categorize("JM-MYNTRA", "Mega Sale! Flat 50% off coupon inside."))
        assertEquals(SmsClassifier.CAT_PROMO, SmsClassifier.categorize("VM-OFFERS", "Claim cashback voucher now, limited time offer."))
    }

    @Test
    fun categorizesPersonalNumbers() {
        assertEquals(SmsClassifier.CAT_PERSONAL, SmsClassifier.categorize("+91 98765-43210", "Hey, call me when free"))
        assertEquals(SmsClassifier.CAT_PERSONAL, SmsClassifier.categorize("9876543210", "See you at 6pm"))
    }

    @Test
    fun doesNotMisclassifyUnknownSendersAsPromo() {
        assertEquals(SmsClassifier.CAT_OTHER, SmsClassifier.categorize("BLUEDART", "Your parcel is out for delivery today."))
        assertEquals(SmsClassifier.CAT_OTHER, SmsClassifier.categorize("SCHOOL-A", "Parent meeting scheduled for Friday."))
    }

    @Test
    fun buildsSafeDistinctDeleteChunks() {
        val ids = (1..250).map { it.toString() } + listOf("1", "2", "", "   ")
        val chunks = SmsClassifier.buildDeleteChunks(ids, chunkSize = 100)
        assertEquals(3, chunks.size)
        assertEquals(100, chunks[0].size)
        assertEquals(100, chunks[1].size)
        assertEquals(50, chunks[2].size)
    }

    @Test
    fun filtersByAgeCategoryAndKeyword() {
        val now = 1_700_000_000_000L
        val oldPromo = SmsItem("1", "VM-SALE", "Big discount today", now - 45L * 86_400_000L, SmsClassifier.CAT_PROMO)
        val newPromo = SmsItem("2", "VM-SALE", "New coupon offer", now - 2L * 86_400_000L, SmsClassifier.CAT_PROMO)

        assertTrue(SmsClassifier.matchesFilters(oldPromo, SmsClassifier.CAT_PROMO, "discount", 30, now))
        assertFalse(SmsClassifier.matchesFilters(newPromo, SmsClassifier.CAT_PROMO, "", 30, now))
        assertFalse(SmsClassifier.matchesFilters(oldPromo, SmsClassifier.CAT_BANK, "", 0, now))
    }

    @Test
    fun groupsMessagesBySenderAndSortsNewestFirst() {
        val items = listOf(
            SmsItem("1", "AD-HDFCBK", "Older bank SMS", 100L, SmsClassifier.CAT_BANK),
            SmsItem("2", "VK-AMAZON", "OTP 1234", 300L, SmsClassifier.CAT_OTP),
            SmsItem("3", "ad-hdfcbk", "Newer bank SMS", 200L, SmsClassifier.CAT_BANK)
        )
        val grouped = SmsClassifier.groupRowsBySender(items)
        assertEquals(2, grouped.size)
        assertEquals("VK-AMAZON", grouped[0].representative.address)
        assertEquals(1, grouped[0].count)
        assertEquals("Newer bank SMS", grouped[1].representative.body)
        assertEquals(2, grouped[1].count)
        assertEquals(listOf("1", "3"), grouped[1].ids)
    }

    @Test
    fun encryptsAndRejectsTamperedWalkiePackets() {
        val key = AppSecurity.deriveChannelKey("7391")!!
        val wrongKey = AppSecurity.deriveChannelKey("1111")!!
        val plain = "hello-secure-voice".toByteArray(Charsets.UTF_8)

        val encrypted = AppSecurity.encryptPacket(plain, key)
        val decrypted = AppSecurity.decryptPacket(encrypted, encrypted.size, key)
        assertEquals("hello-secure-voice", String(decrypted!!, Charsets.UTF_8))

        // Wrong PIN must fail authentication
        assertEquals(null, AppSecurity.decryptPacket(encrypted, encrypted.size, wrongKey))

        // Flip 1 bit -> GCM auth tag must reject tampered packet
        encrypted[encrypted.lastIndex] = (encrypted[encrypted.lastIndex].toInt() xor 0x01).toByte()
        assertEquals(null, AppSecurity.decryptPacket(encrypted, encrypted.size, key))
    }

    @Test
    fun normalizesPhoneNumbersIntoOneThread() {
        val items = listOf(
            SmsItem("1", "+91 98765-43210", "First", 100L, SmsClassifier.CAT_PERSONAL, type = 1),
            SmsItem("2", "09876543210", "Second", 200L, SmsClassifier.CAT_PERSONAL, type = 2),
            SmsItem("3", "9876543210", "Third", 300L, SmsClassifier.CAT_PERSONAL, type = 1)
        )
        val grouped = SmsClassifier.groupRowsBySender(items)
        assertEquals(1, grouped.size)
        assertEquals(3, grouped[0].count)
        assertEquals("Third", grouped[0].representative.body)
    }

    @Test
    fun extractsOtpCodesOnlyFromOtpMessages() {
        assertEquals("482910", SmsClassifier.extractOtp("Your OTP for login is 482910. Valid 10 min."))
        assertEquals("123456", SmsClassifier.extractOtp("G-123456 is your Google verification code."))
        assertEquals(null, SmsClassifier.extractOtp("Rs.500 debited from A/C 1234 via UPI."))
        assertEquals(null, SmsClassifier.extractOtp("Meet me at 6pm."))
    }

    @Test
    fun sortsPinnedRowsFirstAndCountsUnread() {
        val items = listOf(
            SmsItem("1", "+91 9876543210", "Old pinned msg", 100L, SmsClassifier.CAT_PERSONAL, type = 1, isRead = false),
            SmsItem("2", "AD-HDFCBK", "New bank msg", 500L, SmsClassifier.CAT_BANK, type = 1, isRead = false),
            SmsItem("3", "9876543210", "Sent reply", 200L, SmsClassifier.CAT_PERSONAL, type = 2, isRead = false),
            SmsItem("4", "9876543210", "Second unread", 150L, SmsClassifier.CAT_PERSONAL, type = 1, isRead = false)
        )
        val pinned = setOf("9876543210")
        val grouped = SmsClassifier.groupRowsBySender(items, pinned)
        assertEquals(2, grouped.size)
        assertTrue(grouped[0].isPinned)
        assertEquals("9876543210", grouped[0].senderKey)
        assertEquals(2, grouped[0].unreadCount) // only incoming type == 1 unread counted
        assertFalse(grouped[1].isPinned)
        assertEquals("AD-HDFCBK", grouped[1].representative.address)

        val flat = SmsClassifier.toFlatRows(items, pinned)
        assertTrue(flat[0].isPinned)
        assertTrue(flat[1].isPinned)
        assertTrue(flat[2].isPinned)
        assertFalse(flat[3].isPinned)
    }

    @Test
    fun matchesDisplayNameInSearchFilter() {
        val item = SmsItem(
            id = "1",
            address = "+919876543210",
            body = "Hello there",
            dateMillis = 100L,
            category = SmsClassifier.CAT_PERSONAL,
            displayName = "Mom"
        )
        assertTrue(SmsClassifier.matchesFilters(item, SmsClassifier.CAT_ALL, "mom", 0, 200L))
    }

    @Test
    fun cyclesAllThemesForwardAndBackward() {
        assertEquals(6, AppPrefs.ALL_THEMES.size)
        assertEquals(AppPrefs.THEME_OBSIDIAN, AppPrefs.ALL_THEMES.first().id)
        assertFalse(AppPrefs.isCosmicTheme(AppPrefs.THEME_OBSIDIAN))
        assertTrue(AppPrefs.isCosmicTheme(AppPrefs.THEME_GALAXY))
        assertTrue(AppPrefs.isLightTheme(AppPrefs.THEME_SILVER))
        assertFalse(AppPrefs.isCosmicTheme(AppPrefs.THEME_GRAPHITE))
        assertFalse(AppPrefs.isCosmicTheme(AppPrefs.THEME_SILVER))
        assertEquals(AppPrefs.THEME_OBSIDIAN, AppPrefs.themeInfo("dark").id)
        assertEquals(AppPrefs.THEME_SILVER, AppPrefs.themeInfo("light").id)

        var cur = AppPrefs.THEME_OBSIDIAN
        repeat(AppPrefs.ALL_THEMES.size) { cur = AppPrefs.nextTheme(cur, 1) }
        assertEquals(AppPrefs.THEME_OBSIDIAN, cur)

        val prev = AppPrefs.nextTheme(AppPrefs.THEME_OBSIDIAN, -1)
        assertEquals(AppPrefs.ALL_THEMES.last().id, prev)
    }

    @Test
    fun detectsHighRiskScamLinksAndSafeLinks() {
        val scam = LinkSafety.assess(
            rawUrl = "http://bit.ly/free-kyc",
            senderAddress = "VM-ALERT",
            messageBody = "URGENT: Your KYC will be blocked today. Verify now http://bit.ly/free-kyc",
            isKnownContact = false
        )
        assertEquals(LinkSafety.RiskLevel.HIGH, scam.level)
        assertTrue(scam.reasons.size >= 3)

        val safe = LinkSafety.assess(
            rawUrl = "https://example.com/info",
            senderAddress = "+919876543210",
            messageBody = "Check out this page https://example.com/info",
            isKnownContact = true
        )
        assertEquals(LinkSafety.RiskLevel.LOW, safe.level)
    }

    @Test
    fun extractsSmartInsightsLocally() {
        val msgs = listOf(
            SmsItem("1", "VK-BANK", "Your OTP is 654321 for login", 500L, SmsClassifier.CAT_OTP),
            SmsItem("2", "INDIGO", "Flight 6E-204 confirmed for tomorrow", 400L, SmsClassifier.CAT_OTHER),
            SmsItem("3", "BESCOM", "Electricity bill due Rs.1,250.00 before Friday", 300L, SmsClassifier.CAT_BANK),
            SmsItem("4", "Mom", "Dinner tomorrow at 8 pm", 200L, SmsClassifier.CAT_PERSONAL, displayName = "Mom")
        )
        val insights = SmartContextExtractor.index(msgs)
        assertTrue(insights.any { it.kind == InsightKind.OTP && it.actionValue == "654321" })
        assertTrue(insights.any { it.kind == InsightKind.FLIGHT && it.actionValue.contains("6E-204") })
        assertTrue(insights.any { it.kind == InsightKind.BILL && it.title.contains("1,250") })
        assertTrue(insights.any { it.kind == InsightKind.PLAN && it.title.contains("tomorrow") })
    }

    @Test
    fun stripsAndDetectsMarkdownFormatting() {
        val md = "Hi **friend**, check *this* ~~old~~ `1234`\n- item one"
        assertTrue(RichTextFormatter.hasMarkdown(md))
        assertEquals("Hi friend, check this old 1234\n• item one", RichTextFormatter.stripFormatting(md))
        assertFalse(RichTextFormatter.hasMarkdown("Plain text message"))
    }
}
