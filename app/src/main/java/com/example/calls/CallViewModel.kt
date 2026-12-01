package com.example.calls

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.firebase.CallSession
import com.example.firebase.CallStatus
import com.example.firebase.CallType
import com.example.firebase.UiState
import com.example.firebase.UserProfile
import com.example.firebase.unwrapFirestoreMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.webrtc.PeerConnection
import org.webrtc.SurfaceViewRenderer

data class ActiveCallUiState(
    val activeCall: CallSession? = null,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val durationSeconds: Long = 0L,
    val connectionLabel: String = "Connecting...",
    val errorMessage: String? = null
)

class CallViewModel(
    private val context: Context,
    private val currentUserId: String,
    private val repository: CallRepository = CallRepository()
) : ViewModel() {

    val callHistoryState: StateFlow<UiState<List<CallSession>>> = repository.observeCallsForUser(currentUserId)
        .map<List<CallSession>, UiState<List<CallSession>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException && error.cause == null) throw error
            emit(UiState.Error(error.unwrapFirestoreMessage("Failed to load call history")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _activeCallUi = MutableStateFlow(ActiveCallUiState())
    val activeCallUi: StateFlow<ActiveCallUiState> = _activeCallUi.asStateFlow()

    private var webRtcClient: WebRtcClient? = null
    private var callObserverJob: Job? = null
    private var iceObserverJob: Job? = null
    private var timerJob: Job? = null
    private val processedCandidateIds = mutableSetOf<String>()

    fun startOutgoingCall(caller: UserProfile, callee: UserProfile, callType: CallType, onCallCreated: (String) -> Unit) {
        cleanupRtc()
        val client = createClient()
        webRtcClient = client
        client.initialize(isVideoCall = callType == CallType.VIDEO)
        _activeCallUi.update {
            ActiveCallUiState(
                isSpeakerOn = callType == CallType.VIDEO,
                connectionLabel = "Calling ${callee.displayName}..."
            )
        }
        client.createOffer(
            onSdpReady = { offerSdp ->
                viewModelScope.launch {
                    repository.createOutgoingCall(caller, callee, callType, offerSdp)
                        .onSuccess { callId ->
                            observeActiveCall(callId)
                            onCallCreated(callId)
                        }
                        .onFailure { e ->
                            _activeCallUi.update { it.copy(errorMessage = e.localizedMessage) }
                        }
                }
            },
            onError = { err ->
                _activeCallUi.update { it.copy(errorMessage = err) }
            }
        )
    }

    fun observeIncomingOrActiveCall(callId: String) {
        if (_activeCallUi.value.activeCall?.id == callId && callObserverJob?.isActive == true) return
        observeActiveCall(callId)
    }

    fun acceptIncomingCall(call: CallSession) {
        cleanupRtc()
        val isVideo = call.callType == CallType.VIDEO.name
        val client = createClient()
        webRtcClient = client
        client.initialize(isVideoCall = isVideo)
        _activeCallUi.update {
            ActiveCallUiState(
                activeCall = call,
                isSpeakerOn = isVideo,
                connectionLabel = "Connecting..."
            )
        }
        client.handleOfferAndCreateAnswer(
            offerSdp = call.offerSdp,
            onAnswerReady = { answerSdp ->
                viewModelScope.launch {
                    repository.answerCall(call.id, answerSdp)
                    observeActiveCall(call.id)
                }
            },
            onError = { err ->
                _activeCallUi.update { it.copy(errorMessage = err) }
            }
        )
    }

    fun declineIncomingCall(callId: String) {
        viewModelScope.launch {
            repository.endOrDeclineCall(callId, CallStatus.DECLINED, 0L)
            cleanupAll()
        }
    }

    fun endCurrentCall() {
        val call = _activeCallUi.value.activeCall ?: return
        val duration = _activeCallUi.value.durationSeconds
        val finalStatus = if (call.status == CallStatus.RINGING.name && call.callerId == currentUserId) {
            CallStatus.MISSED
        } else {
            CallStatus.ENDED
        }
        viewModelScope.launch {
            repository.endOrDeclineCall(call.id, finalStatus, duration)
            cleanupAll()
        }
    }

    fun toggleMute() {
        val next = !_activeCallUi.value.isMuted
        webRtcClient?.setMuted(next)
        _activeCallUi.update { it.copy(isMuted = next) }
    }

    fun toggleSpeaker() {
        val next = !_activeCallUi.value.isSpeakerOn
        webRtcClient?.setSpeakerphone(next)
        _activeCallUi.update { it.copy(isSpeakerOn = next) }
    }

    fun switchCamera() {
        webRtcClient?.switchCamera()
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        webRtcClient?.attachLocalRenderer(renderer)
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        webRtcClient?.attachRemoteRenderer(renderer)
    }

    private fun createClient(): WebRtcClient {
        return WebRtcClient(
            context = context.applicationContext,
            onLocalIceCandidate = { candidate ->
                val call = _activeCallUi.value.activeCall ?: return@WebRtcClient
                viewModelScope.launch {
                    repository.addIceCandidate(
                        callId = call.id,
                        participantUids = call.participantUids,
                        sdpMid = candidate.sdpMid ?: "0",
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        candidate = candidate.sdp
                    )
                }
            },
            onRemoteVideoTrack = {},
            onConnectionStateChanged = { state ->
                val label = when (state) {
                    PeerConnection.PeerConnectionState.CONNECTED -> "Connected"
                    PeerConnection.PeerConnectionState.CONNECTING -> "Connecting..."
                    PeerConnection.PeerConnectionState.FAILED -> "Connection failed"
                    PeerConnection.PeerConnectionState.DISCONNECTED -> "Reconnecting..."
                    PeerConnection.PeerConnectionState.CLOSED -> "Call ended"
                    else -> "Ringing..."
                }
                _activeCallUi.update { it.copy(connectionLabel = label) }
                if (state == PeerConnection.PeerConnectionState.CONNECTED) {
                    startDurationTimer()
                }
            }
        )
    }

    private fun observeActiveCall(callId: String) {
        callObserverJob?.cancel()
        iceObserverJob?.cancel()
        processedCandidateIds.clear()

        callObserverJob = viewModelScope.launch {
            repository.observeCall(callId).collect { call ->
                if (call == null) return@collect
                _activeCallUi.update { state ->
                    val label = when (call.status) {
                        CallStatus.RINGING.name -> if (call.callerId == currentUserId) "Ringing..." else "Incoming Call"
                        CallStatus.ACTIVE.name -> if (state.durationSeconds > 0) "Connected" else "In Call"
                        CallStatus.DECLINED.name -> "Declined"
                        CallStatus.MISSED.name -> "Missed"
                        CallStatus.ENDED.name -> "Ended"
                        else -> state.connectionLabel
                    }
                    state.copy(activeCall = call, connectionLabel = label)
                }
                if (call.status == CallStatus.ACTIVE.name && call.answerSdp.isNotBlank()) {
                    webRtcClient?.applyRemoteAnswer(call.answerSdp)
                    startDurationTimer()
                }
                if (call.status in listOf(CallStatus.ENDED.name, CallStatus.DECLINED.name, CallStatus.MISSED.name)) {
                    cleanupRtc()
                }
            }
        }

        iceObserverJob = viewModelScope.launch {
            repository.observeIceCandidates(callId, currentUserId).collect { list ->
                list.forEach { rec ->
                    if (rec.senderId != currentUserId && processedCandidateIds.add(rec.id)) {
                        webRtcClient?.addRemoteIceCandidate(
                            sdpMid = rec.sdpMid,
                            sdpMLineIndex = rec.sdpMLineIndex.toInt(),
                            candidate = rec.candidate
                        )
                    }
                }
            }
        }
    }

    private fun startDurationTimer() {
        if (timerJob?.isActive == true) return
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _activeCallUi.update { it.copy(durationSeconds = it.durationSeconds + 1L) }
            }
        }
    }

    private fun cleanupRtc() {
        timerJob?.cancel()
        timerJob = null
        webRtcClient?.release()
        webRtcClient = null
    }

    private fun cleanupAll() {
        callObserverJob?.cancel()
        iceObserverJob?.cancel()
        cleanupRtc()
        _activeCallUi.value = ActiveCallUiState()
    }

    override fun onCleared() {
        super.onCleared()
        cleanupAll()
    }

    class Factory(
        private val context: Context,
        private val currentUserId: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CallViewModel(context.applicationContext, currentUserId) as T
        }
    }
}
