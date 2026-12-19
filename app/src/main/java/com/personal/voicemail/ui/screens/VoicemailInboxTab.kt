package com.personal.voicemail.ui.screens

import com.personal.voicemail.data.crypto.ContentKey
import com.personal.voicemail.data.MessageFiles
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.voicemail.audio.GreetingGenerator
import com.personal.voicemail.data.VoicemailEntity
import com.personal.voicemail.data.VoicemailRepository
import com.personal.voicemail.ui.components.GlassmorphicCard
import com.personal.voicemail.ui.components.SimBadge
import com.personal.voicemail.ui.theme.AccentBlue
import com.personal.voicemail.ui.theme.CallAcceptGreen
import com.personal.voicemail.ui.theme.CallEndRed
import com.personal.voicemail.ui.theme.DarkBackground
import com.personal.voicemail.ui.theme.DarkSurfaceElevated
import com.personal.voicemail.ui.theme.GlassBorder
import com.personal.voicemail.ui.theme.GlassSurface
import com.personal.voicemail.ui.theme.TextPrimary
import com.personal.voicemail.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun VoicemailInboxTab(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { com.personal.voicemail.VoicemailApplication.voicemailRepository }
    val voicemails by repository.voicemails.collectAsState()

    var activePlayingId by remember { mutableStateOf<Long?>(null) }
    var showGreetingDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize().background(DarkBackground)) {
        Column(modifier = Modifier.fillMaxSize()) {

            // iOS Top Header Bar with "Greeting" button on the left and space for top-right menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Greeting",
                    fontSize = 17.sp,
                    color = AccentBlue,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.clickable { showGreetingDialog = true }
                )
                Spacer(modifier = Modifier.width(1.dp))
            }

            Text(
                text = "Voicemail",
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            if (voicemails.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1C1C1E)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Voicemail,
                                contentDescription = null,
                                tint = Color(0xFF8E8E93),
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "No Voicemail",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Calls answered by Live Voicemail will appear here.",
                            fontSize = 13.sp,
                            color = Color(0xFF8E8E93),
                            modifier = Modifier.padding(horizontal = 40.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(voicemails, key = { it.id }) { item ->
                        IOSVoicemailRow(
                            voicemail = item,
                            isPlaying = activePlayingId == item.id,
                            onPlayToggle = {
                                activePlayingId = if (activePlayingId == item.id) null else item.id
                                if (!item.isRead) {
                                    scope.launch { repository.markAsRead(item.id) }
                                }
                            },
                            onDelete = {
                                scope.launch { repository.deleteVoicemail(item) }
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 16.dp),
                            thickness = 0.5.dp,
                            color = Color(0x38545458)
                        )
                    }

                    item {
                        Spacer(modifier = Modifier.height(80.dp))
                    }
                }
            }
        }

        // Custom Greeting Recording Dialog
        if (showGreetingDialog) {
            CustomGreetingDialog(
                onDismiss = { showGreetingDialog = false }
            )
        }
    }
}

@Composable
private fun IOSVoicemailRow(
    voicemail: VoicemailEntity,
    isPlaying: Boolean,
    onPlayToggle: () -> Unit,
    onDelete: () -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { isExpanded = !isExpanded }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Main Summary Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!voicemail.isRead) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(AccentBlue)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                }

                Column {
                    Text(
                        text = voicemail.callerName ?: voicemail.phoneNumber,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!voicemail.callerName.isNullOrBlank()) {
                        Text(
                            text = voicemail.phoneNumber,
                            fontSize = 13.sp,
                            color = Color(0xFF8E8E93)
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (voicemail.simSlotIndex >= 0) {
                    SimBadge(
                        simName = voicemail.simDisplayName,
                        simSlotIndex = voicemail.simSlotIndex
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = formatDate(voicemail.timestamp),
                    fontSize = 14.sp,
                    color = Color(0xFF8E8E93)
                )
            }
        }

        // Expanded Section: Transcript and Audio Player
        if (isExpanded) {
            Spacer(modifier = Modifier.height(10.dp))

            // Transcript Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1C1C1E))
                    .padding(12.dp)
            ) {
                Text(
                    text = voicemail.transcript.ifBlank { "[No speech transcript recorded]" },
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = if (voicemail.transcript.isBlank()) Color(0xFF8E8E93) else Color(0xFFE5E5EA)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            VoicemailAudioPlayerRow(
                audioPath = voicemail.audioFilePath,
                durationSeconds = voicemail.durationSeconds,
                isPlaying = isPlaying,
                onPlayToggle = onPlayToggle,
                onDelete = onDelete
            )
        }
    }
}

@Composable
private fun VoicemailAudioPlayerRow(
    audioPath: String,
    durationSeconds: Int,
    isPlaying: Boolean,
    onPlayToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var currentPositionMs by remember { mutableIntStateOf(0) }
    var totalDurationMs by remember { mutableIntStateOf(durationSeconds * 1000) }
    var isDraggingSlider by remember { mutableStateOf(false) }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    DisposableEffect(audioPath, isPlaying) {
        if (isPlaying) {
            try {
                val mp = MediaPlayer().apply {
                    // Encrypted messages are read through the player, never written out as a plain copy.
                    if (MessageFiles.isEncrypted(audioPath)) setDataSource(MessageFiles.playbackSource(ContentKey.get(context), File(audioPath)))
                    else setDataSource(audioPath)
                    setOnErrorListener { _, what, extra ->
                        Log.e("VoicemailPlayer", "MediaPlayer playback error: what=$what extra=$extra")
                        onPlayToggle()
                        true
                    }
                    prepare()
                    totalDurationMs = duration
                    start()
                    setOnCompletionListener {
                        onPlayToggle()
                    }
                }
                mediaPlayer = mp

                val progressRunnable = object : Runnable {
                    override fun run() {
                        val active = mediaPlayer ?: return
                        val playing = runCatching { active.isPlaying }.getOrDefault(false)
                        if (playing && !isDraggingSlider) {
                            runCatching { currentPositionMs = active.currentPosition }
                            mainHandler.postDelayed(this, 100)
                        }
                    }
                }
                mainHandler.post(progressRunnable)
            } catch (e: Exception) {
                Log.e("VoicemailPlayer", "Error initializing MediaPlayer for $audioPath", e)
                onPlayToggle()
            }
        } else {
            mainHandler.removeCallbacksAndMessages(null)
            mediaPlayer?.let {
                runCatching {
                    if (it.isPlaying) it.stop()
                    it.release()
                }
            }
            mediaPlayer = null
            currentPositionMs = 0
        }

        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
            mediaPlayer?.let {
                runCatching {
                    if (it.isPlaying) it.stop()
                    it.release()
                }
            }
            mediaPlayer = null
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Play/Pause circular button
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (isPlaying) AccentBlue else GlassSurface)
                .border(1.dp, GlassBorder, CircleShape)
                .clickable { onPlayToggle() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Seekbar slider
        Column(modifier = Modifier.weight(1f)) {
            val progress = if (totalDurationMs > 0) {
                (currentPositionMs.toFloat() / totalDurationMs).coerceIn(0f, 1f)
            } else 0f

            Slider(
                value = progress,
                onValueChange = { newFrac ->
                    isDraggingSlider = true
                    currentPositionMs = (newFrac * totalDurationMs).toInt()
                },
                onValueChangeFinished = {
                    mediaPlayer?.seekTo(currentPositionMs)
                    isDraggingSlider = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = AccentBlue,
                    inactiveTrackColor = Color(0x33FFFFFF)
                ),
                modifier = Modifier.height(20.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(currentPositionMs / 1000),
                    fontSize = 11.sp,
                    color = TextSecondary
                )
                Text(
                    text = formatDuration(totalDurationMs / 1000),
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Delete button
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "Delete Voicemail",
                tint = TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun CustomGreetingDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isPlayingGreeting by remember { mutableStateOf(false) }
    var isSynthesizing by remember { mutableStateOf(false) }
    var activePlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var fileRefreshTrigger by remember { mutableIntStateOf(0) }

    val savedCustomText = remember(fileRefreshTrigger) {
        GreetingGenerator.getSavedCustomGreetingText(context)
    }
    val isCustomActive = remember(fileRefreshTrigger) {
        GreetingGenerator.isUsingCustomGreeting(context)
    }

    var greetingInputText by remember(savedCustomText) {
        mutableStateOf(savedCustomText ?: GreetingGenerator.GREETING_SPOKEN_TEXT)
    }

    val greetingFile = remember(fileRefreshTrigger) {
        GreetingGenerator.getActiveGreetingFile(context)
    }

    val fileSizeKb = (greetingFile.length() / 1024L)
    val durationSec = maxOf(1, (greetingFile.length() / (16000L * 2L)).toInt())

    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var previewingId by remember { mutableStateOf<String?>(null) }
    val selectedVoiceId = remember(fileRefreshTrigger) { GreetingGenerator.getSelectedVoiceId(context) }

    fun stopPreview() {
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        previewingId = null
    }

    DisposableEffect(Unit) {
        onDispose {
            activePlayer?.stop()
            activePlayer?.release()
            activePlayer = null
            runCatching { previewPlayer?.stop() }
            runCatching { previewPlayer?.release() }
            previewPlayer = null
        }
    }

    AlertDialog(
        onDismissRequest = {
            activePlayer?.stop()
            activePlayer?.release()
            activePlayer = null
            stopPreview()
            onDismiss()
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.RecordVoiceOver,
                    contentDescription = null,
                    tint = AccentBlue,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Voicemail Greeting",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = TextPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "This greeting is played to callers before asking them to leave a voicemail message.",
                    fontSize = 13.sp,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Greeting voice picker: tap a voice to use it, tap play to hear it first. Change it any time.
                Text(
                    text = "Greeting voice",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AccentBlue,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                GreetingGenerator.BUNDLED_VOICES.forEach { voice ->
                    val isSelected = !isCustomActive && voice.id == (selectedVoiceId ?: GreetingGenerator.DEFAULT_VOICE_ID)
                    val isPreviewing = previewingId == voice.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) Color(0x33007AFF) else GlassSurface)
                            .clickable {
                                stopPreview()
                                activePlayer?.stop()
                                activePlayer?.release()
                                activePlayer = null
                                isPlayingGreeting = false
                                val ok = GreetingGenerator.installBundledVoice(context, voice.id)
                                fileRefreshTrigger++
                                android.widget.Toast.makeText(
                                    context,
                                    if (ok) "Greeting voice: ${voice.name}" else "Couldn't switch voice",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                            .padding(start = 10.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = if (isSelected) "Selected" else "Not selected",
                            tint = if (isSelected) AccentBlue else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = voice.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                            Text(text = voice.detail, fontSize = 11.sp, color = TextSecondary)
                        }
                        IconButton(onClick = {
                            val wasPlaying = isPreviewing
                            stopPreview()
                            if (!wasPlaying) {
                                activePlayer?.stop()
                                activePlayer?.release()
                                activePlayer = null
                                isPlayingGreeting = false
                                runCatching {
                                    val tmp = File(context.cacheDir, "voice_preview.wav")
                                    context.assets.open(voice.assetName).use { input -> tmp.outputStream().use { input.copyTo(it) } }
                                    val mp = MediaPlayer().apply {
                                        setDataSource(tmp.absolutePath)
                                        setOnCompletionListener { stopPreview() }
                                        prepare()
                                        start()
                                    }
                                    previewPlayer = mp
                                    previewingId = voice.id
                                }
                            }
                        }) {
                            Icon(
                                imageVector = if (isPreviewing) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = if (isPreviewing) "Stop preview" else "Preview voice",
                                tint = if (isPreviewing) CallEndRed else AccentBlue
                            )
                        }
                    }
                }
                if (isCustomActive) {
                    Text(
                        text = "A typed custom greeting is active. Picking a voice replaces it.",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Active Status Badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isCustomActive) Color(0x3334C759) else Color(0x33007AFF)
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isCustomActive) "Active: Custom Greeting" else "Active: Default Greeting",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isCustomActive) Color(0xFF34C759) else AccentBlue
                    )
                    Text(
                        text = "${fileSizeKb} KB • ${durationSec}s",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Editable Greeting Message Field
                OutlinedTextField(
                    value = greetingInputText,
                    onValueChange = { greetingInputText = it },
                    label = { Text("Spoken Greeting Message", fontSize = 12.sp) },
                    placeholder = { Text("Enter your greeting message...") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = GlassBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = GlassSurface,
                        unfocusedContainerColor = GlassSurface
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Natural voice (ElevenLabs): optional. The key stays on this phone and is only used when a button
                // below is tapped; nothing is sent during calls.
                var elevenKey by remember { mutableStateOf(GreetingGenerator.getElevenKey(context) ?: "") }
                var elevenVoice by remember { mutableStateOf(GreetingGenerator.getElevenVoiceId(context)) }
                Text(
                    text = "Natural voice (ElevenLabs, optional)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AccentBlue
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = elevenKey,
                    onValueChange = { elevenKey = it },
                    label = { Text("ElevenLabs API key", fontSize = 12.sp) },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = GlassBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = GlassSurface,
                        unfocusedContainerColor = GlassSurface
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = elevenVoice,
                    onValueChange = { elevenVoice = it },
                    label = { Text("Voice ID", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = GlassBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = GlassSurface,
                        unfocusedContainerColor = GlassSurface
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
                Text(
                    text = "The greeting text is sent to ElevenLabs once to create the audio. The key is stored only on this phone.",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        activePlayer?.stop()
                        activePlayer?.release()
                        activePlayer = null
                        isPlayingGreeting = false
                        GreetingGenerator.setElevenSettings(context, elevenKey, elevenVoice)
                        isSynthesizing = true
                        GreetingGenerator.generateVoiceGreetingTts(context = context, customText = null, allowCloud = true) { _ ->
                            isSynthesizing = false
                            fileRefreshTrigger++
                            val err = GreetingGenerator.lastCloudError
                            android.widget.Toast.makeText(
                                context,
                                if (err != null) "$err. Used the phone's voice instead." else "Default greeting updated",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    enabled = !isSynthesizing,
                    colors = ButtonDefaults.buttonColors(containerColor = GlassSurface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                ) {
                    Text(
                        text = if (isSynthesizing) "Creating greeting..." else "Use this voice for the default greeting",
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        fontSize = 13.sp
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        isSynthesizing = true
                        Thread {
                            val tmp = File(context.cacheDir, "import_picked.wav")
                            val ok = runCatching {
                                context.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                                GreetingGenerator.importGreetingWav(context, tmp, asDefault = true)
                            }.getOrDefault(false)
                            tmp.delete()
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                isSynthesizing = false
                                fileRefreshTrigger++
                                android.widget.Toast.makeText(
                                    context,
                                    if (ok) "Voice file installed as the default greeting" else "Couldn't read that file (use a WAV file)",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                        }.start()
                    }
                }
                TextButton(
                    onClick = { importLauncher.launch(arrayOf("audio/wav", "audio/x-wav", "audio/wave")) },
                    enabled = !isSynthesizing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Import a voice file (WAV) as the default greeting", fontSize = 12.sp, color = AccentBlue)
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 1. Play Current Greeting Out Loud
                Button(
                    onClick = {
                        if (isPlayingGreeting) {
                            activePlayer?.stop()
                            activePlayer?.release()
                            activePlayer = null
                            isPlayingGreeting = false
                        } else {
                            try {
                                val mp = MediaPlayer().apply {
                                    setDataSource(greetingFile.absolutePath)
                                    prepare()
                                    start()
                                    setOnCompletionListener {
                                        isPlayingGreeting = false
                                        it.release()
                                        activePlayer = null
                                    }
                                }
                                activePlayer = mp
                                isPlayingGreeting = true
                            } catch (e: Exception) {
                                Log.e("GreetingDialog", "Error playing greeting audio", e)
                                isPlayingGreeting = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPlayingGreeting) CallEndRed else GlassSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                ) {
                    Icon(
                        imageVector = if (isPlayingGreeting) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = if (isPlayingGreeting) Color.White else AccentBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isPlayingGreeting) "Stop Playback" else "Play Greeting (${durationSec}s)",
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 2. Save & Synthesize Custom Greeting
                Button(
                    onClick = {
                        activePlayer?.stop()
                        activePlayer?.release()
                        activePlayer = null
                        isPlayingGreeting = false
                        isSynthesizing = true
                        GreetingGenerator.setElevenSettings(context, elevenKey, elevenVoice)
                        GreetingGenerator.generateVoiceGreetingTts(
                            context = context,
                            customText = greetingInputText,
                            allowCloud = true
                        ) { success ->
                            isSynthesizing = false
                            fileRefreshTrigger++
                            GreetingGenerator.lastCloudError?.let {
                                android.widget.Toast.makeText(context, "$it. Used the phone's voice instead.", android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = !isSynthesizing && greetingInputText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.RecordVoiceOver,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isSynthesizing) "Synthesizing Voice..." else "Save & Synthesize Greeting",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                // 3. Reset to Default Button (Visible if custom greeting is currently active)
                if (isCustomActive) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            activePlayer?.stop()
                            activePlayer?.release()
                            activePlayer = null
                            isPlayingGreeting = false
                            GreetingGenerator.resetToDefaultGreeting(context)
                            greetingInputText = GreetingGenerator.GREETING_SPOKEN_TEXT
                            fileRefreshTrigger++
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = null,
                            tint = Color(0xFFFF453A),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Reset to Default Telecom Greeting",
                            color = Color(0xFFFF453A),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    activePlayer?.stop()
                    activePlayer?.release()
                    activePlayer = null
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = GlassSurface),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(text = "Done", color = Color.White)
            }
        },
        containerColor = Color(0xFF1C1C22),
        shape = RoundedCornerShape(24.dp)
    )
}

private fun formatDate(epochMs: Long): String {
    val date = Date(epochMs)
    val now = Date()
    val cal1 = java.util.Calendar.getInstance().apply { time = date }
    val cal2 = java.util.Calendar.getInstance().apply { time = now }

    return if (cal1.get(java.util.Calendar.YEAR) == cal2.get(java.util.Calendar.YEAR) &&
        cal1.get(java.util.Calendar.DAY_OF_YEAR) == cal2.get(java.util.Calendar.DAY_OF_YEAR)
    ) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
    } else {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(date)
    }
}

private fun formatDuration(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return String.format("%02d:%02d", m, s)
}
