package com.personal.voicemail.contacts

import com.personal.voicemail.contacts.SpeedDialRules.assign
import com.personal.voicemail.contacts.SpeedDialRules.keyOf
import com.personal.voicemail.contacts.SpeedDialRules.remove
import com.personal.voicemail.contacts.SpeedDialRules.sameLine
import com.personal.voicemail.contacts.SpeedDialRules.takenByOther
import com.personal.voicemail.contacts.SpeedDialRules.withoutRepeats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedDialRulesTest {
    private val annMobile = "+91 98765 00001"
    private val annWork = "+91 98765 00002"
    private val bob = "+91 98765 00003"
    private val ann = listOf(annMobile, annWork)

    @Test
    fun theSameLineWrittenDifferentlyIsOneLine() {
        assertTrue(sameLine("+91 98765 00001", "09876500001"))
        assertTrue(sameLine("98765-00001", "(987) 650-0001"))
        assertFalse(sameLine(annMobile, annWork))
        assertFalse(sameLine("121", "1121"))
        assertFalse(sameLine("*121#", "121"))
        assertFalse(sameLine("", ""))
    }

    @Test
    fun assigningToAnotherKeyMovesThePerson() {
        val map = assign(mapOf(2 to annMobile), 5, annMobile, ann)
        assertEquals(mapOf(5 to annMobile), map)
    }

    @Test
    fun aPersonsOtherNumberAlsoMovesThemRatherThanUsingASecondKey() {
        assertEquals(mapOf(7 to annWork), assign(mapOf(2 to annMobile), 7, annWork, ann))
        // Same key, other number: the key now dials that number.
        assertEquals(mapOf(2 to annWork), assign(mapOf(2 to annMobile), 2, annWork, ann))
    }

    @Test
    fun takingAnotherPersonsKeyReplacesThemOnly() {
        val map = mapOf(2 to bob, 3 to annMobile, 4 to "121")
        assertTrue(takenByOther(map, 2, ann))
        assertFalse(takenByOther(map, 3, ann))
        assertFalse(takenByOther(map, 9, ann))
        assertEquals(mapOf(2 to annMobile, 4 to "121"), assign(map, 2, annMobile, ann))
    }

    @Test
    fun removingTakesThePersonOffAndLeavesOthers() {
        assertEquals(mapOf(3 to bob), remove(mapOf(2 to "09876500002", 3 to bob), ann))
        assertEquals(mapOf(3 to bob), remove(mapOf(3 to bob), ann))
    }

    @Test
    fun theCurrentKeyIsFoundByAnyOfThePersonsNumbers() {
        assertEquals(4, keyOf(mapOf(4 to annWork, 6 to bob), ann))
        assertNull(keyOf(mapOf(6 to bob), ann))
    }

    @Test
    fun keysOutsideTwoToNineAndEmptyNumbersAreIgnored() {
        val map = mapOf(3 to bob)
        assertEquals(map, assign(map, 1, annMobile, ann))
        assertEquals(map, assign(map, 10, annMobile, ann))
        assertEquals(map, assign(map, 4, "   ", ann))
        assertEquals(map, withoutRepeats(map + (1 to annMobile) + (5 to "")))
    }

    @Test
    fun oldRepeatedAssignmentsKeepTheLowestKey() {
        val stored = mapOf(6 to annMobile, 2 to annMobile, 5 to "098765 00001", 3 to bob)
        assertEquals(mapOf(2 to annMobile, 3 to bob), withoutRepeats(stored))
    }

    @Test
    fun repeatsAcrossAPersonsNumbersNeedToKnowWhoseTheyAre() {
        val stored = mapOf(2 to annMobile, 5 to annWork)
        assertEquals(stored, withoutRepeats(stored))
        assertEquals(mapOf(2 to annMobile), withoutRepeats(stored) { if (it in ann) "ann" else it })
    }
}
