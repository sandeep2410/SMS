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
}
