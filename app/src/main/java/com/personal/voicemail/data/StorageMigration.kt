package com.personal.voicemail.data

import android.content.Context
import android.util.Log
import com.personal.voicemail.contacts.ContactTrash
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.SecretKey

/**
 * Encrypts whatever is still stored in plain text: messages saved by earlier versions, and any saved while the key
 * could not be loaded. It runs at every start. An original is removed only after its encrypted copy has been read
 * back, so a failure leaves the message as it was, to be retried next time.
 */
internal class StorageMigration(
    private val context: Context,
    private val database: VoicemailDatabase,
    private val key: SecretKey,
    private val writeLock: Mutex
) {
    private val dao = database.voicemailDao()
    private val recordings = File(context.filesDir, "recordings")

    suspend fun run() {
        writeLock.withLock {
            restoreFromOldCopies()
            dao.getAllVoicemailsSync().forEach { row ->
                runCatching { protect(row) }.onFailure { Log.e(TAG, "Could not encrypt message ${row.id}", it) }
            }
            OLD_COPIES.map { File(context.filesDir, it) }.filter { it.exists() }.forEach { it.delete() }
        }
        encryptStrayAudio()
        runCatching { ContactTrash.protect(context) }.onFailure { Log.e(TAG, "Could not encrypt Recently Deleted", it) }
        scrubDatabase()
    }

    private suspend fun protect(row: VoicemailEntity) {
        val old = File(row.audioFilePath)
        var path = row.audioFilePath
        if (path.isNotBlank() && !MessageFiles.isEncrypted(path) && old.isFile) {
            val message = File(recordings, "voicemail_${stamp(row.timestamp)}_${row.id}.${MessageFiles.EXTENSION}")
            if (MessageFiles.encrypt(key, old, message)) path = message.absolutePath
        }
        val sealed = row.sealed(key).copy(audioFilePath = path)
        // Text that is already encrypted comes back unchanged, so an up-to-date row is left alone.
        if (sealed == row) return
        dao.update(sealed)
        if (path != row.audioFilePath) old.delete()
    }

    /** Audio that no message points to, such as a capture cut short: it is kept, but no longer as plain sound. */
    private suspend fun encryptStrayAudio() {
        val used = dao.getAllVoicemailsSync().map { File(it.audioFilePath).name }.toSet()
        recordings.listFiles().orEmpty()
            .filter { (it.extension == "wav" || it.extension == "pcm") && it.name !in used }
            .filter { System.currentTimeMillis() - it.lastModified() > STILL_BEING_WRITTEN_MS }
            .forEachIndexed { i, stray ->
                runCatching {
                    val copy = File(recordings, "stray_${stamp(stray.lastModified())}_${i}_${stray.extension}.${MessageFiles.EXTENSION}")
                    if (MessageFiles.encrypt(key, stray, copy)) stray.delete()
                }.onFailure { Log.e(TAG, "Could not encrypt a leftover recording", it) }
            }
    }

    /** Earlier versions mirrored the database into JSON files; use one only if the database itself is empty. */
    private suspend fun restoreFromOldCopies() {
        if (dao.getAllVoicemailsSync().isNotEmpty()) return
        val copy = OLD_COPIES.map { File(context.filesDir, it) }.firstOrNull { it.length() > 2 } ?: return
        val array = JSONArray(copy.readText())
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            dao.insert(
                VoicemailEntity(
                    id = o.optLong("id", 0L),
                    callerName = o.optString("callerName").takeIf { it.isNotBlank() },
                    phoneNumber = o.optString("phoneNumber"),
                    simSlotIndex = o.optInt("simSlotIndex", 0),
                    simDisplayName = o.optString("simDisplayName", "SIM 1"),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    durationSeconds = o.optInt("durationSeconds", 0),
                    transcript = o.optString("transcript", ""),
                    audioFilePath = o.optString("audioFilePath", ""),
                    isRead = o.optBoolean("isRead", false),
                    isPickedUp = o.optBoolean("isPickedUp", false)
                )
            )
        }
    }

    /** Rewrites the database file so the replaced plain text does not linger in its unused pages or journal. */
    private fun scrubDatabase() {
        runCatching {
            val db = database.openHelper.writableDatabase
            db.execSQL("VACUUM")
            db.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        }.onFailure { Log.w(TAG, "Database not compacted this time: ${it.message}") }
    }

    private fun stamp(time: Long) = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(time))

    private companion object {
        const val TAG = "StorageMigration"
        const val STILL_BEING_WRITTEN_MS = 2 * 60 * 1000L
        val OLD_COPIES = listOf("voicemails.json", "voicemail_backup.json")
    }
}
