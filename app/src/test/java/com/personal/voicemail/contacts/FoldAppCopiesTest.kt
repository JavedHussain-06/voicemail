package com.personal.voicemail.contacts

import org.junit.Assert.assertEquals
import org.junit.Test

class FoldAppCopiesTest {
    private val google = AccountRef("me@example.com", "com.google")
    private val whatsapp = AccountRef("WhatsApp", "com.whatsapp")
    private val telegram = AccountRef("1", "org.telegram.messenger")

    private fun row(id: Long, name: String, account: AccountRef, vararg numbers: String, starred: Boolean = false) =
        ContactRow(id, "k$id", name, starred, null, listOf(account), numbers.toList(), null, name)

    @Test
    fun appCopiesWithTheSameNumberJoinTheRealContact() {
        val out = foldAppCopies(listOf(
            row(1, "Ravi", whatsapp, "+91 98765 00002"),
            row(2, "Ravi", google, "9876500002"),
            row(3, "Ravi K", telegram, "+919876500002", starred = true)
        ))
        assertEquals(listOf(2L), out.map { it.id })
        assertEquals(listOf(google, whatsapp, telegram), out[0].accounts)
        assertEquals(true, out[0].starred)
    }

    @Test
    fun copiesWithoutARealContactJoinEachOther() {
        val out = foldAppCopies(listOf(row(1, "Sam", whatsapp, "98765 43210"), row(2, "Sam", telegram, "9876543210")))
        assertEquals(1, out.size)
    }

    @Test
    fun differentNumbersStaySeparate() {
        val out = foldAppCopies(listOf(row(1, "A", google, "9000000001"), row(2, "A", whatsapp, "9000000002"), row(3, "B", telegram)))
        assertEquals(listOf(1L, 2L, 3L), out.map { it.id })
    }

    @Test
    fun numberlessCopiesJoinTheContactWithTheSameName() {
        val out = foldAppCopies(listOf(row(1, "Omar", telegram), row(2, "omar", google, "9000000001")))
        assertEquals(listOf(2L), out.map { it.id })
    }

    @Test
    fun realContactsAreNeverJoinedToEachOther() {
        val out = foldAppCopies(listOf(row(1, "Dev", google, "9000000001"), row(2, "Dev Office", google, "9000000001")))
        assertEquals(2, out.size)
    }
}
