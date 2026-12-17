package com.personal.voicemail.audio

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Collects 16 kHz mono PCM from a call and, when finished, saves it as a WAV file in
 * Music/Call recordings so it appears in the phone's Files and any music player.
 */
class CallRecorder(private val context: Context) {

    companion object {
        private const val TAG = "CallRecorder"
        private const val SAMPLE_RATE = 16000
        private const val MIN_BYTES = SAMPLE_RATE * 2 // ignore recordings shorter than 1 second
    }

    private val lock = Any()
    private var pcmFile: File? = null
    private var out: FileOutputStream? = null
    private var label: String = "call"
    private val bytesWritten = AtomicLong(0)

    fun start(label: String) {
        synchronized(lock) {
            discardLocked()
            this.label = label
            val f = File(context.cacheDir, "call_rec_${System.currentTimeMillis()}.pcm")
            pcmFile = f
            out = FileOutputStream(f)
            bytesWritten.set(0)
        }
    }

    fun write(chunk: ByteArray) {
        synchronized(lock) {
            val o = out ?: return
            runCatching {
                o.write(chunk)
                bytesWritten.addAndGet(chunk.size.toLong())
            }
        }
    }

    /** Stops collecting and saves the WAV. Returns its Uri, or null if it was too short or failed. */
    fun finish(): Uri? {
        val file: File
        val total: Long
        synchronized(lock) {
            runCatching { out?.close() }
            out = null
            file = pcmFile ?: return null
            pcmFile = null
            total = bytesWritten.get()
        }
        try {
            if (total < MIN_BYTES) {
                Log.i(TAG, "Recording too short ($total bytes); discarded")
                return null
            }
            // Pass 1: find the peak so quiet call audio can be lifted without clipping.
            var peak = 0
            FileInputStream(file).use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    val bb = ByteBuffer.wrap(buf, 0, n).order(ByteOrder.LITTLE_ENDIAN)
                    while (bb.remaining() >= 2) {
                        val a = kotlin.math.abs(bb.short.toInt())
                        if (a > peak) peak = a
                    }
                }
            }
            val gain = if (peak in 1..15999) (20000f / peak).coerceAtMost(4f) else 1f

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val safeLabel = label.replace(Regex("[^A-Za-z0-9+_-]"), "_").take(40)
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, "Call_${safeLabel}_$stamp.wav")
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Call recordings")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { os ->
                writeWavHeader(os, total)
                FileInputStream(file).use { input ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        if (gain != 1f) {
                            val bb = ByteBuffer.wrap(buf, 0, n).order(ByteOrder.LITTLE_ENDIAN)
                            var i = 0
                            while (i + 1 < n) {
                                val v = (bb.getShort(i) * gain).toInt().coerceIn(-32768, 32767)
                                bb.putShort(i, v.toShort())
                                i += 2
                            }
                        }
                        os.write(buf, 0, n)
                    }
                }
            }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            Log.i(TAG, "Saved call recording ($total bytes, gain=$gain, peak=$peak) -> $uri")
            return uri
        } catch (t: Throwable) {
            Log.e(TAG, "Failed saving call recording", t)
            return null
        } finally {
            file.delete()
        }
    }

    private fun discardLocked() {
        runCatching { out?.close() }
        out = null
        pcmFile?.delete()
        pcmFile = null
        bytesWritten.set(0)
    }

    private fun writeWavHeader(os: OutputStream, dataLen: Long) {
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()); h.putInt((36 + dataLen).toInt()); h.put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()); h.putInt(16); h.putShort(1); h.putShort(1)
        h.putInt(SAMPLE_RATE); h.putInt(SAMPLE_RATE * 2); h.putShort(2); h.putShort(16)
        h.put("data".toByteArray()); h.putInt(dataLen.toInt())
        os.write(h.array())
    }
}
