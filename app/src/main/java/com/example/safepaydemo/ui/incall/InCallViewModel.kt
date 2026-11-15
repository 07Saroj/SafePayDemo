package com.example.safepaydemo.ui.incall

import android.app.Application
import android.telecom.Call
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.safepaydemo.model.RiskLevel
import com.example.safepaydemo.telecom.CallManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class InCallViewModel(application: Application) : AndroidViewModel(application) {

    data class InCallUiState(
        val callState: Int = Call.STATE_DISCONNECTED,
        val callerName: String = "",
        val phoneNumber: String = "",
        val isSavedContact: Boolean = false,
        val isCallGuardArmed: Boolean = true,
        val isMuted: Boolean = false,
        val isSpeakerOn: Boolean = false,
        val callDurationSeconds: Long = 0L,
        val riskProbability: Float = 0f,
        val riskLevel: RiskLevel = RiskLevel.SAFE,
        val matchedKeywords: List<String> = emptyList(),
        val transcript: String = "",
        val showTranscriptDemo: Boolean = false,
    )

    private val _uiState = MutableStateFlow(InCallUiState())
    val uiState: StateFlow<InCallUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null

    init {
        viewModelScope.launch {
            CallManager.callState.collect { state ->
                _uiState.update { it.copy(callState = state) }
                if (state == Call.STATE_ACTIVE) {
                    startCallTimer()
                } else if (state == Call.STATE_DISCONNECTED) {
                    onCallEnded()
                }
            }
        }

        viewModelScope.launch {
            CallManager.callerName.collect { name -> _uiState.update { it.copy(callerName = name) } }
        }
        viewModelScope.launch {
            CallManager.phoneNumber.collect { num -> _uiState.update { it.copy(phoneNumber = num) } }
        }
        viewModelScope.launch {
            CallManager.isSavedContact.collect { saved -> _uiState.update { it.copy(isSavedContact = saved) } }
        }
        viewModelScope.launch {
            CallManager.isCallGuardArmed.collect { armed -> _uiState.update { it.copy(isCallGuardArmed = armed) } }
        }
        viewModelScope.launch {
            CallManager.isMuted.collect { muted -> _uiState.update { it.copy(isMuted = muted) } }
        }
        viewModelScope.launch {
            CallManager.isSpeakerOn.collect { spk -> _uiState.update { it.copy(isSpeakerOn = spk) } }
        }

        viewModelScope.launch {
            CallManager.liveRiskProbability.collect { prob -> _uiState.update { it.copy(riskProbability = prob) } }
        }
        viewModelScope.launch {
            CallManager.liveRiskLevel.collect { lvl -> _uiState.update { it.copy(riskLevel = lvl) } }
        }
        viewModelScope.launch {
            CallManager.liveMatchedKeywords.collect { kw -> _uiState.update { it.copy(matchedKeywords = kw) } }
        }
        viewModelScope.launch {
            CallManager.liveTranscript.collect { txt -> _uiState.update { it.copy(transcript = txt) } }
        }
    }

    fun setShowTranscriptDemo(show: Boolean) {
        _uiState.update { it.copy(showTranscriptDemo = show) }
    }

    private fun startCallTimer() {
        if (timerJob != null) return
        timerJob = viewModelScope.launch {
            var seconds = 0L
            while (true) {
                delay(1000)
                seconds++
                _uiState.update { it.copy(callDurationSeconds = seconds) }
            }
        }
    }

    private fun onCallEnded() {
        timerJob?.cancel()
        timerJob = null
    }
}
