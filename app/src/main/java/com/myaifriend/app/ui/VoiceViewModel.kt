package com.myaifriend.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myaifriend.app.audio.AudioEngine
import com.myaifriend.app.network.GeminiLiveClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VoiceState {
    IDLE,
    CONNECTING,
    LISTENING,
    SPEAKING,
    RECONNECTING,
    ERROR,
}

data class VoiceUiState(
    val state: VoiceState = VoiceState.IDLE,
    val isActive: Boolean = false,
    val isMuted: Boolean = false,
    val coachMode: Boolean = true,
    val detectedLanguage: String? = null,
    val errorMessage: String? = null,
    val inputLevel: Float = 0f,
    val outputLevel: Float = 0f,
    val durationSec: Int = 0,
    val retryCount: Int = 0,
)

class VoiceViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(VoiceUiState())
    val uiState: StateFlow<VoiceUiState> = _uiState.asStateFlow()

    private var liveClient: GeminiLiveClient? = null
    private var timerJob: Job? = null
    private var reconnectJob: Job? = null
    private var shouldReconnect = false
    private val maxRetries = 4

    private val audioEngine = AudioEngine(
        scope = viewModelScope,
        onMicPcmBase64 = { base64 ->
            liveClient?.sendPcmAudio(base64)
        },
        onInputLevel = { level ->
            _uiState.update { it.copy(inputLevel = level) }
        },
        onOutputLevel = { level ->
            _uiState.update { it.copy(outputLevel = level) }
        },
    )

    fun startConversation() {
        if (_uiState.value.isActive) return
        shouldReconnect = true
        _uiState.update {
            it.copy(
                state = VoiceState.CONNECTING,
                isActive = true,
                isMuted = false,
                detectedLanguage = null,
                errorMessage = null,
                durationSec = 0,
                retryCount = 0,
            )
        }
        audioEngine.isMuted = false
        audioEngine.start()
        connectSocket()
        startTimer()
    }

    fun endConversation() {
        shouldReconnect = false
        reconnectJob?.cancel()
        timerJob?.cancel()
        liveClient?.close()
        liveClient = null
        audioEngine.stop()
        _uiState.update {
            it.copy(
                state = VoiceState.IDLE,
                isActive = false,
                isMuted = false,
                detectedLanguage = null,
                errorMessage = null,
                inputLevel = 0f,
                outputLevel = 0f,
                durationSec = 0,
                retryCount = 0,
            )
        }
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        audioEngine.isMuted = next
        _uiState.update { it.copy(isMuted = next) }
    }

    fun interrupt() {
        audioEngine.flushPlayback()
        _uiState.update {
            if (it.isActive) it.copy(state = VoiceState.LISTENING, outputLevel = 0f) else it
        }
    }

    fun setCoachMode(enabled: Boolean) {
        _uiState.update { it.copy(coachMode = enabled) }
    }

    fun onPermissionDenied() {
        _uiState.update {
            it.copy(
                state = VoiceState.ERROR,
                isActive = false,
                errorMessage = "Microphone permission is required for voice conversations.",
            )
        }
    }

    private fun connectSocket() {
        liveClient?.close()
        val coach = _uiState.value.coachMode
        val client = GeminiLiveClient(
            voiceName = "Zephyr",
            coachMode = coach,
            onReady = {
                _uiState.update {
                    it.copy(
                        state = VoiceState.LISTENING,
                        errorMessage = null,
                        retryCount = 0,
                    )
                }
            },
            onAudioChunk = { base64 ->
                _uiState.update {
                    if (it.state != VoiceState.SPEAKING) it.copy(state = VoiceState.SPEAKING) else it
                }
                audioEngine.playPcmBase64(base64)
            },
            onInterrupted = {
                audioEngine.flushPlayback()
                _uiState.update {
                    if (it.isActive) it.copy(state = VoiceState.LISTENING) else it
                }
            },
            onTurnComplete = {
                _uiState.update {
                    if (it.isActive) it.copy(state = VoiceState.LISTENING, outputLevel = 0f) else it
                }
            },
            onLanguageDetected = { lang ->
                _uiState.update { it.copy(detectedLanguage = lang) }
            },
            onError = { message, retryable ->
                if (!retryable) {
                    shouldReconnect = false
                    audioEngine.stop()
                    timerJob?.cancel()
                    _uiState.update {
                        it.copy(
                            state = VoiceState.ERROR,
                            isActive = false,
                            errorMessage = message,
                        )
                    }
                } else {
                    _uiState.update { it.copy(errorMessage = message) }
                }
            },
            onClosed = { unexpected ->
                if (unexpected && shouldReconnect) {
                    scheduleReconnect()
                }
            },
        )
        liveClient = client
        client.connect()
    }

    private fun scheduleReconnect() {
        val nextAttempt = _uiState.value.retryCount + 1
        if (nextAttempt > maxRetries) {
            shouldReconnect = false
            audioEngine.stop()
            timerJob?.cancel()
            _uiState.update {
                it.copy(
                    state = VoiceState.ERROR,
                    isActive = false,
                    errorMessage = "Could not reconnect. Tap Start to try again.",
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                state = VoiceState.RECONNECTING,
                retryCount = nextAttempt,
                errorMessage = "Connection dropped. Reconnecting...",
            )
        }
        val backoffMs = (1000L shl (nextAttempt - 1)).coerceAtMost(8000L)
        reconnectJob?.cancel()
        reconnectJob = viewModelScope.launch {
            delay(backoffMs)
            if (shouldReconnect) {
                connectSocket()
            }
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _uiState.update {
                    if (it.isActive && it.state != VoiceState.ERROR) {
                        it.copy(durationSec = it.durationSec + 1)
                    } else {
                        it
                    }
                }
            }
        }
    }

    override fun onCleared() {
        endConversation()
        super.onCleared()
    }
}
