package com.personal.voicemail.ui.screens

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.provider.ContactsContract
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.voicemail.ui.theme.AccentBlue
import com.personal.voicemail.ui.theme.CallEndRed
import com.personal.voicemail.ui.theme.DarkBackground
import com.personal.voicemail.ui.theme.TextPrimary
import com.personal.voicemail.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One saved call recording (a WAV file in Music/Call recordings). */
data class CallRecording(
    val id: Long,
    val uri: Uri,
    val title: String,
    val subtitle: String,
    val dateMillis: Long,
    val durationMs: Long,
    val sizeBytes: Long
)

private const val RECORDINGS_FOLDER = "Call recordings"

/** Reads the recordings this app saved, newest first. */
internal fun loadCallRecordings(context: Context): List<CallRecording> {
    val result = ArrayList<CallRecording>()
    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.DISPLAY_NAME,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.SIZE,
        MediaStore.Audio.Media.DATE_ADDED
    )
    val selection = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
    val args = arrayOf("%$RECORDINGS_FOLDER%")
    val nameCache = HashMap<String, String?>()
    runCatching {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, args,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val displayName = c.getString(1) ?: continue
                if (!displayName.startsWith("Call_")) continue
                var duration = c.getLong(2)
                val size = c.getLong(3)
                val added = c.getLong(4) * 1000L
                if (duration <= 0L && size > 44) duration = (size - 44) / 32L // 16 kHz, 16-bit, mono

                // Call_<number or name>_<yyyyMMdd_HHmmss>.wav
                val core = displayName.removePrefix("Call_").removeSuffix(".wav")
                val stampPart = core.takeLast(15)
                val label = core.dropLast(16).ifBlank { "Unknown" }
                val date = runCatching {
                    SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).parse(stampPart)?.time
                }.getOrNull() ?: added

                val isNumber = label.any { it.isDigit() } && label.all { it.isDigit() || it == '+' }
                val contactName = if (isNumber) nameCache.getOrPut(label) { lookupContactName(context, label) } else null
                val title = contactName ?: label.replace('_', ' ')
                val subtitle = if (contactName != null) label else ""
                result.add(
                    CallRecording(
                        id = id,
                        uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id),
                        title = title, subtitle = subtitle, dateMillis = date,
                        durationMs = duration, sizeBytes = size
                    )
                )
            }
        }
    }
    return result.sortedByDescending { it.dateMillis }
}

private fun lookupContactName(context: Context, number: String): String? = runCatching {
    val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
    context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
}.getOrNull()

private fun formatDuration(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

private fun formatSize(bytes: Long): String =
    if (bytes >= 1024 * 1024) "%.1f MB".format(bytes / 1048576.0) else "${(bytes / 1024).coerceAtLeast(1)} KB"

@Composable
fun RecordingsTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var recordings by remember { mutableStateOf<List<CallRecording>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }

    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingId by remember { mutableStateOf<Long?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var confirmDelete by remember { mutableStateOf<CallRecording?>(null) }

    fun stopPlayback() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        playingId = null
        progress = 0f
    }

    LaunchedEffect(refresh) {
        recordings = withContext(Dispatchers.IO) { loadCallRecordings(context) }
        loaded = true
    }

    // Move the progress bar while a recording plays.
    LaunchedEffect(playingId) {
        while (playingId != null) {
            val p = player
            progress = if (p != null && p.duration > 0) (p.currentPosition.toFloat() / p.duration).coerceIn(0f, 1f) else 0f
            delay(200)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.stop() }
            runCatching { player?.release() }
            player = null
        }
    }

    fun togglePlay(rec: CallRecording) {
        if (playingId == rec.id) {
            stopPlayback()
            return
        }
        stopPlayback()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(context, rec.uri)
                setOnCompletionListener { stopPlayback() }
                setOnErrorListener { _, _, _ -> stopPlayback(); true }
                prepare()
                start()
            }
            player = mp
            playingId = rec.id
        }.onFailure {
            Toast.makeText(context, "Couldn't play this recording", Toast.LENGTH_SHORT).show()
        }
    }

    fun share(rec: CallRecording) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, rec.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(Intent.createChooser(send, "Share recording").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    Column(modifier = modifier.fillMaxSize().background(DarkBackground)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recordings",
                color = TextPrimary,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (recordings.isNotEmpty()) {
                Text(text = "${recordings.size}", color = TextSecondary, fontSize = 15.sp)
            }
        }

        if (loaded && recordings.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text("No recordings yet", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Tap Record during a call to save it here. Recordings are also in Music > Call recordings.",
                    color = TextSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(recordings, key = { it.id }) { rec ->
                    val isPlaying = playingId == rec.id
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { togglePlay(rec) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(if (isPlaying) CallEndRed else AccentBlue, androidx.compose.foundation.shape.CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = Color.White
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.title,
                                    color = TextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val date = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(rec.dateMillis))
                                val meta = buildString {
                                    if (rec.subtitle.isNotEmpty()) append(rec.subtitle).append("  -  ")
                                    append(date).append("  -  ").append(formatDuration(rec.durationMs))
                                    append("  -  ").append(formatSize(rec.sizeBytes))
                                }
                                Text(text = meta, color = TextSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { share(rec) }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.Share, contentDescription = "Share", tint = AccentBlue, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { confirmDelete = rec }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CallEndRed, modifier = Modifier.size(20.dp))
                            }
                        }
                        if (isPlaying) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                                color = AccentBlue,
                                trackColor = Color(0xFF2C2C2E)
                            )
                        }
                    }
                    HorizontalDivider(color = Color(0xFF2C2C2E), modifier = Modifier.padding(start = 70.dp))
                }
            }
        }
    }

    confirmDelete?.let { rec ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete recording?", color = TextPrimary) },
            text = { Text("The recording with ${rec.title} will be deleted. This can't be undone.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    if (playingId == rec.id) stopPlayback()
                    val ok = runCatching { context.contentResolver.delete(rec.uri, null, null) > 0 }.getOrDefault(false)
                    if (!ok) Toast.makeText(context, "Couldn't delete this recording", Toast.LENGTH_SHORT).show()
                    confirmDelete = null
                    refresh++
                }) { Text("Delete", color = CallEndRed) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel", color = AccentBlue) } }
        )
    }
}
