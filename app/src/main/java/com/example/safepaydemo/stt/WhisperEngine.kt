package com.example.safepaydemo.stt

import android.content.Context
import java.io.File
import java.io.FileOutputStream

class WhisperEngine(private val context: Context) {

    init {
        System.loadLibrary("whisper")
    }

    external fun initModel(modelPath: String): Boolean
    external fun initVadModel(vadPath: String): Boolean
    external fun transcribeBuffer(samples: FloatArray, nThreads: Int): String
    external fun freeModel()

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

        // Compare on normalized (lowercase, punctuation-stripped) forms so
        // "blocked." vs "blocked" or "Blocked," don't silently break overlap
        // detection -- but keep ORIGINAL words for the final joined output.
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

        // 1. Strip bracketed / parenthesized metadata tags
        var cleaned = text.replace(Regex("""\[[^]]*]|\([^)]*\)"""), "").trim()

        // 2. Filter out known hallucination phrases
        val hallucinationPatterns = listOf(
            Regex("(?i)^(\\s*thank\\s+you[.!]*)+$"),
            Regex("(?i)^(\\s*subtitles?\\s+by[.!]*)+$"),
            Regex("(?i)^(\\s*oh,\\s*i\\s+love\\s+you[.!]*)+$"),
            Regex("(?i)thank you[.!]*\\s*thank you[.!]*"),
            Regex("(?i)the video ends[.!]*")
        )

        for (pattern in hallucinationPatterns) {
            cleaned = cleaned.replace(pattern, "").trim()
        }

        // 3. Collapse consecutive repeated single words ("number, number, number" -> "number")
        cleaned = cleaned.replace(Regex("(?i)\\b(\\w+)(?:\\s*[,.]?\\s*\\1)+\\b"), "$1")

        // 4. Collapse consecutive repeated multi-word phrases ("what is, what is, what is" -> "what is")
        cleaned = cleaned.replace(Regex("(?i)(\\b[a-zA-Z0-9'\\s]{2,30}?\\b)(?:\\s*[,.]?\\s*\\1){2,}"), "$1")

        return cleaned.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Calculates the Jaccard Similarity between two strings (word-level).
     */
    fun calculateAccuracy(s1: String, s2: String): Double {
        val words1 = s1.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }.toSet()
        val words2 = s2.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }.toSet()
        
        if (words1.isEmpty() && words2.isEmpty()) return 1.0
        if (words1.isEmpty() || words2.isEmpty()) return 0.0
        
        val intersect = words1.intersect(words2).size
        val union = words1.union(words2).size
        
        return intersect.toDouble() / union.toDouble()
    }

    fun loadVadModelFromAssets(modelFileName: String): Boolean {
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
        return initVadModel(outFile.absolutePath)
    }

    fun loadModelFromAssets(modelFileName: String): Boolean {
        val assetManager = context.assets
        val outFile = File(context.filesDir, modelFileName)

        if (!outFile.exists()) {
            assetManager.open("models/$modelFileName").use { inputStream ->
                FileOutputStream(outFile).use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
            }
        }
        return initModel(outFile.absolutePath)
    }
}
