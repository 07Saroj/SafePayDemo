package com.example.safepaydemo.ui.incall

import android.app.Application
import android.telecom.Call
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.safepaydemo.data.local.SafePayDatabase
import com.example.safepaydemo.data.local.ScamLogEntity
import com.example.safepaydemo.model.FraudClassifier
import com.example.safepaydemo.model.RiskLevel
import com.example.safepaydemo.model.ScamKeywordMatcher
import com.example.safepaydemo.speech.SpeechEvent
import com.example.safepaydemo.stt.WhisperSpeechCaptureManager
import com.example.safepaydemo.telecom.CallManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    private val app get() = getApplication<Application>()

    private val _uiState = MutableStateFlow(InCallUiState())
    val uiState: StateFlow<InCallUiState> = _uiState.asStateFlow()

    private var speechManager: WhisperSpeechCaptureManager? = null
    private var classifier: FraudClassifier? = null

    private val inferenceRequests = Channel<String>(Channel.CONFLATED)
    private var timerJob: Job? = null

    private var segments = mutableListOf<String>()
    private var currentPartial = ""
    private var maxRiskProbability = 0f
    private var maxRiskLevel = RiskLevel.SAFE
    private val accumulatedMatchedKeywords = mutableSetOf<String>()

    init {
        speechManager = WhisperSpeechCaptureManager(app)

        viewModelScope.launch(Dispatchers.IO) {
            try {
                classifier = FraudClassifier.load(app)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load FraudClassifier", e)
            }
        }

        viewModelScope.launch {
            CallManager.callState.collect { state ->
                _uiState.update { it.copy(callState = state) }
                if (state == Call.STATE_ACTIVE) {
                    startCallTimer()
                    if (_uiState.value.isCallGuardArmed) {
                        startSttInference()
                    }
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

        viewModelScope.launch(Dispatchers.Default) { runInferenceLoop() }

        viewModelScope.launch {
            speechManager?.events?.collect { onSpeechEvent(it) }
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

    private fun startSttInference() {
        speechManager?.start()
    }

    private fun onSpeechEvent(event: SpeechEvent) {
        when (event) {
            is SpeechEvent.Partial -> {
                currentPartial = event.text
                val text = contextWindow(segments, currentPartial)
                _uiState.update { it.copy(transcript = text) }
                inferenceRequests.trySend(text)
            }
            is SpeechEvent.Final -> {
                segments.add(event.text)
                currentPartial = ""
                val text = contextWindow(segments, currentPartial)
                _uiState.update { it.copy(transcript = text) }
                inferenceRequests.trySend(text)
            }
            is SpeechEvent.Failure -> {
                Log.w(TAG, "Speech capture failure: ${event.message}")
            }
        }
    }

    private fun contextWindow(segments: List<String>, partial: String): String {
        val words = ArrayList<String>()
        for (segment in segments) words += segment.split(WHITESPACE)
        words += partial.split(WHITESPACE)
        return words.filter { it.isNotEmpty() }.takeLast(MAX_CONTEXT_WORDS).joinToString(" ")
    }

    private suspend fun runInferenceLoop() {
        for (text in inferenceRequests) {
            val keywordResult = ScamKeywordMatcher.evaluate(text)
            val modelProbability = try {
                classifier?.predict(text) ?: 0f
            } catch (e: Exception) {
                Log.e(TAG, "Inference failed for text: \"$text\"", e)
                0f
            }
            val fusedProbability = maxOf(modelProbability, keywordResult.hotlistRiskScore)
            val level = RiskLevel.fromProbability(fusedProbability)

            if (fusedProbability > maxRiskProbability) {
                maxRiskProbability = fusedProbability
                maxRiskLevel = level
            }
            accumulatedMatchedKeywords.addAll(keywordResult.matchedKeywords)

            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        riskProbability = fusedProbability,
                        riskLevel = level,
                        matchedKeywords = keywordResult.matchedKeywords,
                    )
                }
            }
        }
    }

    private fun onCallEnded() {
        timerJob?.cancel()
        speechManager?.stop(flush = false)
        persistCallLog()
    }

    private fun persistCallLog() {
        val fullTranscript = (segments + currentPartial).filter { it.isNotBlank() }.joinToString(" ")
        val number = _uiState.value.phoneNumber
        val name = _uiState.value.callerName
        val isSaved = _uiState.value.isSavedContact

        if ((fullTranscript.isBlank()) && (maxRiskProbability == 0f)) return

        val log = ScamLogEntity(
            phoneNumber = number,
            callerName = name,
            isSavedContact = isSaved,
            timestamp = System.currentTimeMillis(),
            maxRiskProbability = maxRiskProbability,
            maxRiskLevel = maxRiskLevel.name,
            matchedKeywords = accumulatedMatchedKeywords.joinToString(", "),
            fullTranscript = fullTranscript,
        )

        viewModelScope.launch(Dispatchers.IO) {
            try {
                SafePayDatabase.getInstance(app).scamLogDao().insertScamLog(log)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to persist in-call scam log", e)
            }
        }
    }

    override fun onCleared() {
        speechManager?.release()
        classifier?.close()
        super.onCleared()
    }

    companion object {
        private const val TAG = "InCallViewModel"
        private const val MAX_CONTEXT_WORDS = 80
        private val WHITESPACE = Regex("\\s+")
    }
}
