package com.example.safepaydemo.stt

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

class AudioRecorder(
    private val whisperEngine: WhisperEngine,
    var config: WhisperConfig = WhisperConfig(),
    private val onTranscriptUpdated: (String) -> Unit,
) {
    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private val minBufferSize = max(
        AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat),
        sampleRate * 2
    )

    // Derived properties from config
    private val windowSamples get() = (sampleRate * config.windowSeconds).toInt()
    private val hopSamples get() = (sampleRate * config.hopSeconds).toInt()

    // Large buffer to prevent overwriting if transcription falls behind
    private val bufferCapacitySeconds = 30.0
    private val bufferCapacity get() = (sampleRate * bufferCapacitySeconds).toInt()

    private var ringBuffer = FloatArray(bufferCapacity)
    private var writePos = 0
    private var totalSamplesRecorded = 0L
    private var totalSamplesProcessed = 0L
    private val bufferMutex = Mutex()

    @Volatile private var isRecording = false
    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var recorderJob: Job? = null
    private var transcriberJob: Job? = null

    @SuppressLint("MissingPermission")
    fun startRecording() {
        if (isRecording) return

        // Reset state
        ringBuffer = FloatArray(bufferCapacity)
        writePos = 0
        totalSamplesRecorded = 0L
        totalSamplesProcessed = 0L

        try {
            // 1. Prefer VOICE_RECOGNITION for STT (avoids telephony DSP formant cutting on in-built mic)
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate, channelConfig, audioFormat, minBufferSize
            )
            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                // Fallback to VOICE_COMMUNICATION
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION, sampleRate, channelConfig, audioFormat, minBufferSize
                )
            }
            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                // Fallback to standard MIC
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.MIC, sampleRate, channelConfig, audioFormat, minBufferSize
                )
            }
            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                onTranscriptUpdated("Error: Mic initialization failed. Check permissions.")
                return
            }

            // Enable Acoustic Echo Canceler if available (helps during speakerphone mode)
            val sessionId = audioRecord?.audioSessionId ?: 0
            if (sessionId != 0) {
                try {
                    if (AcousticEchoCanceler.isAvailable()) {
                        echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply {
                            enabled = true
                            Log.d("AudioRecorder", "Hardware AcousticEchoCanceler enabled")
                        }
                    }
                } catch (e: Exception) {
                    Log.w("AudioRecorder", "Failed to attach hardware audio FX: ${e.message}")
                }
            }

            audioRecord?.startRecording()
        } catch (e: Exception) {
            onTranscriptUpdated("Error starting microphone: ${e.message}")
            return
        }

        isRecording = true

        // PRODUCER: Reads mic samples and puts them into a large circular buffer.
        recorderJob = CoroutineScope(Dispatchers.IO).launch {
            val readChunk = ShortArray(1600)
            while (isRecording) {
                val rec = audioRecord ?: break
                val readCount = rec.read(readChunk, 0, readChunk.size)
                if (readCount <= 0) continue
                bufferMutex.withLock {
                    for (i in 0 until readCount) {
                        ringBuffer[writePos] = readChunk[i] / 32768.0f
                        writePos = (writePos + 1) % bufferCapacity
                    }
                    totalSamplesRecorded += readCount
                }
            }
        }

        // CONSUMER: Processes audio in sequential blocks.
        transcriberJob = CoroutineScope(Dispatchers.Default).launch {
            var lastFullTranscript = ""
            while (isRecording) {
                delay(100)

                var snapshot: FloatArray? = null
                var threads = config.nThreads

                bufferMutex.withLock {
                    val available = totalSamplesRecorded - totalSamplesProcessed
                    // If we have at least one 'hop' of new audio...
                    if (available >= hopSamples) {
                        val samplesToCopy = windowSamples.coerceAtMost(totalSamplesRecorded.toInt())
                        val buffer = FloatArray(windowSamples)

                        // Calculate start position relative to writePos
                        val currentLag = (totalSamplesRecorded - (totalSamplesProcessed + hopSamples)).toInt()
                        val endPos = (writePos - currentLag + bufferCapacity) % bufferCapacity
                        val startPos = (endPos - samplesToCopy + bufferCapacity) % bufferCapacity

                        for (i in 0 until samplesToCopy) {
                            buffer[i] = ringBuffer[(startPos + i) % bufferCapacity]
                        }

                        snapshot = buffer
                        totalSamplesProcessed += hopSamples
                        threads = config.nThreads

                        // Catch-up mechanism: If transcription is lagging badly (>10s),
                        // jump the cursor forward to stay "Live".
                        if (totalSamplesRecorded - totalSamplesProcessed > sampleRate * 10) {
                            totalSamplesProcessed = totalSamplesRecorded - hopSamples
                            Log.w("AudioRecorder", "Transcription lag too high! Skipping to catch up.")
                        }
                    }
                }

                snapshot?.let { rawAudio ->
                    val normalizedAudio = normalizeAudioBuffer(rawAudio)
                    val result = whisperEngine.transcribeBuffer(normalizedAudio, threads)
                    val rawText = result.split(" | BENCHMARK: ")[0].trim()
                    val cleanText = whisperEngine.cleanHallucinations(rawText)

                    if (cleanText.isNotEmpty()) {
                        lastFullTranscript = whisperEngine.mergeTranscripts(lastFullTranscript, cleanText)
                    }

                    withContext(Dispatchers.Main) {
                        val benchmark = result.split(" | BENCHMARK: ").getOrNull(1) ?: ""
                        onTranscriptUpdated("$lastFullTranscript | BENCHMARK: $benchmark")
                    }
                }
            }
        }
    }

    /**
     * Normalizes quiet audio from in-built microphones so Whisper receives optimal speech levels (~0.4 peak).
     */
    private fun normalizeAudioBuffer(audio: FloatArray): FloatArray {
        var maxAmp = 0.0f
        for (sample in audio) {
            val absSample = abs(sample)
            if (absSample > maxAmp) {
                maxAmp = absSample
            }
        }
        // If audio amplitude is low (common with in-built phone mic), apply dynamic gain boost (up to 5x)
        if (maxAmp in 0.01f..0.4f) {
            val targetPeak = 0.4f
            val gain = (targetPeak / maxAmp).coerceAtMost(5.0f)
            val normalized = FloatArray(audio.size)
            for (i in audio.indices) {
                normalized[i] = (audio[i] * gain).coerceIn(-1.0f, 1.0f)
            }
            return normalized
        }
        return audio
    }

    fun stopRecording() {
        isRecording = false
        recorderJob?.cancel()
        transcriberJob?.cancel()
        try {
            echoCanceler?.release()
            echoCanceler = null
            audioRecord?.stop()
            audioRecord?.release()
        } catch (e: Exception) {
            Log.e("AudioRecorder", "Error stopping AudioRecord", e)
        }
        audioRecord = null
    }
}
