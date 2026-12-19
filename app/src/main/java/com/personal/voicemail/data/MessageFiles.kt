package com.personal.voicemail.data

import android.media.MediaDataSource
import com.personal.voicemail.data.crypto.ChunkedEncryptedFile
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import javax.crypto.SecretKey

/** How message audio is kept on disk. Encrypted files end in [EXTENSION] and hold a whole WAV file. */
object MessageFiles {
    const val EXTENSION = "vm"
    private const val BUFFER = ChunkedEncryptedFile.CHUNK_SIZE

    fun isEncrypted(path: String) = path.endsWith(".$EXTENSION")

    /**
     * Writes an encrypted copy of [plain] to [destination] and reads it back. Returns true only when the copy
     * decrypts to exactly the same bytes; otherwise the copy is removed and the caller keeps the original.
     */
    fun encrypt(key: SecretKey, plain: File, destination: File): Boolean {
        val crypto = ChunkedEncryptedFile(key)
        val original = MessageDigest.getInstance("SHA-256")
        val writer = crypto.newWriter(destination)
        try {
            plain.inputStream().use { input -> input.forEachBlock { block, size -> original.update(block, 0, size); writer.write(block, 0, size) } }
            writer.finish()
            val copy = MessageDigest.getInstance("SHA-256")
            decrypt(key, destination) { block, size -> copy.update(block, 0, size) }
            if (original.digest().contentEquals(copy.digest())) return true
        } catch (t: Throwable) {
            writer.close()
            destination.delete()
            throw t
        }
        destination.delete()
        return false
    }

    fun decrypt(key: SecretKey, source: File, onBlock: (ByteArray, Int) -> Unit) {
        ChunkedEncryptedFile(key).openReader(source).use { reader ->
            val buffer = ByteArray(BUFFER)
            var position = 0L
            while (true) {
                val count = reader.read(position, buffer)
                if (count < 0) break
                onBlock(buffer, count)
                position += count
            }
        }
    }

    /** Lets the player read an encrypted message directly, so no decrypted copy is ever written to disk. */
    fun playbackSource(key: SecretKey, source: File): MediaDataSource {
        val reader = ChunkedEncryptedFile(key).openReader(source)
        return object : MediaDataSource() {
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int) = reader.read(position, buffer, offset, size)
            override fun getSize() = reader.length
            override fun close() = reader.close()
        }
    }

    private fun InputStream.forEachBlock(action: (ByteArray, Int) -> Unit) {
        val buffer = ByteArray(BUFFER)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            action(buffer, count)
        }
    }
}

/**
 * Audio being captured during a call. It is encrypted as it arrives. If the key could not be loaded ([key] is
 * null) it is kept plain so the message is not lost, and is encrypted the next time the app starts.
 */
class MessageCapture(private val directory: File, private val name: String, private val key: SecretKey?) {
    private val temporary = File(directory, if (key != null) "$name.cap" else "$name.pcm")
    private val encrypted = key?.let { ChunkedEncryptedFile(it).newWriter(temporary) }
    private val plain = if (key == null) FileOutputStream(temporary) else null

    /** Bytes of raw audio written so far. */
    var length = 0L
        private set

    fun write(data: ByteArray, size: Int) {
        encrypted?.write(data, 0, size)
        plain?.write(data, 0, size)
        length += size
    }

    /**
     * Turns the capture into the finished message and returns its file. [header] builds the WAV header for a given
     * audio length. With nothing captured, one second of silence is saved instead.
     */
    fun save(silenceBytes: Int, header: (Long) -> ByteArray): File {
        val audioLength = if (length > 0) length else silenceBytes.toLong()
        return if (key == null) {
            plain?.close()
            File(directory, "$name.wav").also { wav ->
                wav.outputStream().use { out ->
                    out.write(header(audioLength))
                    if (length > 0) temporary.inputStream().use { it.copyTo(out) } else out.write(ByteArray(silenceBytes))
                }
                temporary.delete()
            }
        } else {
            encrypted?.finish()
            File(directory, "$name.${MessageFiles.EXTENSION}").also { message ->
                val writer = ChunkedEncryptedFile(key).newWriter(message)
                writer.write(header(audioLength))
                if (length > 0) MessageFiles.decrypt(key, temporary) { block, size -> writer.write(block, 0, size) }
                else writer.write(ByteArray(silenceBytes))
                writer.finish()
                temporary.delete()
            }
        }
    }

    /** Stops without keeping anything. */
    fun discard() {
        close()
        temporary.delete()
    }

    fun close() {
        encrypted?.close()
        runCatching { plain?.close() }
    }
}
