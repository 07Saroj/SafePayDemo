package com.example.safepaydemo.stt

data class WhisperConfig(
    val windowSeconds: Double = 4.0,
    val hopSeconds: Double = 4.0,
    val nThreads: Int = 6
)
