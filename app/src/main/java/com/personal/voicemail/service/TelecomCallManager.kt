package com.personal.voicemail.service

import com.personal.voicemail.data.CallerTag
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.VideoProfile
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Observable UI state and call control dispatcher bridging VoicemailInCallService
 * with InCallScreen.kt and Jetpack Compose.
 */
/** One person inside a conference call. */
data class Participant(
    val call: Call,
    val name: String,
    val number: String,
    val canSeparate: Boolean,
    val canDrop: Boolean
)

/** A second incoming call that arrived while another call is in progress (call waiting). */
data class WaitingCallInfo(
    val call: Call,
    val name: String?,
    val registeredName: String?,
    val number: String,
    val tag: CallerTag? = null
)

object TelecomCallManager {

    private const val TAG = "TelecomCallManager"

    enum class CallScreeningState {
        IDLE,
        INCOMING_RINGING,
        OUTGOING_DIALING,
        SCREENING_ANSWERING,
        SCREENING_GREETING,
        SCREENING_LIVE_VOICEMAIL,
        ACTIVE_CALL,
        DISCONNECTED
    }

    private val scope = CoroutineScope(Dispatchers.Main)
    private var durationTimerJob: Job? = null

    var currentInCallService: VoicemailInCallService? = null
    var currentCall: Call? = null
    private val allCalls = mutableListOf<Call>()

    private val _screeningState = MutableStateFlow(CallScreeningState.IDLE)
    val screeningState: StateFlow<CallScreeningState> = _screeningState.asStateFlow()

    private val _callerName = MutableStateFlow<String?>(null)
    val callerName: StateFlow<String?> = _callerName.asStateFlow()

    private val _registeredName = MutableStateFlow<String?>(null)
    val registeredName: StateFlow<String?> = _registeredName.asStateFlow()

    private val _callerTag = MutableStateFlow<CallerTag?>(null)
    val callerTag: StateFlow<CallerTag?> = _callerTag.asStateFlow()

    private val _phoneNumber = MutableStateFlow("")
    val phoneNumber: StateFlow<String> = _phoneNumber.asStateFlow()

    private val _simDisplayName = MutableStateFlow("SIM 1")
    val simDisplayName: StateFlow<String> = _simDisplayName.asStateFlow()

    private val _simSlotIndex = MutableStateFlow(0)
    val simSlotIndex: StateFlow<Int> = _simSlotIndex.asStateFlow()

    private val _callDurationSeconds = MutableStateFlow(0)
    val callDurationSeconds: StateFlow<Int> = _callDurationSeconds.asStateFlow()

    private val _isMicrophoneMuted = MutableStateFlow(false)
    val isMicrophoneMuted: StateFlow<Boolean> = _isMicrophoneMuted.asStateFlow()

    private val _isOnHold = MutableStateFlow(false)
    val isOnHold: StateFlow<Boolean> = _isOnHold.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _isScreeningSpeakerOn = MutableStateFlow(false)
    val isScreeningSpeakerOn: StateFlow<Boolean> = _isScreeningSpeakerOn.asStateFlow()

    private val _currentAudioRoute = MutableStateFlow(CallAudioState.ROUTE_EARPIECE)
    val currentAudioRoute: StateFlow<Int> = _currentAudioRoute.asStateFlow()

    /** Bitmask of outputs the phone currently offers (earpiece, speaker, wired headset, Bluetooth). */
    private val _supportedRouteMask = MutableStateFlow(CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER)
    val supportedRouteMask: StateFlow<Int> = _supportedRouteMask.asStateFlow()

    /** Why the last call ended (null when the user simply hung up). Shown on the "Call Ended" screen. */
    private val _endReason = MutableStateFlow<String?>(null)
    val endReason: StateFlow<String?> = _endReason.asStateFlow()

    /** True while an outgoing call is still being set up, before the network starts dialing. */
    private val _isConnecting = MutableStateFlow(false)
    val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    @Volatile var userEndedCall = false
    @Volatile var callWasConnected = false

    fun setConnecting(value: Boolean) { _isConnecting.value = value }

    fun markCallConnected() { callWasConnected = true }

    /** Turns Android's disconnect cause into a plain message. Returns null for a normal hang-up by the user. */
    fun setEndReasonFrom(cause: DisconnectCause?, airplaneMode: Boolean) {
        if (cause == null) return
        val reason = (cause.reason ?: "").uppercase()
        val label = cause.label?.toString()?.takeIf { it.isNotBlank() }
        Log.i(TAG, "Disconnect cause: code=${cause.code}, reason=${cause.reason}, label=$label, wasConnected=$callWasConnected, userEnded=$userEndedCall")
        val networkHint = listOf("NETWORK", "SIGNAL", "SERVICE", "RADIO", "LOST", "DROP", "TIMEOUT", "IMS", "UNREACH", "OUT_OF")
            .any { reason.contains(it) }
        val message: String? = when (cause.code) {
            DisconnectCause.LOCAL -> if (userEndedCall) null else if (callWasConnected) "Call ended" else null
            DisconnectCause.REMOTE ->
                if (callWasConnected) {
                    if (networkHint) "Call dropped - network problem" else "Call ended by the other person"
                } else "The other person declined or ended the call"
            DisconnectCause.MISSED -> "No answer"
            DisconnectCause.REJECTED -> "Call declined"
            DisconnectCause.BUSY -> "Number is busy"
            DisconnectCause.RESTRICTED -> "Call not allowed (restricted number or service)"
            DisconnectCause.CANCELED -> if (userEndedCall) null else "Call cancelled"
            DisconnectCause.ANSWERED_ELSEWHERE -> "Answered on another device"
            DisconnectCause.CALL_PULLED -> "Call moved to another device"
            DisconnectCause.ERROR, DisconnectCause.OTHER, DisconnectCause.UNKNOWN ->
                when {
                    airplaneMode -> "Call failed - airplane mode is on"
                    callWasConnected -> "Call dropped - network problem" + (label?.let { " ($it)" } ?: "")
                    networkHint -> "Call failed - no network signal"
                    userEndedCall -> null
                    else -> "Call failed" + (label?.let { " - $it" } ?: "")
                }
            else -> null
        }
        _endReason.value = message
    }

    private val _isHdCall = MutableStateFlow(false)
    val isHdCall: StateFlow<Boolean> = _isHdCall.asStateFlow()
    private val _isWifiCall = MutableStateFlow(false)
    val isWifiCall: StateFlow<Boolean> = _isWifiCall.asStateFlow()

    fun setCallProperties(hd: Boolean, wifi: Boolean) {
        _isHdCall.value = hd
        _isWifiCall.value = wifi
    }

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    private var recordingTimerJob: Job? = null

    fun setRecording(recording: Boolean) {
        _isRecording.value = recording
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        _recordingSeconds.value = 0
        if (recording) {
            recordingTimerJob = scope.launch {
                while (isActive) {
                    delay(1000L)
                    _recordingSeconds.value = _recordingSeconds.value + 1
                }
            }
        }
    }

    fun toggleRecording() {
        currentInCallService?.toggleCallRecording()
    }

    private val _participants = MutableStateFlow<List<Participant>>(emptyList())
    val participants: StateFlow<List<Participant>> = _participants.asStateFlow()

    private val _waiting = MutableStateFlow<WaitingCallInfo?>(null)
    val waiting: StateFlow<WaitingCallInfo?> = _waiting.asStateFlow()

    fun setParticipants(list: List<Participant>) { _participants.value = list }
    fun setWaiting(info: WaitingCallInfo?) { _waiting.value = info }

    private val defaultQuickReplies = listOf(
        "Can't talk now. What's up?",
        "I'll call you right back.",
        "I'll call you later.",
        "Can't talk now. Call me later?"
    )

    /** Decline messages: the phone's own list if it has one, otherwise common defaults. */
    fun quickReplies(call: Call? = currentCall): List<String> =
        call?.cannedTextResponses?.filterNotNull()?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() } ?: defaultQuickReplies

    fun declineWithMessage(text: String) {
        val call = currentCall ?: return
        try { call.reject(true, text) } catch (t: Throwable) { Log.e(TAG, "Decline with message failed", t) }
    }

    // ---- Call waiting ----
    fun holdAndAnswerWaiting() {
        val w = _waiting.value ?: return
        try {
            allCalls.firstOrNull { it !== w.call && it.parent == null && it.state == Call.STATE_ACTIVE }?.hold()
            w.call.answer(VideoProfile.STATE_AUDIO_ONLY)
        } catch (t: Throwable) { Log.e(TAG, "Hold and answer failed", t) }
    }

    fun endAndAnswerWaiting() {
        val w = _waiting.value ?: return
        try {
            userEndedCall = true
            allCalls.filter { it !== w.call && it.parent == null }.forEach { it.disconnect() }
            w.call.answer(VideoProfile.STATE_AUDIO_ONLY)
        } catch (t: Throwable) { Log.e(TAG, "End and answer failed", t) }
    }

    fun declineWaiting(message: String? = null) {
        val w = _waiting.value ?: return
        try {
            if (message != null) w.call.reject(true, message) else w.call.reject(false, null)
        } catch (t: Throwable) { Log.e(TAG, "Decline waiting call failed", t) }
        _waiting.value = null
    }

    // ---- Conference management ----
    fun separateParticipant(p: Participant) {
        try { p.call.splitFromConference() } catch (t: Throwable) { Log.e(TAG, "Separate failed", t) }
    }

    fun dropParticipant(p: Participant) {
        try { p.call.disconnect() } catch (t: Throwable) { Log.e(TAG, "Drop participant failed", t) }
    }

    private val _canConference = MutableStateFlow(false)
    val canConference: StateFlow<Boolean> = _canConference.asStateFlow()

    private val _hasMultipleCalls = MutableStateFlow(false)
    val hasMultipleCalls: StateFlow<Boolean> = _hasMultipleCalls.asStateFlow()

    fun updateCall(
        call: Call?,
        name: String?,
        registeredName: String? = null,
        tag: CallerTag? = null,
        number: String,
        simName: String,
        simSlot: Int,
        state: CallScreeningState
    ) {
        if (call !== currentCall) {
            userEndedCall = false
            callWasConnected = false
            _endReason.value = null
        }
        _isConnecting.value = call?.state == Call.STATE_CONNECTING
        currentCall = call
        _callerName.value = name
        _registeredName.value = registeredName
        _callerTag.value = tag
        _phoneNumber.value = number
        _simDisplayName.value = simName
        _simSlotIndex.value = simSlot
        setScreeningState(state)
    }

    fun updateCallsList(calls: List<Call>) {
        allCalls.clear()
        allCalls.addAll(calls)
        // Conference members and a waiting (ringing) call are not separate "live" calls.
        val live = calls.filter { it.parent == null && it.state != Call.STATE_RINGING }
        _hasMultipleCalls.value = live.size > 1
        _canConference.value = live.count { it.state == Call.STATE_ACTIVE || it.state == Call.STATE_HOLDING } >= 2
    }

    fun setScreeningState(state: CallScreeningState) {
        val previousState = _screeningState.value
        _screeningState.value = state
        // Default to SILENT screening when entering greeting or live voicemail from ringing/answering
        if ((state == CallScreeningState.SCREENING_ANSWERING ||
                    state == CallScreeningState.SCREENING_GREETING) &&
            previousState != CallScreeningState.SCREENING_GREETING &&
            previousState != CallScreeningState.SCREENING_LIVE_VOICEMAIL
        ) {
            _isScreeningSpeakerOn.value = false
        }
        if (state == CallScreeningState.ACTIVE_CALL) {
            startDurationTimer()
        } else if (state == CallScreeningState.IDLE || state == CallScreeningState.DISCONNECTED) {
            stopDurationTimer()
        }
    }

    fun setScreeningSpeakerStateOnly(enabled: Boolean) {
        _isScreeningSpeakerOn.value = enabled
    }

    fun setIsOnHold(onHold: Boolean) {
        _isOnHold.value = onHold
    }

    fun updateAudioState(audioState: CallAudioState?) {
        if (audioState != null) {
            _isMicrophoneMuted.value = audioState.isMuted
            _currentAudioRoute.value = audioState.route
            _supportedRouteMask.value = audioState.supportedRouteMask
            _isSpeakerOn.value = (audioState.route and CallAudioState.ROUTE_SPEAKER) != 0
        }
    }

    fun toggleSpeaker() {
        val currentlySpeaker = _isSpeakerOn.value
        val newRoute = if (currentlySpeaker) CallAudioState.ROUTE_EARPIECE else CallAudioState.ROUTE_SPEAKER
        setAudioRoute(newRoute)
        _isSpeakerOn.value = !currentlySpeaker
    }

    fun setScreeningSpeaker(enabled: Boolean) {
        _isScreeningSpeakerOn.value = enabled
        currentInCallService?.setScreeningSpeakerEnabled(enabled)
    }

    fun answerCallNormally() {
        // If Live Voicemail is already handling the call, answering means "take over": stop the
        // recording and transcription and give the user the live call.
        val service = currentInCallService
        if (service != null && service.isScreeningInProgress()) {
            service.takeOverVoicemailCall()
            return
        }
        currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
        setScreeningState(CallScreeningState.ACTIVE_CALL)
    }

    fun sendToLiveVoicemail() {
        currentInCallService?.triggerLiveVoicemailScreening()
    }

    fun pickUpVoicemail() {
        currentInCallService?.takeOverVoicemailCall()
    }

    fun endCall() {
        Log.i(TAG, "User requested end call.")
        userEndedCall = true
        val call = currentCall ?: return
        try {
            if (call.state == Call.STATE_RINGING) {
                call.reject(false, null)
            } else {
                call.disconnect()
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Error ending/rejecting call: ${t.message}", t)
            runCatching { call.disconnect() }
        }
    }

    fun toggleMute() {
        val callService = currentInCallService ?: return
        val current = _isMicrophoneMuted.value
        callService.setMuted(!current)
        _isMicrophoneMuted.value = !current
    }

    fun toggleHold() {
        val call = currentCall ?: return
        if (_isOnHold.value || call.state == Call.STATE_HOLDING) {
            call.unhold()
            _isOnHold.value = false
        } else {
            call.hold()
            _isOnHold.value = true
        }
    }

    fun mergeConference() {
        val live = allCalls.filter { it.parent == null && (it.state == Call.STATE_ACTIVE || it.state == Call.STATE_HOLDING) }
        val active = live.firstOrNull { it.state == Call.STATE_ACTIVE }
        val held = live.firstOrNull { it.state == Call.STATE_HOLDING }
        if (active != null && held != null) {
            try {
                when {
                    active.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) -> active.mergeConference()
                    held.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) -> held.mergeConference()
                    else -> active.conference(held)
                }
                Log.i(TAG, "Initiated call conference merge.")
            } catch (t: Throwable) {
                Log.e(TAG, "Failed merging calls into conference", t)
            }
        }
    }

    fun swapCalls() {
        val active = allCalls.firstOrNull { it.parent == null && it.state == Call.STATE_ACTIVE }
        val held = allCalls.firstOrNull { it.parent == null && it.state == Call.STATE_HOLDING }
        if (active != null && held != null) {
            try {
                active.hold()
                held.unhold()
                currentCall = held
                Log.i(TAG, "Swapped active and held calls.")
            } catch (t: Throwable) {
                Log.e(TAG, "Error swapping calls", t)
            }
        }
    }

    fun setAudioRoute(route: Int) {
        currentInCallService?.setAudioRoute(route)
        _currentAudioRoute.value = route
        _isSpeakerOn.value = (route and CallAudioState.ROUTE_SPEAKER) != 0
    }

    fun playDtmfTone(digit: Char) {
        currentCall?.playDtmfTone(digit)
    }

    fun stopDtmfTone() {
        currentCall?.stopDtmfTone()
    }

    private fun startDurationTimer() {
        durationTimerJob?.cancel()
        _callDurationSeconds.value = 0
        durationTimerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                _callDurationSeconds.value += 1
            }
        }
    }

    private fun stopDurationTimer() {
        durationTimerJob?.cancel()
        durationTimerJob = null
    }

    fun reset() {
        currentCall = null
        allCalls.clear()
        stopDurationTimer()
        _screeningState.value = CallScreeningState.IDLE
        _callerName.value = null
        _registeredName.value = null
        _callerTag.value = null
        _participants.value = emptyList()
        _waiting.value = null
        _phoneNumber.value = ""
        _callDurationSeconds.value = 0
        _isMicrophoneMuted.value = false
        _isOnHold.value = false
        _isSpeakerOn.value = false
        _isScreeningSpeakerOn.value = false
        _canConference.value = false
        _hasMultipleCalls.value = false
    }
}
