package com.example.safepaydemo.stt

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.example.safepaydemo.R
import com.example.safepaydemo.speech.SpeechEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Wraps [AudioRecorder] + [WhisperEngine] to give continuous live on-device speech transcription.
 * Exposes the exact same public API shape as SpeechCaptureManager.
 */
class WhisperSpeechCaptureManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    private val whisperEngine = WhisperEngine(appContext)
    @Volatile private var hasAcquiredModel = false
    private val isReleased = AtomicBoolean(false)

    private val _events = MutableSharedFlow<SpeechEvent>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<SpeechEvent> = _events.asSharedFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private var audioRecorder: AudioRecorder? = null
    private var startJob: Job? = null

    fun isAvailable(): Boolean = true

    /**
     * Starts (or resumes) continuous listening using Whisper STT.
     */
    fun start(initialDelayMs: Long = 0L) {
        if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            fail(SpeechEvent.Failure.Reason.PERMISSION_DENIED, appContext.getString(R.string.error_permission_denied))
            return
        }

        _isListening.value = true
        startJob?.cancel()

        startJob = scope.launch {
            if (initialDelayMs > 0) {
                delay(initialDelayMs)
            }
            if (!_isListening.value) return@launch

            if (!hasAcquiredModel) {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        whisperEngine.acquireModel(MODEL_FILE_NAME)
                    }.getOrDefault(false)
                }
                if (!loaded) {
                    Log.e(TAG, "Failed to acquire Whisper model: $MODEL_FILE_NAME")
                    fail(
                        SpeechEvent.Failure.Reason.UNAVAILABLE,
                        "Failed to load on-device STT model ($MODEL_FILE_NAME)",
                    )
                    return@launch
                }
                hasAcquiredModel = true

                // Optionally check and load Silero VAD model if present in assets/models/
                withContext(Dispatchers.IO) {
                    runCatching {
                        if (whisperEngine.loadVadModelFromAssets(VAD_MODEL_FILE_NAME)) {
                            Log.i(TAG, "Silero VAD model loaded: $VAD_MODEL_FILE_NAME")
                        }
                    }
                }
            }

            if (!_isListening.value) return@launch

            audioRecorder?.stopRecording()
            audioRecorder = AudioRecorder(
                whisperEngine = whisperEngine,
                config = WhisperConfig(windowSeconds = 4.0, hopSeconds = 4.0, nThreads = 4),
                onTranscriptUpdated = { transcriptWithBenchmark ->
                    val parts = transcriptWithBenchmark.split(" | BENCHMARK: ")
                    val cleanText = parts[0].trim()
                    val latencyMs = parts.getOrNull(1)?.let { parseLatencyMs(it) } ?: 0L
                    if (cleanText.isNotEmpty()) {
                        _events.tryEmit(SpeechEvent.Partial(text = cleanText, sttLatencyMs = latencyMs))
                    }
                },
            ).also { recorder ->
                recorder.startRecording()
            }
        }
    }

    /**
     * Stops listening.
     */
    fun stop(flush: Boolean = true) {
        _isListening.value = false
        startJob?.cancel()
        startJob = null
        val recorder = audioRecorder
        audioRecorder = null
        recorder?.stopRecording()
    }

    /**
     * Frees recorder and native model safely.
     */
    fun release() {
        if (isReleased.getAndSet(true)) return
        _isListening.value = false
        startJob?.cancel()
        startJob = null
        val recorder = audioRecorder
        audioRecorder = null
        scope.launch(Dispatchers.IO) {
            runCatching {
                recorder?.stopAndAwaitIdle()
            }
            if (hasAcquiredModel) {
                hasAcquiredModel = false
                runCatching { whisperEngine.releaseModel() }
            }
        }
    }

    private fun fail(reason: SpeechEvent.Failure.Reason, message: String) {
        _isListening.value = false
        startJob?.cancel()
        _events.tryEmit(SpeechEvent.Failure(reason, message))
    }

    private fun parseLatencyMs(benchmark: String): Long {
        val match = Regex("""(\d+)\s*ms""").find(benchmark)
        return match?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    }

    private companion object {
        const val TAG = "WhisperSpeechCapture"
        const val MODEL_FILE_NAME = "ggml-base.en-q5_1.bin"
        const val VAD_MODEL_FILE_NAME = "ggml-silero-vad.bin"
    }
}
