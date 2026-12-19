package com.personal.voicemail.data

import android.content.Context
import android.util.Log
import com.personal.voicemail.data.crypto.ContentKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.crypto.SecretKey

/**
 * Single source of truth for voicemail storage, combining Room persistence with audio file management and
 * immediate StateFlow updates. Caller names, numbers and transcripts are encrypted before they reach the database;
 * everything handed out by this class is already decrypted.
 */
class VoicemailRepository(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    companion object {
        private const val TAG = "VoicemailRepository"
        private const val MIGRATION_ATTEMPTS = 3
        private const val MIGRATION_RETRY_MS = 15_000L

        @Volatile
        private var INSTANCE: VoicemailRepository? = null

        fun getInstance(context: Context): VoicemailRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: VoicemailRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val repositoryScope = CoroutineScope(ioDispatcher)
    private val database = VoicemailDatabase.getInstance(context)
    private val dao = database.voicemailDao()
    private val writeLock = Mutex()

    private val _voicemails = MutableStateFlow<List<VoicemailEntity>>(emptyList())
    val voicemails: StateFlow<List<VoicemailEntity>> = _voicemails.asStateFlow()

    val allVoicemails: Flow<List<VoicemailEntity>> = dao.getAllVoicemails().map(::reveal)
    val unreadCount: Flow<Int> = dao.getUnreadCount()

    init {
        // Collect Room Flow into _voicemails StateFlow
        repositoryScope.launch {
            allVoicemails.collect { list ->
                _voicemails.value = list
            }
        }
        repositoryScope.launch { encryptStored() }
    }

    /** The keystore can refuse for a moment, for instance just after an update, so this tries a few times. */
    private suspend fun encryptStored() {
        repeat(MIGRATION_ATTEMPTS) { attempt ->
            if (attempt > 0) delay(MIGRATION_RETRY_MS)
            val key = key() ?: return@repeat
            val done = runCatching { StorageMigration(context, database, key, writeLock).run() }
                .onFailure { Log.e(TAG, "Could not finish encrypting stored messages; it will be retried", it) }
            if (done.isSuccess) return
        }
    }

    /** Null if the key cannot be loaded just now; new messages are then kept plain and encrypted at a later start. */
    private fun key(): SecretKey? = runCatching { ContentKey.get(context) }
        .onFailure { Log.e(TAG, "Message key unavailable", it) }
        .getOrNull()

    private fun reveal(rows: List<VoicemailEntity>): List<VoicemailEntity> {
        val key = key()
        return rows.map { it.revealed(key) }
    }

    /**
     * Reloads all voicemails from the database into memory.
     */
    fun reloadFromDisk() {
        repositoryScope.launch {
            try {
                _voicemails.value = reveal(dao.getAllVoicemailsSync())
                Log.d(TAG, "reloadFromDisk completed. Total items: ${_voicemails.value.size}")
            } catch (t: Throwable) {
                Log.e(TAG, "Error in reloadFromDisk", t)
            }
        }
    }

    suspend fun getVoicemailById(id: Long): VoicemailEntity? = withContext(ioDispatcher) {
        dao.getVoicemailById(id)?.revealed(key())
    }

    /**
     * Persists a newly completed voicemail to Room and immediately updates the StateFlow so the UI updates
     * instantly.
     */
    suspend fun addVoicemail(voicemail: VoicemailEntity): Long = withContext(ioDispatcher) {
        val key = key()
        val insertedId = writeLock.withLock { dao.insert(if (key != null) voicemail.sealed(key) else voicemail) }
        val entityWithId = voicemail.copy(id = insertedId)
        val currentList = _voicemails.value.toMutableList()
        currentList.removeAll { it.id == insertedId }
        currentList.add(0, entityWithId)
        _voicemails.value = currentList

        Log.i(TAG, "Voicemail added with ID: $insertedId")
        insertedId
    }

    suspend fun saveVoicemail(voicemail: VoicemailEntity): Long = addVoicemail(voicemail)

    suspend fun deleteVoicemail(voicemail: VoicemailEntity) = withContext(ioDispatcher) {
        writeLock.withLock {
            // The file may have been re-written (encrypted) since the caller read this message, so ask again.
            val stored = dao.getVoicemailById(voicemail.id)?.audioFilePath
            listOfNotNull(stored, voicemail.audioFilePath).distinct().filter { it.isNotBlank() }.map(::File)
                .filter { it.exists() }
                .forEach { Log.i(TAG, "Deleted associated audio file: ${it.delete()}") }
            dao.delete(voicemail)
        }
        val currentList = _voicemails.value.toMutableList()
        currentList.removeAll { it.id == voicemail.id }
        _voicemails.value = currentList
    }

    suspend fun deleteVoicemailById(id: Long) = withContext(ioDispatcher) {
        val item = getVoicemailById(id)
        if (item != null) {
            deleteVoicemail(item)
        } else {
            dao.deleteById(id)
            val currentList = _voicemails.value.toMutableList()
            currentList.removeAll { it.id == id }
            _voicemails.value = currentList
        }
    }

    suspend fun markAsRead(id: Long) = withContext(ioDispatcher) {
        dao.markAsRead(id)
        val currentList = _voicemails.value.map {
            if (it.id == id) it.copy(isRead = true) else it
        }
        _voicemails.value = currentList
    }

    suspend fun updateTranscript(id: Long, transcript: String) = withContext(ioDispatcher) {
        val key = key()
        writeLock.withLock { dao.updateTranscript(id, if (key != null) sealedTranscript(key, transcript) else transcript) }
        val currentList = _voicemails.value.map {
            if (it.id == id) it.copy(transcript = transcript) else it
        }
        _voicemails.value = currentList
    }
}
