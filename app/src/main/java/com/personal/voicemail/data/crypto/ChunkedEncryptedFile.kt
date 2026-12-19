package com.personal.voicemail.data.crypto

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import javax.crypto.SecretKey

/**
 * An encrypted file that can be written as audio arrives and read from any position, which playback needs.
 * The data is sealed in 64 KB chunks. Each chunk is tied to the file's name and its place in the file, and a
 * sealed header fixes the total length, so chunks cannot be altered, swapped or cut off unnoticed.
 *
 * Taken from the owner's earlier `voicemail` project.
 */
class ChunkedEncryptedFile(private val key: SecretKey) {

    fun newWriter(destination: File): Writer = Writer(destination)

    fun openReader(source: File): Reader = Reader(source)

    inner class Writer internal constructor(destination: File) : Closeable {
        private val id = destination.name
        private val file = RandomAccessFile(destination, "rw")
        private val pending = ByteArray(CHUNK_SIZE)
        private var pendingSize = 0
        private var chunkIndex = 0
        private var totalLength = 0L
        private var open = true

        init {
            file.setLength(0)
            writeHeader(finished = false)
        }

        @Synchronized
        fun write(data: ByteArray, offset: Int = 0, length: Int = data.size) {
            check(open) { "Writer is closed" }
            var from = offset
            var left = length
            while (left > 0) {
                val count = minOf(left, CHUNK_SIZE - pendingSize)
                data.copyInto(pending, pendingSize, from, from + count)
                pendingSize += count
                from += count
                left -= count
                if (pendingSize == CHUNK_SIZE) flushChunk()
            }
        }

        /** Seals the last chunk and the header. A file without this cannot be told apart from a cut-off one. */
        @Synchronized
        fun finish() {
            check(open) { "Writer is closed" }
            if (pendingSize > 0) flushChunk()
            writeHeader(finished = true)
            file.fd.sync()
            close()
        }

        @Synchronized
        override fun close() {
            if (!open) return
            open = false
            file.close()
        }

        private fun flushChunk() {
            val sealed = Gcm.seal(key, chunkAad(id, chunkIndex, pendingSize), pending, pendingSize)
            file.seek(DATA_OFFSET + chunkIndex.toLong() * STORED_CHUNK)
            file.write(sealed.iv)
            file.write(sealed.ciphertext)
            totalLength += pendingSize
            chunkIndex++
            pending.fill(0)
            pendingSize = 0
            writeHeader(finished = false)
        }

        private fun writeHeader(finished: Boolean) {
            val header = ByteBuffer.allocate(HEADER_BYTES)
                .put(MAGIC).put(if (finished) FINISHED else IN_PROGRESS).putInt(CHUNK_SIZE).putLong(totalLength).array()
            file.seek(0)
            file.write(header)
            if (finished) {
                val seal = Gcm.seal(key, headerAad(id, header), ByteArray(0))
                file.write(seal.iv)
                file.write(seal.ciphertext)
            } else {
                file.write(ByteArray(Gcm.IV_BYTES + Gcm.TAG_BYTES))
            }
        }
    }

    inner class Reader internal constructor(source: File) : Closeable {
        private val id = source.name
        private val file = RandomAccessFile(source, "r")
        val length: Long
        private var cachedIndex = -1
        private var cached = ByteArray(0)

        init {
            try {
                val header = ByteArray(HEADER_BYTES).also(file::readFully)
                val fields = ByteBuffer.wrap(header)
                val magic = ByteArray(MAGIC.size).also { fields.get(it) }
                if (!magic.contentEquals(MAGIC)) throw IOException("Not an encrypted message file")
                val finished = fields.get() == FINISHED
                if (fields.int != CHUNK_SIZE) throw IOException("Unsupported chunk size")
                length = fields.long
                val iv = ByteArray(Gcm.IV_BYTES).also(file::readFully)
                val tag = ByteArray(Gcm.TAG_BYTES).also(file::readFully)
                if (!finished) throw IOException("The message file was never completed")
                Gcm.open(key, iv, headerAad(id, header), tag)
            } catch (t: Throwable) {
                file.close()
                throw t
            }
        }

        /** Reads up to [count] bytes from [position]; returns how many, or -1 at the end. */
        @Synchronized
        fun read(position: Long, destination: ByteArray, offset: Int = 0, count: Int = destination.size): Int {
            if (position >= length || count == 0) return -1
            val available = minOf(count.toLong(), length - position).toInt()
            var from = position
            var to = offset
            var left = available
            while (left > 0) {
                load((from / CHUNK_SIZE).toInt())
                val inChunk = (from % CHUNK_SIZE).toInt()
                val step = minOf(left, cached.size - inChunk)
                cached.copyInto(destination, to, inChunk, inChunk + step)
                from += step
                to += step
                left -= step
            }
            return available
        }

        @Synchronized
        override fun close() {
            cached.fill(0)
            cachedIndex = -1
            file.close()
        }

        private fun load(index: Int) {
            if (index == cachedIndex) return
            val size = minOf(CHUNK_SIZE.toLong(), length - index.toLong() * CHUNK_SIZE).toInt()
            val iv = ByteArray(Gcm.IV_BYTES)
            val sealed = ByteArray(size + Gcm.TAG_BYTES)
            file.seek(DATA_OFFSET + index.toLong() * STORED_CHUNK)
            file.readFully(iv)
            file.readFully(sealed)
            cached = Gcm.open(key, iv, chunkAad(id, index, size), sealed)
            cachedIndex = index
        }
    }

    companion object {
        const val CHUNK_SIZE = 64 * 1024
        private const val HEADER_BYTES = 17
        private const val DATA_OFFSET = 45L
        private const val STORED_CHUNK = CHUNK_SIZE + Gcm.IV_BYTES + Gcm.TAG_BYTES
        private const val IN_PROGRESS: Byte = 0
        private const val FINISHED: Byte = 1
        private val MAGIC = "VMG2".toByteArray()

        private fun chunkAad(id: String, index: Int, size: Int): ByteArray {
            val name = id.toByteArray()
            return ByteBuffer.allocate(name.size + 8).put(name).putInt(index).putInt(size).array()
        }

        private fun headerAad(id: String, header: ByteArray): ByteArray = id.toByteArray() + header
    }
}
