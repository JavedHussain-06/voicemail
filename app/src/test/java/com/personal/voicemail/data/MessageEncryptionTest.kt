package com.personal.voicemail.data

import com.personal.voicemail.data.crypto.ChunkedEncryptedFile
import com.personal.voicemail.data.crypto.FieldCipher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

class MessageEncryptionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
    private val otherKey = SecretKeySpec(ByteArray(32) { 7 }, "AES")
    private val row = VoicemailEntity(1, "Asha Verma", "+919876500001", transcript = "CALL ME BACK", audioFilePath = "a.vm")

    // ---- text

    @Test
    fun textRoundTripsAndNeverRepeats() {
        val first = FieldCipher.encrypt(key, "+919876500001", "phone")
        assertTrue(FieldCipher.isEncrypted(first))
        assertFalse(first.contains("9876500001"))
        assertNotEquals(first, FieldCipher.encrypt(key, "+919876500001", "phone"))
        assertEquals("+919876500001", FieldCipher.decrypt(key, first, "phone"))
        // Encrypting twice, as a repeated migration would, changes nothing.
        assertEquals(first, FieldCipher.encrypt(key, first, "phone"))
    }

    @Test
    fun olderPlainTextIsReadAsItIs() = assertEquals("hello", FieldCipher.decrypt(key, "hello", "transcript"))

    @Test
    fun textCannotBeReadWithAnotherKeyOrMovedToAnotherField() {
        val sealed = FieldCipher.encrypt(key, "secret", "transcript")
        assertThrows(Exception::class.java) { FieldCipher.decrypt(otherKey, sealed, "transcript") }
        assertThrows(Exception::class.java) { FieldCipher.decrypt(key, sealed, "phone") }
    }

    @Test
    fun aStoredRowHidesWhoCalledAndWhatTheySaid() {
        val stored = row.sealed(key)
        listOf(stored.callerName!!, stored.phoneNumber, stored.transcript).forEach { assertTrue(FieldCipher.isEncrypted(it)) }
        assertEquals(row, stored.revealed(key))
        assertEquals(stored, stored.sealed(key))
    }

    @Test
    fun aRowThatCannotBeDecryptedSaysSo() {
        val shown = row.sealed(key).revealed(null)
        assertNull(shown.callerName)
        assertEquals("Unknown", shown.phoneNumber)
        assertTrue(shown.transcript.contains("can't be read"))
    }

    // ---- audio files

    private fun write(file: File, data: ByteArray, step: Int = 7_001) {
        val writer = ChunkedEncryptedFile(key).newWriter(file)
        var at = 0
        while (at < data.size) {
            val count = minOf(step, data.size - at)
            writer.write(data, at, count)
            at += count
        }
        writer.finish()
    }

    private fun readAll(file: File) = ByteArrayOutputStream().also { out ->
        MessageFiles.decrypt(key, file) { block, size -> out.write(block, 0, size) }
    }.toByteArray()

    @Test
    fun audioAcrossSeveralChunksReadsBackWholeAndFromAnyPosition() {
        val data = Random(1).nextBytes(200_000)
        val file = folder.newFile("message.vm")
        write(file, data)
        assertArrayEquals(data, readAll(file))
        ChunkedEncryptedFile(key).openReader(file).use { reader ->
            assertEquals(data.size.toLong(), reader.length)
            val part = ByteArray(1_000)
            assertEquals(1_000, reader.read(65_000, part))
            assertArrayEquals(data.copyOfRange(65_000, 66_000), part)
            assertEquals(100, reader.read(199_900, part))
            assertEquals(-1, reader.read(200_000, part))
        }
    }

    @Test
    fun theFileHoldsNoPlainAudio() {
        val data = "RIFF-this-is-the-callers-voice".repeat(50).toByteArray()
        val file = folder.newFile("message.vm")
        write(file, data)
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains("callers-voice"))
    }

    @Test
    fun alteredCutRenamedOrUnfinishedFilesAreRefused() {
        val data = Random(2).nextBytes(100_000)
        val file = folder.newFile("message.vm")
        write(file, data)

        val renamed = folder.newFile("other.vm")
        file.copyTo(renamed, overwrite = true)
        assertThrows(Exception::class.java) { readAll(renamed) }

        val altered = File(folder.newFolder("a"), "message.vm")
        file.copyTo(altered)
        RandomAccessFile(altered, "rw").use { it.seek(500); val b = it.read(); it.seek(500); it.write(b xor 1) }
        assertThrows(Exception::class.java) { readAll(altered) }

        val cut = File(folder.newFolder("b"), "message.vm")
        file.copyTo(cut)
        RandomAccessFile(cut, "rw").use { it.setLength(70_000) }
        assertThrows(Exception::class.java) { readAll(cut) }

        val unfinished = folder.newFile("unfinished.vm")
        ChunkedEncryptedFile(key).newWriter(unfinished).apply { write(data); close() }
        assertThrows(Exception::class.java) { readAll(unfinished) }
    }

    // ---- converting and capturing

    @Test
    fun convertingKeepsEveryByte() {
        val plain = folder.newFile("old.wav").apply { writeBytes(Random(3).nextBytes(150_000)) }
        val message = File(folder.root, "new.vm")
        assertTrue(MessageFiles.encrypt(key, plain, message))
        assertArrayEquals(plain.readBytes(), readAll(message))
    }

    private val header = { length: Long -> "HDR$length;".toByteArray() }

    @Test
    fun aCaptureBecomesAnEncryptedMessageAndLeavesNothingPlain() {
        val directory = folder.newFolder("rec")
        val audio = Random(4).nextBytes(90_000)
        val capture = MessageCapture(directory, "voicemail_1", key)
        capture.write(audio, 40_000)
        capture.write(audio.copyOfRange(40_000, 90_000), 50_000)
        assertEquals(90_000L, capture.length)
        val message = capture.save(16, header)
        assertEquals("voicemail_1.vm", message.name)
        assertArrayEquals(header(90_000) + audio, readAll(message))
        assertEquals(listOf("voicemail_1.vm"), directory.list()!!.toList())
    }

    @Test
    fun anEmptyCaptureIsSavedAsSilence() {
        val message = MessageCapture(folder.newFolder("rec"), "voicemail_2", key).save(16, header)
        assertArrayEquals(header(16) + ByteArray(16), readAll(message))
    }

    @Test
    fun withoutAKeyTheMessageIsKeptPlainRatherThanLost() {
        val directory = folder.newFolder("rec")
        val capture = MessageCapture(directory, "voicemail_3", null)
        capture.write(byteArrayOf(1, 2, 3), 3)
        val message = capture.save(16, header)
        assertEquals("voicemail_3.wav", message.name)
        assertArrayEquals(header(3) + byteArrayOf(1, 2, 3), message.readBytes())
        assertEquals(listOf("voicemail_3.wav"), directory.list()!!.toList())
    }

    @Test
    fun aDiscardedCaptureLeavesNoFile() {
        val directory = folder.newFolder("rec")
        MessageCapture(directory, "voicemail_4", key).apply { write(ByteArray(10), 10); discard() }
        assertTrue(directory.list()!!.isEmpty())
    }
}
