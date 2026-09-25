// superseded by WhisperSpeechCaptureManager, kept for reference
package com.example.safepaydemo.speech

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.safepaydemo.R
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** What [SpeechCaptureManager.events] emits. */
sealed interface SpeechEvent {
    /** In-progress text for the utterance being spoken right now (replaces the previous partial). */
    data class Partial(val text: String, val sttLatencyMs: Long = 0L) : SpeechEvent

    /** The recognizer finished an utterance; this text is final. */
    data class Final(val text: String, val sttLatencyMs: Long = 0L) : SpeechEvent

    /** Listening stopped because of a problem the user has to know about. */
    data class Failure(val reason: Reason, val message: String) : SpeechEvent {
        enum class Reason { PERMISSION_DENIED, UNAVAILABLE, RECOGNIZER_ERROR }
    }
}

/**
 * Wraps Android's [SpeechRecognizer] to give "continuous" live transcription.
 *
 * SpeechRecognizer natively stops after a pause in speech, so this class restarts it every time
 * it finishes (or hears nothing) for as long as the caller wants listening to stay on.
 *
 * Everything here must be called on the main thread (SpeechRecognizer requires it). The ViewModel
 * satisfies that automatically because viewModelScope runs on Dispatchers.Main.
 */
class SpeechCaptureManager(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null
    private var wantListening = false
    private var consecutiveFailures = 0

    // Large buffer + DROP_OLDEST so the recognizer callback never blocks. Partial results are
    // frequent; the ViewModel collects them immediately, so nothing is lost in practice.
    private val _events = MutableSharedFlow<SpeechEvent>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Live stream of partial and final transcripts (plus [SpeechEvent.Failure]). */
    val events: SharedFlow<SpeechEvent> = _events.asSharedFlow()

    private val _isListening = MutableStateFlow(false)

    /** True from [start] until [stop] / a fatal failure. */
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    /**
     * Starts (or resumes) continuous listening.
     * @param initialDelayMs wait before the first start; use a small delay right after [stop]
     *   with `flush = false` so the recognizer has time to settle.
     */
    fun start(initialDelayMs: Long = 0L) {
        if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            fail(SpeechEvent.Failure.Reason.PERMISSION_DENIED, appContext.getString(R.string.error_permission_denied))
            return
        }
        if (!isAvailable()) {
            fail(SpeechEvent.Failure.Reason.UNAVAILABLE, appContext.getString(R.string.error_speech_unavailable))
            return
        }

        wantListening = true
        consecutiveFailures = 0
        _isListening.value = true
        scheduleStart(initialDelayMs)
    }

    /**
     * Stops listening.
     * @param flush if true the recognizer delivers whatever it has already heard as one last
     *   final result; if false pending audio is discarded (used by Reset).
     */
    fun stop(flush: Boolean = true) {
        wantListening = false
        mainHandler.removeCallbacks(startRunnable)
        _isListening.value = false
        val r = recognizer ?: return
        try {
            if (flush) r.stopListening() else r.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "stop failed", e)
        }
    }

    /** Frees the recognizer. Call when the owner (ViewModel) is destroyed. */
    fun release() {
        wantListening = false
        mainHandler.removeCallbacksAndMessages(null)
        _isListening.value = false
        destroyRecognizer()
    }

    // --- internals -------------------------------------------------------------------------

    private val startRunnable = Runnable { startRecognizer() }

    private fun scheduleStart(delayMs: Long) {
        mainHandler.removeCallbacks(startRunnable)
        if (delayMs <= 0L) startRunnable.run() else mainHandler.postDelayed(startRunnable, delayMs)
    }

    private fun startRecognizer() {
        if (!wantListening) return
        val r = recognizer ?: createRecognizer() ?: return
        try {
            r.startListening(buildIntent())
        } catch (e: Exception) {
            Log.w(TAG, "startListening failed", e)
            onRecoverableError()
        }
    }

    private fun createRecognizer(): SpeechRecognizer? = try {
        SpeechRecognizer.createSpeechRecognizer(appContext).also {
            it.setRecognitionListener(listener)
            recognizer = it
        }
    } catch (e: Exception) {
        Log.e(TAG, "createSpeechRecognizer failed", e)
        fail(SpeechEvent.Failure.Reason.UNAVAILABLE, appContext.getString(R.string.error_speech_unavailable))
        null
    }

    private fun destroyRecognizer() {
        recognizer?.let {
            runCatching { it.cancel() }
            runCatching { it.destroy() }
        }
        recognizer = null
    }

    private fun buildIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE_TAG)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        // Hints to tolerate pauses before finalizing an utterance (engines may ignore them).
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
    }

    private fun fail(reason: SpeechEvent.Failure.Reason, message: String) {
        wantListening = false
        mainHandler.removeCallbacks(startRunnable)
        _isListening.value = false
        _events.tryEmit(SpeechEvent.Failure(reason, message))
        recognizer?.let { runCatching { it.cancel() } }
    }

    /** Errors that usually clear up by simply starting again (busy / client hiccups). */
    private fun onRecoverableError() {
        if (!wantListening) return
        consecutiveFailures++
        if (consecutiveFailures > MAX_CONSECUTIVE_FAILURES) {
            fail(
                SpeechEvent.Failure.Reason.RECOGNIZER_ERROR,
                appContext.getString(R.string.error_speech_generic, SpeechRecognizer.ERROR_CLIENT),
            )
            return
        }
        // A fresh recognizer instance is the most reliable cure for BUSY / CLIENT errors.
        destroyRecognizer()
        scheduleStart(RETRY_DELAY_MS)
    }

    private fun Bundle.firstResult(): String? =
        getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            consecutiveFailures = 0
        }

        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.firstResult()
            if (!text.isNullOrEmpty()) _events.tryEmit(SpeechEvent.Partial(text))
        }

        override fun onResults(results: Bundle?) {
            val text = results?.firstResult()
            if (!text.isNullOrEmpty()) _events.tryEmit(SpeechEvent.Final(text))
            consecutiveFailures = 0
            // Utterance finished: keep the "call" going by listening again.
            if (wantListening) scheduleStart(RESTART_DELAY_MS)
        }

        override fun onError(error: Int) {
            when (error) {
                // Silence or unintelligible audio is normal on a call: just keep listening.
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    if (wantListening) scheduleStart(RESTART_DELAY_MS)
                }

                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                SpeechRecognizer.ERROR_CLIENT -> onRecoverableError()

                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> fail(
                    SpeechEvent.Failure.Reason.PERMISSION_DENIED,
                    appContext.getString(R.string.error_permission_denied),
                )

                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                SpeechRecognizer.ERROR_SERVER -> fail(
                    SpeechEvent.Failure.Reason.RECOGNIZER_ERROR,
                    appContext.getString(R.string.error_speech_network),
                )

                SpeechRecognizer.ERROR_AUDIO -> fail(
                    SpeechEvent.Failure.Reason.RECOGNIZER_ERROR,
                    appContext.getString(R.string.error_speech_audio),
                )

                ERROR_LANGUAGE_NOT_SUPPORTED,
                ERROR_LANGUAGE_UNAVAILABLE -> fail(
                    SpeechEvent.Failure.Reason.RECOGNIZER_ERROR,
                    appContext.getString(R.string.error_speech_language),
                )

                else -> fail(
                    SpeechEvent.Failure.Reason.RECOGNIZER_ERROR,
                    appContext.getString(R.string.error_speech_generic, error),
                )
            }
        }
    }

    private companion object {
        const val TAG = "SpeechCaptureManager"

        /** Indian English handles Indian-accented English (and common Hinglish loanwords) best. */
        const val LANGUAGE_TAG = "en-IN"

        const val RESTART_DELAY_MS = 150L
        const val RETRY_DELAY_MS = 600L
        const val MAX_CONSECUTIVE_FAILURES = 5

        // SpeechRecognizer.ERROR_LANGUAGE_* were added in API 31; the raw values are stable.
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13
    }
}
