package com.personal.voicemail.ui

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhoneForwarded
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapCalls
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.personal.voicemail.util.CallSettings
import com.personal.voicemail.data.CallerTag
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.voicemail.recognition.LiveVoicemailTranscriber
import com.personal.voicemail.service.Participant
import com.personal.voicemail.service.TelecomCallManager
import com.personal.voicemail.service.WaitingCallInfo
import com.personal.voicemail.service.TelecomCallManager.CallScreeningState
import com.personal.voicemail.ui.components.GlassmorphicCard
import com.personal.voicemail.ui.components.LiveSpeechWaveform
import com.personal.voicemail.ui.components.SimBadge
import com.personal.voicemail.ui.theme.CallAcceptGreen
import com.personal.voicemail.ui.theme.CallEndRed
import com.personal.voicemail.ui.theme.DarkBackground
import com.personal.voicemail.ui.theme.GlassBorder
import com.personal.voicemail.ui.theme.GlassSurface
import com.personal.voicemail.ui.theme.TextPrimary
import com.personal.voicemail.ui.theme.TextSecondary

@Composable
fun InCallScreen(
    onDismiss: () -> Unit = {}
) {
    val context = LocalContext.current
    val transcriber = remember { LiveVoicemailTranscriber.getInstance(context) }

    val screeningState by TelecomCallManager.screeningState.collectAsState()
    val callerName by TelecomCallManager.callerName.collectAsState()
    val registeredName by TelecomCallManager.registeredName.collectAsState()
    val callerTag by TelecomCallManager.callerTag.collectAsState()
    val phoneNumber by TelecomCallManager.phoneNumber.collectAsState()
    val simDisplayName by TelecomCallManager.simDisplayName.collectAsState()
    val simSlotIndex by TelecomCallManager.simSlotIndex.collectAsState()
    val callDuration by TelecomCallManager.callDurationSeconds.collectAsState()
    val isMuted by TelecomCallManager.isMicrophoneMuted.collectAsState()
    val isHold by TelecomCallManager.isOnHold.collectAsState()
    val isSpeakerOn by TelecomCallManager.isSpeakerOn.collectAsState()
    val isScreeningSpeakerOn by TelecomCallManager.isScreeningSpeakerOn.collectAsState()
    val canConference by TelecomCallManager.canConference.collectAsState()
    val hasMultipleCalls by TelecomCallManager.hasMultipleCalls.collectAsState()
    val isRecording by TelecomCallManager.isRecording.collectAsState()
    val recordingSeconds by TelecomCallManager.recordingSeconds.collectAsState()
    val endReason by TelecomCallManager.endReason.collectAsState()
    val isConnecting by TelecomCallManager.isConnecting.collectAsState()
    val isHdCall by TelecomCallManager.isHdCall.collectAsState()
    val waiting by TelecomCallManager.waiting.collectAsState()
    val participants by TelecomCallManager.participants.collectAsState()
    var showConference by remember { mutableStateOf(false) }
    // null = closed, false = decline the ringing call, true = decline the waiting call
    var quickReplyForWaiting by remember { mutableStateOf<Boolean?>(null) }
    val isWifiCall by TelecomCallManager.isWifiCall.collectAsState()

    // Live calls (dialing / answered) use the phone-style layout; it also stays for the "Call Ended" moment.
    var lastWasStock by remember { mutableStateOf(false) }
    LaunchedEffect(screeningState) {
        if (screeningState == CallScreeningState.OUTGOING_DIALING || screeningState == CallScreeningState.ACTIVE_CALL) {
            lastWasStock = true
        } else if (screeningState != CallScreeningState.DISCONNECTED) {
            lastWasStock = false
        }
    }
    val useStock = screeningState == CallScreeningState.OUTGOING_DIALING ||
        screeningState == CallScreeningState.ACTIVE_CALL ||
        (screeningState == CallScreeningState.DISCONNECTED && lastWasStock)

    // Mute notice: stays visible while muted, and "Microphone on" flashes for 2 seconds after unmuting.
    var showUnmutedNotice by remember { mutableStateOf(false) }
    var previousMuted by remember { mutableStateOf(isMuted) }
    LaunchedEffect(isMuted) {
        if (previousMuted && !isMuted) {
            showUnmutedNotice = true
            delay(2000L)
            showUnmutedNotice = false
        }
        previousMuted = isMuted
    }

    val liveTranscript by transcriber.liveTranscript.collectAsState()
    val audioRms by transcriber.audioRmsLevel.collectAsState()

    var showKeypadOverlay by remember { mutableStateOf(false) }
    var showAddCallOverlay by remember { mutableStateOf(false) }

    // Back closes the keypad / add-call screen first instead of leaving the call screen.
    androidx.activity.compose.BackHandler(enabled = showKeypadOverlay || showAddCallOverlay) {
        showKeypadOverlay = false
        showAddCallOverlay = false
    }

    // If call disconnected, show "Call Ended" briefly before auto-dismiss
    LaunchedEffect(screeningState) {
        if (screeningState == CallScreeningState.DISCONNECTED) {
            delay(if (endReason != null) 3500L else 1200L)
            onDismiss()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (useStock) {
            StockCallLayout(
                name = callerName ?: phoneNumber.ifEmpty { "Phone Call" },
                registeredName = registeredName,
                tag = callerTag,
                number = phoneNumber,
                showNumber = !callerName.isNullOrBlank() && callerName != "Conference call",
                participantCount = participants.size,
                onManageConference = { showConference = true },
                simName = simDisplayName,
                state = screeningState,
                isConnecting = isConnecting,
                durationSeconds = callDuration,
                isHd = isHdCall,
                isWifi = isWifiCall,
                isMuted = isMuted,
                isHold = isHold,
                isRecording = isRecording,
                recordingSeconds = recordingSeconds,
                canConference = canConference,
                hasMultipleCalls = hasMultipleCalls,
                endReason = endReason,
                muteNotice = when {
                    isMuted -> "Microphone muted - the other person can't hear you"
                    showUnmutedNotice -> "Microphone on - the other person can hear you"
                    else -> null
                },
                onToggleMute = { TelecomCallManager.toggleMute() },
                onToggleKeypad = { showKeypadOverlay = !showKeypadOverlay },
                onToggleHold = { TelecomCallManager.toggleHold() },
                onAddCall = { showAddCallOverlay = true },
                onMergeCalls = { TelecomCallManager.mergeConference() },
                onSwapCalls = { TelecomCallManager.swapCalls() },
                onToggleRecord = { TelecomCallManager.toggleRecording() },
                onEndCall = { TelecomCallManager.endCall() }
            )
        } else Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {

            // Top Header: SIM badge, Caller details & status pill
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 16.dp)
            ) {
                SimBadge(simName = simDisplayName, simSlotIndex = simSlotIndex)

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = callerName ?: phoneNumber.ifEmpty { "Phone Call" },
                    fontSize = 32.sp,
                    lineHeight = 1.2.em,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )

                callerTag?.let {
                    Spacer(modifier = Modifier.height(6.dp))
                    CallerTagChip(it, fontSize = 14.sp)
                }

                if (!registeredName.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "($registeredName)",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }

                if (!callerName.isNullOrBlank() && phoneNumber.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = phoneNumber,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal,
                        color = TextSecondary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Animated Status Pill
                StatusPill(
                    state = screeningState,
                    durationSeconds = callDuration,
                    rmsLevel = audioRms,
                    isHold = isHold,
                    isConnecting = isConnecting
                )

                val inCallState = screeningState == CallScreeningState.ACTIVE_CALL ||
                    screeningState == CallScreeningState.OUTGOING_DIALING
                val notice: Pair<String, Color>? = when {
                    screeningState == CallScreeningState.DISCONNECTED && endReason != null ->
                        endReason!! to Color(0xFFFF6B6B)
                    inCallState && isMuted -> "Microphone muted - the other person can't hear you" to Color(0xFFFF9500)
                    inCallState && showUnmutedNotice -> "Microphone on - the other person can hear you" to Color(0xFF34C759)
                    else -> null
                }
                if (isRecording) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(CallEndRed)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Recording  " + formatCallDuration(recordingSeconds),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = CallEndRed
                        )
                    }
                }
                if (notice != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = notice.first,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = notice.second,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Center Graphic / Transcript View
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                when (screeningState) {
                    CallScreeningState.SCREENING_ANSWERING,
                    CallScreeningState.SCREENING_GREETING,
                    CallScreeningState.SCREENING_LIVE_VOICEMAIL -> {
                        ScreeningTranscriptCard(
                            transcript = liveTranscript,
                            isGreeting = screeningState == CallScreeningState.SCREENING_GREETING || screeningState == CallScreeningState.SCREENING_ANSWERING,
                            rmsLevel = audioRms,
                            isSpeakerListening = isScreeningSpeakerOn
                        )
                    }
                    CallScreeningState.OUTGOING_DIALING -> {
                        OutgoingCallDialingCard()
                    }
                    CallScreeningState.ACTIVE_CALL -> {
                        ActiveCallWaveformCard(callDuration = callDuration, isHold = isHold)
                    }
                    else -> {
                        IncomingCallRingingCard(rmsLevel = audioRms)
                    }
                }
            }

            // Bottom Controls Section
            when (screeningState) {
                CallScreeningState.INCOMING_RINGING -> {
                    IncomingCallControls(
                        onMessage = { quickReplyForWaiting = false },
                        onVoicemail = { TelecomCallManager.sendToLiveVoicemail() },
                        onDecline = { TelecomCallManager.endCall() },
                        onAnswer = { TelecomCallManager.answerCallNormally() }
                    )
                }

                CallScreeningState.OUTGOING_DIALING -> {
                    OutgoingCallControls(
                        isMuted = isMuted,
                        isSpeakerOn = isSpeakerOn,
                        onToggleMute = { TelecomCallManager.toggleMute() },
                        onToggleKeypad = { showKeypadOverlay = !showKeypadOverlay },
                        onToggleSpeaker = { TelecomCallManager.toggleSpeaker() },
                        onEndCall = { TelecomCallManager.endCall() }
                    )
                }

                CallScreeningState.SCREENING_ANSWERING,
                CallScreeningState.SCREENING_GREETING,
                CallScreeningState.SCREENING_LIVE_VOICEMAIL -> {
                    ScreeningCallControls(
                        isSpeakerOn = isScreeningSpeakerOn,
                        onToggleSpeaker = {
                            TelecomCallManager.setScreeningSpeaker(!isScreeningSpeakerOn)
                        },
                        onPickUp = { TelecomCallManager.pickUpVoicemail() },
                        onEndCall = { TelecomCallManager.endCall() }
                    )
                }

                CallScreeningState.ACTIVE_CALL -> {
                    ActiveCallControls(
                        isMuted = isMuted,
                        isHold = isHold,
                        isSpeakerOn = isSpeakerOn,
                        canConference = canConference,
                        hasMultipleCalls = hasMultipleCalls,
                        onToggleMute = { TelecomCallManager.toggleMute() },
                        onToggleKeypad = { showKeypadOverlay = !showKeypadOverlay },
                        onToggleSpeaker = { TelecomCallManager.toggleSpeaker() },
                        onToggleHold = { TelecomCallManager.toggleHold() },
                        onAddCall = { showAddCallOverlay = true },
                        onMergeCalls = { TelecomCallManager.mergeConference() },
                        onSwapCalls = { TelecomCallManager.swapCalls() },
                        isRecording = isRecording,
                        onToggleRecord = { TelecomCallManager.toggleRecording() },
                        onEndCall = { TelecomCallManager.endCall() }
                    )
                }

                else -> {
                    Spacer(modifier = Modifier.height(80.dp))
                }
            }
        }

        // Call waiting banner (a second call is ringing while this call continues)
        waiting?.let { w ->
            WaitingCallBanner(
                info = w,
                onHoldAndAnswer = { TelecomCallManager.holdAndAnswerWaiting() },
                onEndAndAnswer = { TelecomCallManager.endAndAnswerWaiting() },
                onDecline = { TelecomCallManager.declineWaiting() },
                onMessage = { quickReplyForWaiting = true },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        AnimatedVisibility(
            visible = showConference && participants.isNotEmpty(),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            ConferenceScreen(participants = participants, onClose = { showConference = false })
        }

        quickReplyForWaiting?.let { forWaiting ->
            val target = if (forWaiting) waiting?.call else null
            QuickReplyDialog(
                replies = TelecomCallManager.quickReplies(target ?: TelecomCallManager.currentCall),
                onPick = { text ->
                    if (forWaiting) TelecomCallManager.declineWaiting(text) else TelecomCallManager.declineWithMessage(text)
                    quickReplyForWaiting = null
                },
                onDismiss = { quickReplyForWaiting = null }
            )
        }

        // Interactive In-Call DTMF Keypad Overlay
        AnimatedVisibility(
            visible = showKeypadOverlay,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            DtmfKeypadOverlay(
                onClose = { showKeypadOverlay = false },
                onKeyPress = { digit -> TelecomCallManager.playDtmfTone(digit) },
                onKeyRelease = { TelecomCallManager.stopDtmfTone() }
            )
        }

        // Add Call Overlay for placing a second call / conference
        AnimatedVisibility(
            visible = showAddCallOverlay,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            AddCallScreen(onClose = { showAddCallOverlay = false })
        }
    }
}

@Composable
private fun StatusPill(
    state: CallScreeningState,
    durationSeconds: Int,
    rmsLevel: Float,
    isHold: Boolean = false,
    isConnecting: Boolean = false
) {
    val pillBg = when (state) {
        CallScreeningState.SCREENING_ANSWERING -> Color(0x33FF9500)
        CallScreeningState.SCREENING_GREETING -> Color(0x33FF9500)
        CallScreeningState.SCREENING_LIVE_VOICEMAIL -> Color(0x3334C759)
        CallScreeningState.ACTIVE_CALL -> if (isHold) Color(0x33FF9500) else Color(0x33007AFF)
        CallScreeningState.OUTGOING_DIALING -> Color(0x33007AFF)
        else -> GlassSurface
    }

    val pillText = when (state) {
        CallScreeningState.INCOMING_RINGING -> "Incoming Call…"
        CallScreeningState.OUTGOING_DIALING -> if (isConnecting) "Connecting…" else "Calling…"
        CallScreeningState.SCREENING_ANSWERING -> "Answering for Voicemail…"
        CallScreeningState.SCREENING_GREETING -> "Greeting Caller…"
        CallScreeningState.SCREENING_LIVE_VOICEMAIL -> "Live Voicemail"
        CallScreeningState.ACTIVE_CALL -> if (isHold) "On Hold" else formatCallDuration(durationSeconds)
        CallScreeningState.DISCONNECTED -> "Call Ended"
        CallScreeningState.IDLE -> ""
    }

    val pillColor = when (state) {
        CallScreeningState.SCREENING_ANSWERING, CallScreeningState.SCREENING_GREETING -> Color(0xFFFF9500)
        CallScreeningState.SCREENING_LIVE_VOICEMAIL -> Color(0xFF34C759)
        CallScreeningState.ACTIVE_CALL -> if (isHold) Color(0xFFFF9500) else TextSecondary
        else -> TextSecondary
    }
    Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (state == CallScreeningState.SCREENING_LIVE_VOICEMAIL) {
            LiveSpeechWaveform(
                rmsLevel = rmsLevel,
                isSpeaking = true,
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        Text(
            text = pillText,
            fontSize = 18.sp,
            fontWeight = FontWeight.Normal,
            color = pillColor
        )
    }
}

@Composable
private fun OutgoingCallDialingCard() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(100.dp)
                .clip(CircleShape)
                .background(Color(0x33007AFF))
                .border(2.dp, Color(0xFF007AFF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Call,
                contentDescription = null,
                tint = Color(0xFF007AFF),
                modifier = Modifier.size(46.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Calling recipient…",
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = TextSecondary
        )
    }
}

/**
 * Audio output button for calls. Shows the current output and opens a list of every output the phone
 * offers right now (phone earpiece, speaker, wired headset, Bluetooth device).
 */
@Composable
private fun AudioRouteButton(plain: Boolean = false) {
    val route by TelecomCallManager.currentAudioRoute.collectAsState()
    val supported by TelecomCallManager.supportedRouteMask.collectAsState()
    var showPicker by remember { mutableStateOf(false) }

    val options = listOf(
        Triple(android.telecom.CallAudioState.ROUTE_BLUETOOTH, "Bluetooth", Icons.Default.Bluetooth),
        Triple(android.telecom.CallAudioState.ROUTE_WIRED_HEADSET, "Wired headset", Icons.Default.Headset),
        Triple(android.telecom.CallAudioState.ROUTE_EARPIECE, "Phone", Icons.Default.PhoneInTalk),
        Triple(android.telecom.CallAudioState.ROUTE_SPEAKER, "Speaker", Icons.Default.VolumeUp),
    ).filter { (mask, _, _) -> (supported and mask) != 0 }

    val current = options.firstOrNull { (mask, _, _) -> (route and mask) != 0 }
    val onSpeakerOnly = (supported and (android.telecom.CallAudioState.ROUTE_BLUETOOTH or android.telecom.CallAudioState.ROUTE_WIRED_HEADSET)) == 0

    val onAudioClick = {
        if (onSpeakerOnly) TelecomCallManager.toggleSpeaker() else showPicker = true
    }
    if (plain) {
        val active = route != android.telecom.CallAudioState.ROUTE_EARPIECE
        Icon(
            imageVector = current?.third ?: Icons.Default.VolumeUp,
            contentDescription = current?.second ?: "Audio",
            tint = if (active) Color(0xFF0A84FF) else Color.White,
            modifier = Modifier
                .size(34.dp)
                .clickable { onAudioClick() }
        )
    } else {
        GlassmorphicCircleButton(
            icon = current?.third ?: Icons.Default.VolumeUp,
            label = current?.second ?: "Audio",
            isSelected = route != android.telecom.CallAudioState.ROUTE_EARPIECE,
            onClick = { onAudioClick() }
        )
    }

    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Audio output") },
            text = {
                Column {
                    options.forEach { (mask, name, icon) ->
                        TextButton(
                            onClick = {
                                TelecomCallManager.setAudioRoute(mask)
                                showPicker = false
                            }
                        ) {
                            Icon(icon, contentDescription = null)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(if ((route and mask) != 0) "$name  ✓" else name)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPicker = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun OutgoingCallControls(
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    onToggleMute: () -> Unit,
    onToggleKeypad: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            GlassmorphicCircleButton(
                icon = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                label = "Mute",
                isSelected = isMuted,
                onClick = onToggleMute
            )

            GlassmorphicCircleButton(
                icon = Icons.Default.Dialpad,
                label = "Keypad",
                onClick = onToggleKeypad
            )

            AudioRouteButton()
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Big Red End Call Button
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(CallEndRed)
                .clickable { onEndCall() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.CallEnd,
                contentDescription = "End Call",
                tint = Color.White,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}

@Composable
private fun ScreeningTranscriptCard(
    transcript: String,
    isGreeting: Boolean,
    rmsLevel: Float,
    isSpeakerListening: Boolean
) {
    val listState = rememberLazyListState()

    // Auto-scroll to bottom as new speech words arrive
    LaunchedEffect(transcript) {
        if (transcript.isNotEmpty()) {
            listState.animateScrollToItem(1)
        }
    }

    GlassmorphicCard(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 4.dp),
        cornerRadius = 14.dp,
        backgroundColor = Color(0xFF1C1C1E),
        borderColor = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Live Screening Status Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(CallAcceptGreen)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isGreeting) "Playing Greeting to Caller" else "Caller Recording Message",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextSecondary
                    )
                }

                if (isSpeakerListening) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x33007AFF))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VolumeUp,
                            contentDescription = null,
                            tint = Color(0xFF007AFF),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Listening",
                            fontSize = 10.sp,
                            color = Color(0xFF007AFF),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Transcript Scroll View
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            ) {
                item {
                    if (transcript.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isGreeting) "Greeting caller through cellular uplink…" else "Waiting for caller to speak…",
                                color = TextSecondary,
                                fontSize = 16.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        Text(
                            text = transcript,
                            color = TextPrimary,
                            fontSize = 22.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            // Footer note
            Text(
                text = "Live Voicemail recording caller. Tap Pick Up to answer.",
                fontSize = 11.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ActiveCallWaveformCard(
    callDuration: Int,
    isHold: Boolean
) {
    // The iPhone keeps the middle of the call screen empty; only show a hint when the call is held.
    if (isHold) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Pause,
                contentDescription = null,
                tint = Color(0xFFFF9500),
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Call on Hold",
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFFF9500)
            )
        }
    }
}

@Composable
private fun IncomingCallRingingCard(rmsLevel: Float) {
    val context = LocalContext.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(100.dp)
                .clip(CircleShape)
                .background(GlassSurface)
                .border(2.dp, GlassBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Call,
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.size(42.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = if (CallSettings.autoAnswer(context)) "Live Voicemail starts in ${CallSettings.delaySeconds(context)}s…" else "Auto-answer is off",
            fontSize = 14.sp,
            color = TextSecondary
        )
    }
}

@Composable
private fun IncomingCallControls(
    onMessage: () -> Unit,
    onVoicemail: () -> Unit,
    onDecline: () -> Unit,
    onAnswer: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Decline Call
        GlassmorphicCircleButton(
            icon = Icons.Default.CallEnd,
            label = "Decline",
            size = 68.dp,
            containerColor = CallEndRed,
            iconTint = Color.White,
            onClick = onDecline
        )

        // Decline with a text message
        GlassmorphicCircleButton(
            icon = Icons.Default.Message,
            label = "Message",
            size = 68.dp,
            containerColor = Color(0xFF2C2C2E),
            iconTint = Color.White,
            onClick = onMessage
        )

        // Voicemail - Purple/Blue button
        GlassmorphicCircleButton(
            icon = Icons.Default.Voicemail,
            label = "Voicemail",
            size = 68.dp,
            containerColor = Color(0xFF5E5CE6),
            iconTint = Color.White,
            onClick = onVoicemail
        )

        // Answer Call - Green button
        GlassmorphicCircleButton(
            icon = Icons.Default.Call,
            label = "Answer Call",
            size = 68.dp,
            containerColor = CallAcceptGreen,
            iconTint = Color.White,
            onClick = onAnswer
        )
    }
}

@Composable
private fun ScreeningCallControls(
    isSpeakerOn: Boolean,
    onToggleSpeaker: () -> Unit,
    onPickUp: () -> Unit,
    onEndCall: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Speaker toggle (listen live in room)
        GlassmorphicCircleButton(
            icon = if (isSpeakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeMute,
            label = if (isSpeakerOn) "Speaker ON" else "Listen Live",
            size = 64.dp,
            isSelected = isSpeakerOn,
            containerColor = GlassSurface,
            iconTint = Color.White,
            onClick = onToggleSpeaker
        )

        // Big Pick Up Takeover Button
        Box(
            modifier = Modifier
                .height(64.dp)
                .width(140.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(CallAcceptGreen)
                .clickable { onPickUp() },
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Call,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Pick Up",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        // End Call
        GlassmorphicCircleButton(
            icon = Icons.Default.CallEnd,
            label = "End",
            size = 64.dp,
            containerColor = CallEndRed,
            iconTint = Color.White,
            onClick = onEndCall
        )
    }
}

@Composable
private fun ActiveCallControls(
    isMuted: Boolean,
    isHold: Boolean,
    isSpeakerOn: Boolean,
    canConference: Boolean,
    hasMultipleCalls: Boolean,
    onToggleMute: () -> Unit,
    onToggleKeypad: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleHold: () -> Unit,
    onAddCall: () -> Unit,
    onMergeCalls: () -> Unit,
    onSwapCalls: () -> Unit,
    isRecording: Boolean,
    onToggleRecord: () -> Unit,
    onEndCall: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Row 1: Mute, Keypad, Speaker (Audio)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            GlassmorphicCircleButton(
                icon = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                label = "Mute",
                isSelected = isMuted,
                onClick = onToggleMute
            )

            GlassmorphicCircleButton(
                icon = Icons.Default.Dialpad,
                label = "Keypad",
                onClick = onToggleKeypad
            )

            AudioRouteButton()
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Row 2: Add Call / Merge, Hold, Screen Call (Voicemail)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            if (canConference) {
                GlassmorphicCircleButton(
                    icon = Icons.Default.CallMerge,
                    label = "Merge",
                    containerColor = Color(0xFF34C759),
                    iconTint = Color.White,
                    onClick = onMergeCalls
                )
            } else {
                GlassmorphicCircleButton(
                    icon = Icons.Default.PersonAdd,
                    label = "Add Call",
                    onClick = onAddCall
                )
            }

            GlassmorphicCircleButton(
                icon = if (isHold) Icons.Default.PlayArrow else Icons.Default.Pause,
                label = if (isHold) "Unhold" else "Hold",
                isSelected = isHold,
                onClick = onToggleHold
            )

            GlassmorphicCircleButton(
                icon = if (isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                label = if (isRecording) "Stop" else "Record",
                containerColor = if (isRecording) CallEndRed else Color(0xFF2C2C2E),
                iconTint = if (isRecording) Color.White else CallEndRed,
                onClick = onToggleRecord
            )
        }

        if (hasMultipleCalls) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x33FFFFFF))
                    .clickable { onSwapCalls() }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.SwapCalls,
                    contentDescription = "Swap Calls",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Swap Calls",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Big Red End Call Button
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(CallEndRed)
                .clickable { onEndCall() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.CallEnd,
                contentDescription = "End Call",
                tint = Color.White,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}

@Composable
private fun AddCallOverlay(
    onClose: () -> Unit,
    onPlaceCall: (String) -> Unit
) {
    var inputNumber by remember { mutableStateOf("") }
    val keys = listOf(
        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
        listOf("*" to "", "0" to "+", "#" to "")
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .clickable(
                interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) { }
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Add Call (Conference)",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "Cancel",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF007AFF),
                    modifier = Modifier
                        .clickable { onClose() }
                        .padding(8.dp)
                )
            }

            // Display dialed number
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = inputNumber.ifEmpty { "Enter Number" },
                    fontSize = if (inputNumber.isEmpty()) 20.sp else 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (inputNumber.isEmpty()) TextSecondary else TextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                if (inputNumber.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Backspace,
                        contentDescription = "Backspace",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(28.dp)
                            .clickable {
                                inputNumber = inputNumber.dropLast(1)
                            }
                    )
                }
            }

            // Dialpad grid
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                for (row in keys) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for ((digit, sub) in row) {
                            DtmfKeyButton(
                                digit = digit,
                                subtext = sub,
                                onPress = {
                                    inputNumber += digit
                                },
                                onRelease = {}
                            )
                        }
                    }
                }
            }

            // Green Call Button
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(if (inputNumber.isNotBlank()) CallAcceptGreen else Color.DarkGray)
                    .clickable(enabled = inputNumber.isNotBlank()) {
                        onPlaceCall(inputNumber)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Call,
                    contentDescription = "Call",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

@Composable
private fun DtmfKeypadOverlay(
    onClose: () -> Unit,
    onKeyPress: (Char) -> Unit,
    onKeyRelease: () -> Unit
) {
    val keys = listOf(
        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
        listOf("*" to "", "0" to "+", "#" to "")
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .clickable(
                interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) { }
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = "Hide",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF007AFF),
                    modifier = Modifier
                        .clickable { onClose() }
                        .padding(8.dp)
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                for (row in keys) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for ((digit, sub) in row) {
                            DtmfKeyButton(
                                digit = digit,
                                subtext = sub,
                                onPress = { onKeyPress(digit[0]) },
                                onRelease = onKeyRelease
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
private fun DtmfKeyButton(
    digit: String,
    subtext: String,
    onPress: () -> Unit,
    onRelease: () -> Unit
) {
    val scope = rememberCoroutineScope()
    Box(
        modifier = Modifier
            .size(76.dp)
            .clip(CircleShape)
            .background(GlassSurface)
            .border(1.dp, GlassBorder, CircleShape)
            .clickable {
                scope.launch {
                    onPress()
                    delay(150L)
                    onRelease()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = digit,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            if (subtext.isNotEmpty()) {
                Text(
                    text = subtext,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}

private fun formatCallDuration(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return String.format("%02d:%02d", m, s)
}

@Composable
private fun GlassmorphicCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String? = null,
    size: androidx.compose.ui.unit.Dp = 76.dp,
    containerColor: Color = Color(0xFF2C2C2E),
    iconTint: Color = Color.White,
    isSelected: Boolean = false,
    onClick: () -> Unit
) {
    // iPhone call buttons: flat gray circle, white circle with a dark icon when switched on.
    val bg = if (isSelected) Color.White else containerColor
    val fg = if (isSelected) Color.Black else iconTint
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(bg)
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(size * 0.42f)
            )
        }
        if (label != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = label, fontSize = 13.sp, color = Color.White)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Phone-style live call screen: big name, "SIM 1 Ringing" status, 3x2 button grid, keypad / end / audio row.
// ---------------------------------------------------------------------------------------------
@Composable
private fun StockCallLayout(
    name: String,
    registeredName: String?,
    tag: CallerTag?,
    number: String,
    showNumber: Boolean,
    simName: String,
    state: CallScreeningState,
    isConnecting: Boolean,
    durationSeconds: Int,
    isHd: Boolean,
    isWifi: Boolean,
    isMuted: Boolean,
    isHold: Boolean,
    isRecording: Boolean,
    recordingSeconds: Int,
    canConference: Boolean,
    hasMultipleCalls: Boolean,
    participantCount: Int,
    onManageConference: () -> Unit,
    endReason: String?,
    muteNotice: String?,
    onToggleMute: () -> Unit,
    onToggleKeypad: () -> Unit,
    onToggleHold: () -> Unit,
    onAddCall: () -> Unit,
    onMergeCalls: () -> Unit,
    onSwapCalls: () -> Unit,
    onToggleRecord: () -> Unit,
    onEndCall: () -> Unit
) {
    val context = LocalContext.current
    val isActive = state == CallScreeningState.ACTIVE_CALL
    val isDialing = state == CallScreeningState.OUTGOING_DIALING
    var showNotes by remember { mutableStateOf(false) }
    var noteText by remember { mutableStateOf("") }

    val statusText = when (state) {
        CallScreeningState.OUTGOING_DIALING -> "$simName " + if (isConnecting) "Connecting…" else "Calling…"
        CallScreeningState.ACTIVE_CALL -> if (isHold) "$simName On Hold" else "$simName  " + formatCallDuration(durationSeconds)
        CallScreeningState.DISCONNECTED -> "Call Ended"
        else -> ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(88.dp))

        Text(
            text = name,
            fontSize = if (name.length > 20) 36.sp else 46.sp,
            lineHeight = 1.15.em, // the theme's body line height is far too small here and made two lines overlap
            fontWeight = FontWeight.Normal,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(8.dp))

        tag?.let {
            CallerTagChip(it, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(6.dp))
        }
        if (!registeredName.isNullOrBlank()) {
            Text(text = "($registeredName)", fontSize = 20.sp, color = Color(0xFFD1D1D6), textAlign = TextAlign.Center)
        }
        if (showNumber && number.isNotBlank()) {
            Text(text = number, fontSize = 18.sp, color = Color(0xFF8E8E93), textAlign = TextAlign.Center)
        }
        Spacer(modifier = Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            if ((isHd || isWifi) && state != CallScreeningState.DISCONNECTED) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFE5E5EA))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = if (isWifi) "Wi-Fi" else "HD",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(text = statusText, fontSize = 22.sp, color = if (isHold) Color(0xFFFF9500) else Color.White)
        }

        if (participantCount > 0 && state == CallScreeningState.ACTIVE_CALL) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF2C2C2E))
                    .clickable { onManageConference() }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Manage conference ($participantCount people)", fontSize = 15.sp, color = Color(0xFF0A84FF))
            }
        }

        if (isRecording) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(CallEndRed))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Recording  " + formatCallDuration(recordingSeconds),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = CallEndRed
                )
            }
        }
        val notice: Pair<String, Color>? = when {
            state == CallScreeningState.DISCONNECTED && endReason != null -> endReason to Color(0xFFFF6B6B)
            state != CallScreeningState.DISCONNECTED && muteNotice != null ->
                muteNotice to (if (isMuted) Color(0xFFFF9500) else Color(0xFF34C759))
            else -> null
        }
        if (notice != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = notice.first,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = notice.second,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        // Row 1: Notes, Add call (Merge), Mute
        Row(modifier = Modifier.fillMaxWidth()) {
            StockButton(Icons.Outlined.Description, "Notes", Modifier.weight(1f)) { showNotes = true }
            if (canConference) {
                StockButton(Icons.Default.CallMerge, "Merge", Modifier.weight(1f), tint = Color(0xFF34C759)) { onMergeCalls() }
            } else {
                StockButton(Icons.Outlined.AddCircleOutline, "Add call", Modifier.weight(1f), enabled = isActive) { onAddCall() }
            }
            StockButton(
                icon = if (isMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                label = "Mute",
                modifier = Modifier.weight(1f),
                enabled = isActive,
                tint = if (isMuted) Color(0xFFFF9500) else Color.White
            ) { onToggleMute() }
        }
        Spacer(modifier = Modifier.height(22.dp))
        // Row 2: Record, Video call, Hold
        Row(modifier = Modifier.fillMaxWidth()) {
            StockButton(
                icon = if (isRecording) Icons.Default.Stop else Icons.Outlined.RadioButtonChecked,
                label = if (isRecording) "Stop" else "Record",
                modifier = Modifier.weight(1f),
                enabled = isActive,
                tint = if (isRecording) CallEndRed else Color.White
            ) { onToggleRecord() }
            StockButton(Icons.Outlined.Videocam, "Video call", Modifier.weight(1f), enabled = false) {}
            StockButton(
                icon = if (isHold) Icons.Outlined.PlayCircle else Icons.Outlined.PauseCircle,
                label = if (isHold) "Unhold" else "Hold",
                modifier = Modifier.weight(1f),
                enabled = isActive,
                tint = if (isHold) Color(0xFFFF9500) else Color.White
            ) { onToggleHold() }
        }

        if (hasMultipleCalls) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF2C2C2E))
                        .clickable { onSwapCalls() }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.SwapCalls, contentDescription = "Swap calls", tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Swap calls", fontSize = 14.sp, color = Color.White)
                }
                if (canConference) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF34C759))
                            .clickable { onMergeCalls() }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CallMerge, contentDescription = "Merge calls", tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Merge calls", fontSize = 14.sp, color = Color.White)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(44.dp))

        // Bottom row: keypad, end call, audio output
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 28.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Dialpad,
                    contentDescription = "Keypad",
                    tint = if (isActive) Color.White else Color(0xFF5A5A5E),
                    modifier = Modifier
                        .size(34.dp)
                        .clickable(enabled = isActive) { onToggleKeypad() }
                )
            }
            Box(
                modifier = Modifier
                    .size(width = 92.dp, height = 70.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xFFF2554F))
                    .clickable { onEndCall() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CallEnd,
                    contentDescription = "End call",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                AudioRouteButton(plain = true)
            }
        }
    }

    if (showNotes) {
        AlertDialog(
            onDismissRequest = { showNotes = false },
            title = { Text("Call note") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = { Text("Write a note about this call") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (noteText.isNotBlank()) {
                        CallNotes.save(context, number, name, noteText.trim())
                        android.widget.Toast.makeText(context, "Note saved", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    noteText = ""
                    showNotes = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showNotes = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun StockButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    val c = if (enabled) tint else Color(0xFF5A5A5E)
    Column(
        modifier = modifier.clickable(enabled = enabled) { onClick() }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = c, modifier = Modifier.size(40.dp))
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, fontSize = 17.sp, color = c)
    }
}

@Composable
private fun WaitingCallBanner(
    info: WaitingCallInfo,
    onHoldAndAnswer: () -> Unit,
    onEndAndAnswer: () -> Unit,
    onDecline: () -> Unit,
    onMessage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .statusBarsPadding()
            .padding(10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF1C1C1E))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Incoming call", fontSize = 13.sp, color = Color(0xFF8E8E93))
            info.tag?.let { CallerTagChip(it, Modifier.padding(start = 8.dp)) }
        }
        Text(info.name ?: info.number, fontSize = 22.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
        if (!info.registeredName.isNullOrBlank()) Text("(" + info.registeredName + ")", fontSize = 15.sp, color = Color(0xFFD1D1D6))
        if (info.name != null) Text(info.number, fontSize = 14.sp, color = Color(0xFF8E8E93))
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WaitingButton("Hold & answer", Color(0xFF34C759), Modifier.weight(1f), onHoldAndAnswer)
            WaitingButton("End & answer", Color(0xFFFF9F0A), Modifier.weight(1f), onEndAndAnswer)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WaitingButton("Decline", Color(0xFFFF3B30), Modifier.weight(1f), onDecline)
            WaitingButton("Message", Color(0xFF3A3A3C), Modifier.weight(1f), onMessage)
        }
    }
}

@Composable
private fun WaitingButton(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color)
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 15.sp, color = Color.White, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun ConferenceScreen(participants: List<Participant>, onClose: () -> Unit) {
    androidx.activity.compose.BackHandler { onClose() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) { }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Conference (" + participants.size + ")", fontSize = 24.sp, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("Done", fontSize = 18.sp, color = Color(0xFF0A84FF), modifier = Modifier.clickable { onClose() }.padding(8.dp))
        }
        participants.forEach { p ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1C1C1E))
                    .padding(16.dp)
            ) {
                Text(p.name, fontSize = 19.sp, color = Color.White, fontWeight = FontWeight.Medium)
                if (p.number.isNotBlank() && p.number != p.name) Text(p.number, fontSize = 14.sp, color = Color(0xFF8E8E93))
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (p.canSeparate) {
                        WaitingButton("Talk privately", Color(0xFF3A3A3C), Modifier.weight(1f)) {
                            TelecomCallManager.separateParticipant(p)
                            onClose()
                        }
                    }
                    WaitingButton("Remove", Color(0xFFFF3B30), Modifier.weight(1f)) { TelecomCallManager.dropParticipant(p) }
                }
            }
        }
        if (participants.any { !it.canSeparate }) {
            Text(
                "Your carrier doesn't allow talking privately with some participants.",
                fontSize = 13.sp,
                color = Color(0xFF8E8E93),
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}

@Composable
private fun QuickReplyDialog(replies: List<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Decline with message") },
        text = {
            Column {
                if (!custom) {
                    replies.forEach { r ->
                        TextButton(onClick = { onPick(r) }, modifier = Modifier.fillMaxWidth()) {
                            Text(r, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    TextButton(onClick = { custom = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Custom message…", modifier = Modifier.fillMaxWidth(), color = Color(0xFF0A84FF))
                    }
                } else {
                    androidx.compose.material3.OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text("Type a message") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (custom) TextButton(onClick = { if (text.isNotBlank()) onPick(text.trim()) }) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
