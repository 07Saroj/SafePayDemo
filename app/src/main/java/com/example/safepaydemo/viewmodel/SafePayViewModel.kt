package com.example.safepaydemo.viewmodel

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.safepaydemo.R
import com.example.safepaydemo.model.FraudClassifier
import com.example.safepaydemo.model.RiskLevel
import com.example.safepaydemo.model.ScamKeywordMatcher
import com.example.safepaydemo.speech.SpeechEvent
import com.example.safepaydemo.stt.WhisperSpeechCaptureManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Wires speech -> classifier -> UI state.
 *
 *  - Every partial or final transcript update triggers a scoring request.
 *  - Scoring runs off the main thread, one request at a time; if updates arrive faster than the
 *    model can score, only the newest text is scored (older, now-stale requests are dropped).
 *  - The text that is scored is the most recent [MAX_CONTEXT_WORDS] words of the whole
 *    transcript, so the score reflects the running conversation but stays inside the model's
 *    128-token window (the tokenizer would otherwise cut off the newest words).
 */
class SafePayViewModel(application: Application) : AndroidViewModel(application) {

    data class UiState(
        /** Finalized utterances, oldest first. */
        val segments: List<String> = emptyList(),
        /** The utterance currently being spoken (not final yet). */
        val partial: String = "",
        val riskProbability: Float = 0f,
        val riskLevel: RiskLevel = RiskLevel.SAFE,
        val isListening: Boolean = false,
        val isModelLoading: Boolean = true,
        /** Set if the ONNX model / tokenizer failed to load or a prediction failed. */
        val modelError: String? = null,
        /** Set if the mic permission is missing or speech recognition is unavailable / failed. */
        val speechError: SpeechEvent.Failure? = null,
        val sttLatencyMs: Long = 0L,
        val inferenceLatencyMs: Long = 0L,
        val totalLatencyMs: Long = 0L,
        val matchedKeywords: List<String> = emptyList(),
    )

    private data class InferenceRequest(val sessionId: Int, val text: String)

    private val app: Application get() = getApplication()

    private val speech = WhisperSpeechCaptureManager(application)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    @Volatile
    private var classifier: FraudClassifier? = null

    /** Bumped by [reset] so results computed for the old transcript are ignored. Main thread only. */
    private var sessionId = 0

    /** CONFLATED: a new request replaces any request that has not started yet. */
    private val inferenceRequests = Channel<InferenceRequest>(Channel.CONFLATED)

    init {
        loadModel()

        viewModelScope.launch {
            speech.events.collect { onSpeechEvent(it) }
        }
        viewModelScope.launch {
            speech.isListening.collect { listening ->
                _state.update { it.copy(isListening = listening) }
            }
        }
        viewModelScope.launch(Dispatchers.Default) { runInferenceLoop() }
    }

    // --- UI actions ------------------------------------------------------------------------

    fun toggleListening() {
        if (_state.value.isListening) stopListening() else startListening()
    }

    fun startListening(initialDelayMs: Long = 0L) {
        _state.update { it.copy(speechError = null) }
        // SpeechCaptureManager checks permission + availability and reports problems as
        // SpeechEvent.Failure, which lands in UiState.speechError.
        speech.start(initialDelayMs)
    }

    fun stopListening() {
        speech.stop(flush = true)
    }

    /** Clears the transcript and risk, then starts a fresh listening session. */
    fun reset() {
        sessionId++
        speech.stop(flush = false)
        _state.update {
            it.copy(
                segments = emptyList(),
                partial = "",
                riskProbability = 0f,
                riskLevel = RiskLevel.SAFE,
                speechError = null,
                sttLatencyMs = 0L,
                inferenceLatencyMs = 0L,
                totalLatencyMs = 0L,
                matchedKeywords = emptyList(),
            )
        }
        startListening(initialDelayMs = RESET_RESTART_DELAY_MS)
    }

    /** Called by the Activity with the result of the RECORD_AUDIO permission request. */
    fun onPermissionResult(granted: Boolean) {
        _state.update { current ->
            when {
                !granted -> current.copy(
                    speechError = SpeechEvent.Failure(
                        SpeechEvent.Failure.Reason.PERMISSION_DENIED,
                        app.getString(R.string.error_permission_denied),
                    ),
                )
                current.speechError?.reason == SpeechEvent.Failure.Reason.PERMISSION_DENIED ->
                    current.copy(speechError = null)
                else -> current
            }
        }
    }

    // --- model loading + inference ---------------------------------------------------------

    private fun loadModel() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { FraudClassifier.load(app) } }
            result
                .onSuccess { loaded ->
                    classifier = loaded
                    _state.update { it.copy(isModelLoading = false, modelError = null) }
                    requestClassification() // score anything transcribed while the model loaded
                }
                .onFailure { e ->
                    Log.e(TAG, "Model load failed", e)
                    _state.update {
                        it.copy(
                            isModelLoading = false,
                            modelError = app.getString(
                                R.string.error_model_load,
                                e.message ?: e.javaClass.simpleName,
                            ),
                        )
                    }
                }
        }
    }

    private fun requestClassification() {
        val s = _state.value
        val text = contextWindow(s.segments, s.partial)
        if (text.isNotEmpty()) {
            inferenceRequests.trySend(InferenceRequest(sessionId, text))
        }
    }

    private fun contextWindow(segments: List<String>, partial: String): String {
        val words = ArrayList<String>()
        for (segment in segments) words += segment.split(WHITESPACE)
        words += partial.split(WHITESPACE)
        return words.filter { it.isNotEmpty() }.takeLast(MAX_CONTEXT_WORDS).joinToString(" ")
    }

    /** Runs on Dispatchers.Default; consumes scoring requests one at a time. */
    private suspend fun runInferenceLoop() {
        for (request in inferenceRequests) {
            val model = classifier ?: continue
            val keywordResult = ScamKeywordMatcher.evaluate(request.text)
            val startTime = System.currentTimeMillis()
            val modelProbability = try {
                model.predict(request.text)
            } catch (e: Exception) {
                Log.e(TAG, "Prediction failed", e)
                withContext(Dispatchers.Main.immediate) { onInferenceFailed(e) }
                continue
            }
            val inferenceLatencyMs = System.currentTimeMillis() - startTime
            val fusedProbability = maxOf(modelProbability, keywordResult.hotlistRiskScore)
            withContext(Dispatchers.Main.immediate) {
                applyRisk(
                    requestSessionId = request.sessionId,
                    probability = fusedProbability,
                    inferenceLatencyMs = inferenceLatencyMs,
                    matchedKeywords = keywordResult.matchedKeywords,
                )
            }
        }
    }

    private fun onInferenceFailed(e: Exception) {
        _state.update {
            it.copy(
                modelError = app.getString(
                    R.string.error_model_inference,
                    e.message ?: e.javaClass.simpleName,
                ),
            )
        }
    }

    private fun applyRisk(
        requestSessionId: Int,
        probability: Float,
        inferenceLatencyMs: Long,
        matchedKeywords: List<String>,
    ) {
        if (requestSessionId != sessionId) return // result belongs to a transcript that was reset

        val previousLevel = _state.value.riskLevel
        val level = RiskLevel.fromProbability(probability)
        _state.update { current ->
            val sttMs = current.sttLatencyMs
            val total = if (sttMs > 0) sttMs + inferenceLatencyMs else inferenceLatencyMs
            current.copy(
                riskProbability = probability,
                riskLevel = level,
                modelError = null,
                inferenceLatencyMs = inferenceLatencyMs,
                totalLatencyMs = total,
                matchedKeywords = matchedKeywords,
            )
        }

        // Vibrate once each time the risk crosses into Red Alert (not on every update while red).
        if (level == RiskLevel.ALERT && previousLevel != RiskLevel.ALERT) {
            vibrateOnce()
        }
    }

    // --- speech events ---------------------------------------------------------------------

    private fun onSpeechEvent(event: SpeechEvent) {
        when (event) {
            is SpeechEvent.Partial -> {
                _state.update { it.copy(partial = event.text, sttLatencyMs = event.sttLatencyMs) }
                requestClassification()
            }
            is SpeechEvent.Final -> {
                _state.update { it.copy(segments = it.segments + event.text, partial = "", sttLatencyMs = event.sttLatencyMs) }
                requestClassification()
            }
            is SpeechEvent.Failure -> {
                _state.update { it.copy(speechError = event) }
            }
        }
    }

    // --- haptics ---------------------------------------------------------------------------

    @Suppress("DEPRECATION")
    private fun vibrateOnce() {
        try {
            val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(VIBRATION_MS, VibrationEffect.DEFAULT_AMPLITUDE),
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed", e)
        }
    }

    override fun onCleared() {
        speech.release()
        inferenceRequests.close()
        classifier?.close()
        classifier = null
        super.onCleared()
    }

    private companion object {
        const val TAG = "SafePayViewModel"

        /** Recent-words window fed to the model (128 tokens ~ 90-100 English words). */
        const val MAX_CONTEXT_WORDS = 80

        const val RESET_RESTART_DELAY_MS = 350L
        const val VIBRATION_MS = 500L

        val WHITESPACE = Regex("\\s+")
    }
}
