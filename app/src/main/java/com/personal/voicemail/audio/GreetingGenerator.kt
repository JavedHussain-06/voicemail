package com.personal.voicemail.audio

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Generates and manages peak-normalized (28,000 peak amplitude) 16kHz Mono WAV greetings.
 */
object GreetingGenerator {

    private const val TAG = "GreetingGenerator"
    private const val GREETING_DIR_NAME = "greetings"
    private const val GREETING_VERSION_MARKER = "greeting_v2_normalized.marker"
    const val DEFAULT_GREETING_FILE_NAME = "default_greeting.wav"
    const val CUSTOM_GREETING_FILE_NAME = "custom_greeting.wav"
    const val GREETING_SPOKEN_TEXT = "Hello, I cannot take your call right now. Please leave your message after the beep."

    const val SAMPLE_RATE_HZ = 16000
    const val CHANNELS = 1
    const val BITS_PER_SAMPLE = 16

    @Volatile
    private var isGeneratingTts = false

    /** A ready-made greeting voice shipped inside the app (16 kHz mono WAV, beep already included). */
    data class GreetingVoice(val id: String, val name: String, val detail: String, val assetName: String)

    val BUNDLED_VOICES: List<GreetingVoice> = listOf(
        GreetingVoice("jessica", "Jessica", "English - Female - Playful, bright, warm", "voices/jessica.wav"),
        GreetingVoice("lauren", "Lauren", "English - Female - Friendly, comforting, soft", "voices/lauren.wav"),
        GreetingVoice("hope", "Hope", "English - Female - Upbeat and clear", "voices/hope.wav"),
        GreetingVoice("roger", "Roger", "English - Male - Laid-back, casual, resonant", "voices/roger.wav"),
        GreetingVoice("jackjohn", "Jack John", "English - Male - Conversational and upbeat", "voices/jackjohn.wav"),
        GreetingVoice("adam", "Adam", "English - Male - Dark and tough", "voices/adam.wav"),
        GreetingVoice("irina_hi_namaste", "Irina", "Hindi - Female - Energetic (Namaste)", "voices/irina_hi_namaste.wav"),
        GreetingVoice("viraj_hi_namaste", "Viraj", "Hindi - Male - Rich and soft (Namaste)", "voices/viraj_hi_namaste.wav"),
        GreetingVoice("irina_hi", "Irina", "Hindi - Female - Energetic (Assalamu alaikum)", "voices/irina_hi.wav"),
        GreetingVoice("viraj_hi", "Viraj", "Hindi - Male - Rich and soft (Assalamu alaikum)", "voices/viraj_hi.wav")
    )

    const val DEFAULT_VOICE_ID = "jessica"
    private const val KEY_VOICE_ID = "greeting_voice_id"

    /** The bundled voice the user picked, "other" if the greeting came from somewhere else, null if never chosen. */
    fun getSelectedVoiceId(context: Context): String? =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_VOICE_ID, null)

    /**
     * Makes a bundled voice the default greeting. Picking a voice replaces any typed custom greeting,
     * so the choice takes effect immediately for the next caller.
     */
    @Synchronized
    fun installBundledVoice(context: Context, voiceId: String): Boolean {
        val voice = BUNDLED_VOICES.firstOrNull { it.id == voiceId } ?: return false
        val app = context.applicationContext
        return runCatching {
            val bytes = app.assets.open(voice.assetName).use { it.readBytes() }
            if (bytes.size < 64000) {
                false
            } else {
                val dir = File(app.filesDir, GREETING_DIR_NAME).apply { mkdirs() }
                val root = File(app.filesDir, DEFAULT_GREETING_FILE_NAME)
                root.writeBytes(bytes)
                File(dir, DEFAULT_GREETING_FILE_NAME).writeBytes(bytes)
                File(dir, GREETING_VERSION_MARKER).writeText("v2_normalized")
                File(dir, CUSTOM_GREETING_FILE_NAME).delete()
                setSavedCustomGreetingText(app, null)
                stageToTmpIfPossible(root)
                app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString(KEY_VOICE_ID, voiceId)
                    .putString(KEY_DEFAULT_SOURCE, SOURCE_ELEVEN)
                    .apply()
                true
            }
        }.getOrDefault(false)
    }

    /** First run: use Jessica unless the user has already chosen something. */
    fun ensureDefaultVoice(context: Context) {
        if (getSelectedVoiceId(context) == null) installBundledVoice(context, DEFAULT_VOICE_ID)
    }

    @Synchronized
    fun getActiveGreetingFile(context: Context): File {
        val rootGreeting = File(context.filesDir, DEFAULT_GREETING_FILE_NAME)
        val dir = File(context.filesDir, GREETING_DIR_NAME).apply { mkdirs() }
        val versionMarker = File(dir, GREETING_VERSION_MARKER)
        val customGreeting = File(dir, CUSTOM_GREETING_FILE_NAME)

        if (customGreeting.exists() && customGreeting.length() > 44) {
            stageToTmpIfPossible(customGreeting)
            return customGreeting
        }

        val dirGreeting = File(dir, DEFAULT_GREETING_FILE_NAME)

        if (!versionMarker.exists()) {
            runCatching { rootGreeting.delete() }
            runCatching { dirGreeting.delete() }
        }

        if (rootGreeting.exists() && rootGreeting.length() >= 64000 && versionMarker.exists()) {
            if (!dirGreeting.exists() || dirGreeting.length() != rootGreeting.length()) {
                runCatching { rootGreeting.copyTo(dirGreeting, overwrite = true) }
            }
            stageToTmpIfPossible(rootGreeting)
            return rootGreeting
        }

        if (dirGreeting.exists() && dirGreeting.length() >= 64000 && versionMarker.exists()) {
            runCatching { dirGreeting.copyTo(rootGreeting, overwrite = true) }
            stageToTmpIfPossible(rootGreeting)
            return rootGreeting
        }

        if (installBundledVoice(context, getSelectedVoiceId(context)?.takeIf { id -> BUNDLED_VOICES.any { it.id == id } } ?: DEFAULT_VOICE_ID)) {
            return rootGreeting
        }

        generateImmediateFallbackGreeting(rootGreeting)
        runCatching { rootGreeting.copyTo(dirGreeting, overwrite = true) }
        stageToTmpIfPossible(rootGreeting)
        generateVoiceGreetingTts(context)

        return rootGreeting
    }

    fun stageToTmpIfPossible(sourceFile: File) {
        try {
            val tmpFile = File("/data/local/tmp/voicemail_greeting.wav")
            sourceFile.copyTo(tmpFile, overwrite = true)
            tmpFile.setReadable(true, false)
        } catch (t: Throwable) {}
    }

    private const val PREFS_NAME = "greeting_prefs"
    private const val KEY_CUSTOM_TEXT = "custom_greeting_text"
    private const val KEY_ELEVEN_API = "elevenlabs_api_key"
    private const val KEY_ELEVEN_VOICE = "elevenlabs_voice_id"
    private const val KEY_DEFAULT_SOURCE = "default_greeting_source"
    private const val SOURCE_ELEVEN = "elevenlabs"
    private const val SOURCE_DEVICE = "device"

    /** Rachel, a calm, clear American English voice from ElevenLabs' stock voices. Any voice ID can be used. */
    const val DEFAULT_ELEVEN_VOICE_ID = "21m00Tcm4TlvDq8ikWAM"
    private const val ELEVEN_MODEL_ID = "eleven_multilingual_v2"

    /** Set when the last cloud-voice attempt failed (and the phone's own voice was used instead). */
    @Volatile
    var lastCloudError: String? = null

    fun getElevenKey(context: Context): String? =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_ELEVEN_API, null)?.takeIf { it.isNotBlank() }

    fun getElevenVoiceId(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_ELEVEN_VOICE, null)?.takeIf { it.isNotBlank() }
            ?: DEFAULT_ELEVEN_VOICE_ID

    fun setElevenSettings(context: Context, apiKey: String?, voiceId: String?) {
        val e = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        e.putString(KEY_ELEVEN_API, apiKey?.trim()?.takeIf { it.isNotEmpty() })
        e.putString(KEY_ELEVEN_VOICE, voiceId?.trim()?.takeIf { it.isNotEmpty() })
        if (apiKey.isNullOrBlank()) e.putString(KEY_DEFAULT_SOURCE, SOURCE_DEVICE)
        e.apply()
    }

    /**
     * Installs a greeting made elsewhere (for example downloaded from ElevenLabs) from a WAV file of any sample rate:
     * it is resampled to 16 kHz, volume-levelled, and the beep is added. Returns true when installed.
     */
    fun importGreetingWav(context: Context, wav: File, asDefault: Boolean = true): Boolean {
        val appContext = context.applicationContext
        val ok = runCatching { processTtsWavTo16kWithBeep(wav, appContext, isCustom = !asDefault) }.getOrDefault(false)
        if (ok) {
            if (asDefault) setDefaultSource(appContext, SOURCE_ELEVEN) else setSavedCustomGreetingText(appContext, "Imported voice greeting")
        }
        return ok
    }

    private fun getDefaultSource(context: Context): String? =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_DEFAULT_SOURCE, null)

    private fun setDefaultSource(context: Context, source: String) {
        // A greeting made another way (cloud voice, phone voice, imported file) is no longer a bundled voice.
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_DEFAULT_SOURCE, source)
            .putString(KEY_VOICE_ID, "other")
            .apply()
    }

    /**
     * Renders the text with ElevenLabs once (raw 16 kHz mono PCM) and wraps it in a WAV file.
     * Nothing here runs during calls: it only runs when the user asks for a new greeting.
     */
    private fun synthesizeWithElevenLabs(context: Context, text: String, outWav: File): Boolean {
        val key = getElevenKey(context) ?: return false
        val voice = getElevenVoiceId(context)
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("https://api.elevenlabs.io/v1/text-to-speech/" + voice + "?output_format=pcm_16000").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 60000
                doOutput = true
                setRequestProperty("xi-api-key", key)
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "audio/pcm")
            }
            val body = JSONObject()
                .put("text", text)
                .put("model_id", ELEVEN_MODEL_ID)
                .put("voice_settings", JSONObject().put("stability", 0.55).put("similarity_boost", 0.75).put("style", 0.0))
                .toString()
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code != 200) {
                val err = runCatching { conn.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
                lastCloudError = when (code) {
                    401 -> "ElevenLabs rejected the API key (401)"
                    404 -> "ElevenLabs voice ID not found (404)"
                    422 -> "ElevenLabs rejected the request (422)"
                    429 -> "ElevenLabs limit reached (429)"
                    else -> "ElevenLabs error $code"
                }
                Log.w(TAG, "ElevenLabs failed: HTTP $code ${err.take(300)}")
                return false
            }
            val pcm = conn.inputStream.use { it.readBytes() }
            if (pcm.size < SAMPLE_RATE_HZ) { // under half a second of audio
                lastCloudError = "ElevenLabs returned no audio"
                return false
            }
            FileOutputStream(outWav).use { os ->
                writeWavHeader(os, pcm.size.toLong(), SAMPLE_RATE_HZ, 1, 16)
                os.write(pcm)
            }
            return true
        } catch (t: Throwable) {
            lastCloudError = "Couldn't reach ElevenLabs (" + (t.message ?: t.javaClass.simpleName) + ")"
            Log.w(TAG, "ElevenLabs request failed", t)
            return false
        } finally {
            conn?.disconnect()
        }
    }

    fun getSavedCustomGreetingText(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_TEXT, null)
    }

    fun setSavedCustomGreetingText(context: Context, text: String?) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_TEXT, text)
            .apply()
    }

    fun isUsingCustomGreeting(context: Context): Boolean {
        val dir = File(context.filesDir, GREETING_DIR_NAME)
        val customGreeting = File(dir, CUSTOM_GREETING_FILE_NAME)
        return customGreeting.exists() && customGreeting.length() > 44
    }

    fun resetToDefaultGreeting(context: Context): Boolean {
        val dir = File(context.filesDir, GREETING_DIR_NAME)
        val customGreeting = File(dir, CUSTOM_GREETING_FILE_NAME)
        setSavedCustomGreetingText(context, null)
        val deleted = if (customGreeting.exists()) customGreeting.delete() else true
        getActiveGreetingFile(context)
        return deleted
    }

    fun getGreetingAssetFileDescriptor(context: Context): AssetFileDescriptor {
        val file = getActiveGreetingFile(context)
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, file.length())
    }

    fun generateVoiceGreetingTts(
        context: Context,
        customText: String? = null,
        allowCloud: Boolean = false,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        val isCustom = !customText.isNullOrBlank()

        // App start-up regenerates the default greeting with the phone's voice. Don't overwrite a natural-voice one.
        if (!isCustom && !allowCloud && getDefaultSource(appContext) == SOURCE_ELEVEN) {
            val existing = File(appContext.filesDir, DEFAULT_GREETING_FILE_NAME)
            if (existing.exists() && existing.length() >= 64000) {
                onComplete?.invoke(true)
                return
            }
        }

        if (isGeneratingTts) {
            onComplete?.invoke(false)
            return
        }
        isGeneratingTts = true

        val textToSynthesize = if (isCustom) customText!!.trim() else GREETING_SPOKEN_TEXT
        lastCloudError = null

        if (allowCloud && getElevenKey(appContext) != null) {
            Thread({
                val tmp = File(appContext.cacheDir, "temp_eleven_greeting.wav")
                val ok = runCatching {
                    synthesizeWithElevenLabs(appContext, textToSynthesize, tmp) &&
                        processTtsWavTo16kWithBeep(tmp, appContext, isCustom = isCustom)
                }.getOrDefault(false)
                tmp.delete()
                isGeneratingTts = false
                if (ok) {
                    if (isCustom) setSavedCustomGreetingText(appContext, textToSynthesize) else setDefaultSource(appContext, SOURCE_ELEVEN)
                    Handler(Looper.getMainLooper()).post { onComplete?.invoke(true) }
                } else {
                    // Fall back to the phone's own voice so a greeting always exists; lastCloudError says why.
                    val reason = lastCloudError
                    Handler(Looper.getMainLooper()).post {
                        generateVoiceGreetingTts(appContext, customText, allowCloud = false, onComplete = onComplete)
                        lastCloudError = reason
                    }
                }
            }, "ElevenLabsGreeting").start()
            return
        }

        val mainHandler = Handler(Looper.getMainLooper())

        mainHandler.post {
            var tts: TextToSpeech? = null
            tts = TextToSpeech(appContext) { status ->
                if (status != TextToSpeech.SUCCESS) {
                    isGeneratingTts = false
                    tts?.shutdown()
                    onComplete?.invoke(false)
                    return@TextToSpeech
                }

                tts?.let { engine ->
                    try {
                        engine.language = Locale.US
                        val tempTtsFile = File(appContext.cacheDir, "temp_tts_greeting.wav")
                        if (tempTtsFile.exists()) tempTtsFile.delete()

                        val utteranceId = "voicemail_greeting_tts"
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(id: String?) {}
                            override fun onDone(id: String?) {
                                try {
                                    val success = processTtsWavTo16kWithBeep(tempTtsFile, appContext, isCustom = isCustom)
                                    if (success && isCustom) {
                                        setSavedCustomGreetingText(appContext, textToSynthesize)
                                    } else if (success) {
                                        setDefaultSource(appContext, SOURCE_DEVICE)
                                    }
                                    isGeneratingTts = false
                                    engine.shutdown()
                                    onComplete?.invoke(success)
                                } catch (t: Throwable) {
                                    isGeneratingTts = false
                                    engine.shutdown()
                                    onComplete?.invoke(false)
                                } finally {
                                    tempTtsFile.delete()
                                }
                            }
                            @Deprecated("Deprecated in Java")
                            override fun onError(id: String?) {
                                isGeneratingTts = false
                                engine.shutdown()
                                onComplete?.invoke(false)
                            }
                            override fun onError(id: String?, errorCode: Int) {
                                isGeneratingTts = false
                                engine.shutdown()
                                onComplete?.invoke(false)
                            }
                        })

                        val params = Bundle().apply {
                            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
                            putFloat(TextToSpeech.Engine.KEY_PARAM_PAN, 0.0f)
                        }

                        engine.synthesizeToFile(textToSynthesize, params, tempTtsFile, utteranceId)
                    } catch (t: Throwable) {
                        isGeneratingTts = false
                        engine.shutdown()
                        onComplete?.invoke(false)
                    }
                }
            }
        }
    }

    private fun processTtsWavTo16kWithBeep(sourceWav: File, context: Context, isCustom: Boolean = false): Boolean {
        if (!sourceWav.exists() || sourceWav.length() < 44) return false
        val fileBytes = sourceWav.readBytes()
        if (fileBytes.size < 44) return false

        var dataOffset = 44
        var dataLen = fileBytes.size - 44
        var sourceSampleRate = 22050
        var sourceChannels = 1
        var bitsPerSample = 16

        var offset = 12
        while (offset < fileBytes.size - 8) {
            val chunkId = String(fileBytes, offset, 4)
            val chunkSize = ByteBuffer.wrap(fileBytes, offset + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (chunkId == "fmt ") {
                sourceChannels = ByteBuffer.wrap(fileBytes, offset + 10, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
                sourceSampleRate = ByteBuffer.wrap(fileBytes, offset + 12, 4).order(ByteOrder.LITTLE_ENDIAN).int
                bitsPerSample = ByteBuffer.wrap(fileBytes, offset + 22, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
            } else if (chunkId == "data") {
                dataOffset = offset + 8
                dataLen = chunkSize
                break
            }
            offset += 8 + chunkSize
        }

        if (sourceSampleRate <= 0) sourceSampleRate = 22050
        if (sourceChannels <= 0) sourceChannels = 1
        if (bitsPerSample <= 0) bitsPerSample = 16

        val bytesPerSample = bitsPerSample / 8
        val frameSize = bytesPerSample * sourceChannels
        val totalFrames = dataLen / frameSize

        val sourcePcm = ShortArray(totalFrames)
        var byteIdx = dataOffset
        for (i in 0 until totalFrames) {
            if (byteIdx + frameSize > fileBytes.size) break
            var monoSample = 0
            for (ch in 0 until sourceChannels) {
                val s = (fileBytes[byteIdx + ch * 2].toInt() and 0xFF or (fileBytes[byteIdx + ch * 2 + 1].toInt() shl 8)).toShort()
                monoSample += s
            }
            sourcePcm[i] = (monoSample / sourceChannels).toShort()
            byteIdx += frameSize
        }

        val resampledCount = ((sourcePcm.size.toLong() * SAMPLE_RATE_HZ) / sourceSampleRate).toInt()
        val resampledPcm = ShortArray(resampledCount)
        val ratio = sourceSampleRate.toDouble() / SAMPLE_RATE_HZ.toDouble()

        var rawSpeechPeak = 1
        for (i in 0 until resampledCount) {
            val srcPos = i * ratio
            val srcIdx = srcPos.toInt()
            val frac = srcPos - srcIdx
            val s0 = if (srcIdx < sourcePcm.size) sourcePcm[srcIdx] else 0
            val s1 = if (srcIdx + 1 < sourcePcm.size) sourcePcm[srcIdx + 1] else s0
            val interpolated = (s0 * (1.0 - frac) + s1 * frac).toInt().coerceIn(-32768, 32767)
            if (abs(interpolated) > rawSpeechPeak) rawSpeechPeak = abs(interpolated)
            resampledPcm[i] = interpolated.toShort()
        }

        val normGain = (28000.0 / rawSpeechPeak.toDouble()).coerceIn(1.0, 8.0)
        for (i in 0 until resampledCount) {
            val boosted = (resampledPcm[i].toInt() * normGain).toInt().coerceIn(-32768, 32767)
            resampledPcm[i] = boosted.toShort()
        }

        val leadInSamples = ShortArray((SAMPLE_RATE_HZ * 0.200).toInt())
        val beepDurationMs = 500
        val beepSampleCount = (SAMPLE_RATE_HZ * beepDurationMs) / 1000
        val beepSamples = ShortArray(beepSampleCount)
        val beepAmp = 26000.0

        for (i in 0 until beepSampleCount) {
            val attack = if (i < 160) (i / 160.0) else 1.0
            val release = if (i > beepSampleCount - 160) ((beepSampleCount - i) / 160.0) else 1.0
            val angle = 2.0 * PI * i * 800.0 / SAMPLE_RATE_HZ
            val s = (sin(angle) * beepAmp * attack * release).toInt().coerceIn(-32768, 32767)
            beepSamples[i] = s.toShort()
        }

        val pauseSamples = ShortArray((SAMPLE_RATE_HZ * 0.120).toInt())
        val tailSamples = ShortArray((SAMPLE_RATE_HZ * 0.150).toInt())

        val totalFinalSamples = leadInSamples.size + resampledPcm.size + pauseSamples.size + beepSamples.size + tailSamples.size
        val finalPcmBytes = ByteArray(totalFinalSamples * 2)
        val buf = ByteBuffer.wrap(finalPcmBytes).order(ByteOrder.LITTLE_ENDIAN)

        for (s in leadInSamples) buf.putShort(0)
        for (s in resampledPcm) buf.putShort(s)
        for (s in pauseSamples) buf.putShort(0)
        for (s in beepSamples) buf.putShort(s)
        for (s in tailSamples) buf.putShort(0)

        val dir = File(context.filesDir, GREETING_DIR_NAME).apply { mkdirs() }
        val targetFile = if (isCustom) {
            File(dir, CUSTOM_GREETING_FILE_NAME)
        } else {
            File(context.filesDir, DEFAULT_GREETING_FILE_NAME)
        }
        val dirGreeting = File(dir, DEFAULT_GREETING_FILE_NAME)
        val versionMarker = File(dir, GREETING_VERSION_MARKER)

        FileOutputStream(targetFile).use { fos ->
            writeWavHeader(fos, finalPcmBytes.size.toLong(), SAMPLE_RATE_HZ, CHANNELS, BITS_PER_SAMPLE)
            fos.write(finalPcmBytes)
            fos.flush()
        }

        if (!isCustom) {
            runCatching { targetFile.copyTo(dirGreeting, overwrite = true) }
            runCatching { versionMarker.writeText("v2_normalized") }
        }
        stageToTmpIfPossible(targetFile)
        return targetFile.length() > 32000
    }

    fun generateImmediateFallbackGreeting(outputFile: File) {
        val pcmData = ArrayList<Short>()
        appendSilence(pcmData, 200)
        appendChimeNote(pcmData, 523.25, 180, 0.80)
        appendChimeNote(pcmData, 659.25, 180, 0.80)
        appendChimeNote(pcmData, 783.99, 220, 0.85)
        appendChimeNote(pcmData, 1046.50, 380, 0.85)
        appendSilence(pcmData, 250)
        appendSineTone(pcmData, 800.0, 450, 0.80)
        appendSilence(pcmData, 150)

        val pcmBytes = ByteArray(pcmData.size * 2)
        val byteBuffer = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in pcmData) byteBuffer.putShort(sample)

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { fos ->
            writeWavHeader(fos, pcmBytes.size.toLong(), SAMPLE_RATE_HZ, CHANNELS, BITS_PER_SAMPLE)
            fos.write(pcmBytes)
            fos.flush()
        }
    }

    private fun appendSilence(buffer: ArrayList<Short>, durationMs: Int) {
        val count = (SAMPLE_RATE_HZ * (durationMs / 1000.0)).toInt()
        for (i in 0 until count) buffer.add(0)
    }

    private fun appendSineTone(buffer: ArrayList<Short>, frequencyHz: Double, durationMs: Int, amplitude: Double) {
        val totalSamples = (SAMPLE_RATE_HZ * (durationMs / 1000.0)).toInt()
        val maxAmp = 32767.0 * amplitude
        for (i in 0 until totalSamples) {
            val angle = 2.0 * PI * i * frequencyHz / SAMPLE_RATE_HZ
            buffer.add((sin(angle) * maxAmp).toInt().coerceIn(-32768, 32767).toShort())
        }
    }

    private fun appendChimeNote(buffer: ArrayList<Short>, frequencyHz: Double, durationMs: Int, peakAmplitude: Double) {
        val totalSamples = (SAMPLE_RATE_HZ * (durationMs / 1000.0)).toInt()
        val maxAmp = 32767.0 * peakAmplitude
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE_HZ
            val decay = kotlin.math.exp(-3.5 * (i.toDouble() / totalSamples))
            buffer.add((sin(2.0 * PI * frequencyHz * t) * maxAmp * decay).toInt().coerceIn(-32768, 32767).toShort())
        }
    }

    fun writeWavHeader(out: OutputStream, totalAudioLen: Long, sampleRate: Int, channels: Int, bitsPerSample: Int) {
        val totalDataLen = totalAudioLen + 36
        val byteRate = (sampleRate * channels * bitsPerSample / 8).toLong()
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val header = ByteArray(44)
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)

        buffer.put('R'.code.toByte()); buffer.put('I'.code.toByte()); buffer.put('F'.code.toByte()); buffer.put('F'.code.toByte())
        buffer.putInt(totalDataLen.toInt())
        buffer.put('W'.code.toByte()); buffer.put('A'.code.toByte()); buffer.put('V'.code.toByte()); buffer.put('E'.code.toByte())
        buffer.put('f'.code.toByte()); buffer.put('m'.code.toByte()); buffer.put('t'.code.toByte()); buffer.put(' '.code.toByte())
        buffer.putInt(16); buffer.putShort(1); buffer.putShort(channels.toShort()); buffer.putInt(sampleRate)
        buffer.putInt(byteRate.toInt()); buffer.putShort(blockAlign); buffer.putShort(bitsPerSample.toShort())
        buffer.put('d'.code.toByte()); buffer.put('a'.code.toByte()); buffer.put('t'.code.toByte()); buffer.put('a'.code.toByte())
        buffer.putInt(totalAudioLen.toInt())
        out.write(header, 0, 44)
    }
}
