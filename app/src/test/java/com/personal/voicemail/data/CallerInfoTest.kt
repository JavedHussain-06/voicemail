package com.personal.voicemail.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallerInfoTest {
    private val mobile = "+919876500001"

    @Test
    fun carrierWarningMarksSpamAndIsRemovedFromTheName() {
        assertEquals(CallerTag.SPAM, CallerInfo.tag(mobile, "⛔ Spam Alert From Jio"))
        assertEquals(CallerTag.SPAM, CallerInfo.tag(mobile, "(⛔ Spam Alert From Jio) Asha Verma"))
        assertNull(CallerInfo.cleanName("⛔ Spam Alert From Jio", mobile))
        assertEquals("Asha Verma", CallerInfo.cleanName("(⛔ Spam Alert From Jio) Asha Verma", mobile))
    }

    @Test
    fun reservedSeriesAreRecognised() {
        assertEquals(CallerTag.PROMOTION, CallerInfo.tag("+911401234567", null))
        assertEquals(CallerTag.PROMOTION, CallerInfo.tag("1401234567", null))
        assertEquals(CallerTag.SERVICE, CallerInfo.tag("+911600123456", "State Bank"))
    }

    @Test
    fun ordinaryForeignAndShortNumbersAreNotTagged() {
        assertNull(CallerInfo.tag(mobile, "Asha Verma"))
        assertNull(CallerInfo.tag("+14012345678", null))
        assertNull(CallerInfo.tag("140", null))
        assertNull(CallerInfo.tag("01401234567", null))
        // A surname that merely contains a flag word must not count.
        assertNull(CallerInfo.tag(mobile, "Ramscam Lal"))
    }

    @Test
    fun failedVerificationIsSpam() {
        assertEquals(CallerTag.SPAM, CallerInfo.tag(mobile, null, verificationFailed = true))
    }

    @Test
    fun theOwnersReportWinsOverTheCarrier() {
        assertEquals(CallerTag.SPAM, CallerInfo.tag(mobile, "Asha Verma", reported = true))
        assertNull(CallerInfo.tag(mobile, "⛔ Spam Alert From Jio", reported = false))
        assertNull(CallerInfo.tag(mobile, null, verificationFailed = true, reported = false))
        // Clearing spam does not hide the fact that a number is in the promotional series.
        assertEquals(CallerTag.PROMOTION, CallerInfo.tag("+911401234567", null, reported = false))
    }

    @Test
    fun namesThatAreOnlyNumbersAreDropped() {
        assertNull(CallerInfo.cleanName("+91 98765 00001", mobile))
        assertNull(CallerInfo.cleanName("", mobile))
        assertEquals("I S", CallerInfo.cleanName("I S", mobile))
    }
}
