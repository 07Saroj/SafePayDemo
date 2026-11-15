package com.example.safepaydemo.stt

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream

class WhisperEngine(private val context: Context) {

    init {
        synchronized(nativeLock) {
            if (!isLibraryLoaded) {
                System.loadLibrary("whisper")
                isLibraryLoaded = true
            }
        }
    }

    external fun initModel(modelPath: String): Boolean
    external fun initVadModel(vadPath: String): Boolean
    external fun transcribeBuffer(samples: FloatArray, nThreads: Int): String
    external fun freeModel()

    fun acquireModel(modelFileName: String): Boolean = synchronized(nativeLock) {
        activeUsers++
        if (isNativeModelLoaded) {
            Log.d(TAG, "Native Whisper model already loaded. Active users: $activeUsers")
            return true
        }

        val assetManager = context.assets
        val outFile = File(context.filesDir, modelFileName)

        if (!outFile.exists()) {
            try {
                assetManager.open("models/$modelFileName").use { inputStream ->
                    FileOutputStream(outFile).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to extract model asset $modelFileName", e)
                activeUsers = maxOf(0, activeUsers - 1)
                return false
            }
        }

        val result = try {
            initModel(outFile.absolutePath)
        } catch (e: Exception) {
            Log.e(TAG, "initModel threw exception", e)
            false
        }

        if (result) {
            isNativeModelLoaded = true
            Log.i(TAG, "Native Whisper model initialized successfully. Active users: $activeUsers")
        } else {
            activeUsers = maxOf(0, activeUsers - 1)
            Log.e(TAG, "initModel returned false for $modelFileName")
        }
        return result
    }

    fun releaseModel() = synchronized(nativeLock) {
        activeUsers = maxOf(0, activeUsers - 1)
        Log.d(TAG, "releaseModel called. Remaining active users: $activeUsers")
        if (activeUsers == 0 && isNativeModelLoaded) {
            try {
                freeModel()
                Log.i(TAG, "Native Whisper model freed safely.")
            } catch (e: Exception) {
                Log.e(TAG, "freeModel failed", e)
            }
            isNativeModelLoaded = false
            isNativeVadLoaded = false
        }
    }

    fun loadVadModelFromAssets(modelFileName: String): Boolean = synchronized(nativeLock) {
        if (isNativeVadLoaded) return true

        val assetManager = context.assets
        val outFile = File(context.filesDir, modelFileName)

        if (!outFile.exists()) {
            try {
                assetManager.open("models/$modelFileName").use { inputStream ->
                    FileOutputStream(outFile).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
            } catch (_: Exception) {
                return false
            }
        }

        val result = try {
            initVadModel(outFile.absolutePath)
        } catch (e: Exception) {
            Log.e(TAG, "initVadModel threw exception", e)
            false
        }

        if (result) {
            isNativeVadLoaded = true
        }
        return result
    }

    fun loadModelFromAssets(modelFileName: String): Boolean {
        return acquireModel(modelFileName)
    }

    /**
     * Simulates the sliding window transcription process for an audio buffer.
     * This allows us to test exactly how the live recorder will perform.
     */
    fun simulateTranscription(samples: FloatArray, config: WhisperConfig): Pair<String, Long> {
        val sampleRate = 16000
        val windowSize = (sampleRate * config.windowSeconds).toInt()
        val hopSize = (sampleRate * config.hopSeconds).toInt()

        val startTime = System.currentTimeMillis()
        var fullTranscript = ""
        var currentOffset = 0

        while (currentOffset + windowSize <= samples.size) {
            val chunk = samples.copyOfRange(currentOffset, currentOffset + windowSize)
            val result = transcribeBuffer(chunk, config.nThreads)
            val rawText = result.split(" | BENCHMARK: ")[0].trim()
            val text = cleanHallucinations(rawText)
            if (text.isNotEmpty()) {
                fullTranscript = mergeTranscripts(fullTranscript, text)
            }
            currentOffset += hopSize
        }

        if (currentOffset < samples.size && samples.size > sampleRate * 1.5) {
            val remaining = samples.copyOfRange(maxOf(0, samples.size - windowSize), samples.size)
            val result = transcribeBuffer(remaining, config.nThreads)
            val rawText = result.split(" | BENCHMARK: ")[0].trim()
            val text = cleanHallucinations(rawText)
            if (text.isNotEmpty()) {
                fullTranscript = mergeTranscripts(fullTranscript, text)
            }
        }

        val duration = System.currentTimeMillis() - startTime
        return Pair(fullTranscript.trim(), duration)
    }

    fun mergeTranscripts(oldText: String, newText: String): String {
        val oldW = oldText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val newW = newText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

        if (oldW.isEmpty()) return newText
        if (newW.isEmpty()) return oldText

        fun norm(w: String) = w.lowercase().filter { it.isLetterOrDigit() }
        val oldNorm = oldW.map(::norm)
        val newNorm = newW.map(::norm)

        var maxOverlap = 0
        val searchLimit = minOf(oldW.size, newW.size)
        for (i in 1..searchLimit) {
            val suffix = oldNorm.subList(oldNorm.size - i, oldNorm.size)
            val prefix = newNorm.subList(0, i)
            if (suffix == prefix) maxOverlap = i
        }

        val joined = oldW.toMutableList()
        if (maxOverlap < newW.size) {
            joined.addAll(newW.subList(maxOverlap, newW.size))
        }
        return joined.joinToString(" ")
    }

    fun cleanHallucinations(text: String): String {
        if (text.isBlank()) return ""

        var cleaned = text.replace(Regex("""\[[^]]*]|\([^)]*\)"""), "").trim()

        val hallucinationPatterns = listOf(
            Regex("(?i)^(\\s*thank\\s+you[.!]*)+$"),
            Regex("(?i)^(\\s*subtitles?\\s+by[.!]*)+$"),
            Regex("(?i)^(\\s*oh,\\s*i\\s+love\\s+you[.!]*)+$"),
            Regex("(?i)thank you[.!]*\\s*thank you[.!]*"),
            Regex("(?i)the video ends[.!]*"),
        )

        for (pattern in hallucinationPatterns) {
            cleaned = cleaned.replace(pattern, "").trim()
        }

        cleaned = cleaned.replace(Regex("(?i)\\b(\\w+)(?:\\s*[,.]?\\s*\\1)+\\b"), "$1")
        cleaned = cleaned.replace(Regex("(?i)(\\b[a-zA-Z0-9'\\s]{2,30}?\\b)(?:\\s*[,.]?\\s*\\1){2,}"), "$1")

        return cleaned.replace(Regex("\\s+"), " ").trim()
    }

    fun calculateAccuracy(s1: String, s2: String): Double {
        val words1 = s1.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }.toSet()
        val words2 = s2.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }.toSet()

        if (words1.isEmpty() && words2.isEmpty()) return 1.0
        if (words1.isEmpty() || words2.isEmpty()) return 0.0

        val intersect = words1.intersect(words2).size
        val union = words1.union(words2).size

        return intersect.toDouble() / union.toDouble()
    }

    companion object {
        private const val TAG = "WhisperEngine"
        private val nativeLock = Any()

        @Volatile
        private var isLibraryLoaded = false

        @Volatile
        private var isNativeModelLoaded = false

        @Volatile
        private var isNativeVadLoaded = false

        private var activeUsers = 0
    }
}
