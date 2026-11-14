#include <jni.h>
#include <string>
#include <vector>
#include <chrono>
#include <cmath>
#include "whisper.h"

static struct whisper_context * g_ctx = nullptr;
static struct whisper_vad_context * g_vad_ctx = nullptr;

static const std::string kDomainPrompt =
        "This call may mention Aadhaar number, Aadhaar card, PAN card, "
        "KYC verification, OTP, UPI PIN, CVV, debit card, credit card, "
        "AnyDesk, TeamViewer, bank account, customer care, refund, "
        "blocked account, hacked account, and unauthorized transaction.";

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_safepaydemo_stt_WhisperEngine_initModel(
        JNIEnv* env,
        jobject /* this */,
        jstring model_path) {
    const char *path = env->GetStringUTFChars(model_path, nullptr);

    struct whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false; // CPU only for maximum stability
    cparams.flash_attn = true; // Turbo speed boost for Transformers

    g_ctx = whisper_init_from_file_with_params(path, cparams);

    env->ReleaseStringUTFChars(model_path, path);
    return g_ctx != nullptr;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_safepaydemo_stt_WhisperEngine_initVadModel(
        JNIEnv* env,
        jobject /* this */,
        jstring vad_path) {
    const char *path = env->GetStringUTFChars(vad_path, nullptr);

    struct whisper_vad_context_params cparams = whisper_vad_default_context_params();
    cparams.n_threads = 2;
    cparams.use_gpu = false;

    g_vad_ctx = whisper_vad_init_from_file_with_params(path, cparams);

    env->ReleaseStringUTFChars(vad_path, path);
    return g_vad_ctx != nullptr;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_safepaydemo_stt_WhisperEngine_transcribeBuffer(
        JNIEnv* env,
        jobject /* this */,
        jfloatArray samples,
        jint n_threads) {
    if (g_ctx == nullptr) return env->NewStringUTF("Error: Model not initialized");

    jsize len = env->GetArrayLength(samples);
    jfloat* floats = env->GetFloatArrayElements(samples, nullptr);

    // 1. NEURAL VAD / RMS SILENCE GATE
    // If Silero VAD is initialized, run neural speech detection.
    if (g_vad_ctx != nullptr) {
        bool has_speech = whisper_vad_detect_speech(g_vad_ctx, floats, len);
        if (!has_speech) {
            env->ReleaseFloatArrayElements(samples, floats, 0);
            return env->NewStringUTF((" | BENCHMARK: 0 ms for " + std::to_string(static_cast<double>(len) / 16000.0) + "s audio (Silero VAD: Non-speech)").c_str());
        }
    } else {
        // Fallback RMS Noise Gate if VAD model is not loaded
        float sum_sq = 0.0f;
        for (jsize i = 0; i < len; ++i) {
            sum_sq += floats[i] * floats[i];
        }
        float rms = std::sqrt(sum_sq / static_cast<float>(len));
        if (rms < 0.012f) { // Silence threshold
            env->ReleaseFloatArrayElements(samples, floats, 0);
            return env->NewStringUTF((" | BENCHMARK: 0 ms for " + std::to_string(static_cast<double>(len) / 16000.0) + "s audio (Silence)").c_str());
        }
    }

    auto start_time = std::chrono::high_resolution_clock::now();

    // 2. GREEDY DECODING (best_of = 1) FOR LOW LATENCY
    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.greedy.best_of   = 1;
    params.print_realtime   = false;
    params.print_progress   = false;
    params.print_timestamps = false;

    // Force English language for clean Indian Accent English transcription
    params.language         = "en";
    params.translate        = false;
    params.n_threads        = n_threads;
    params.initial_prompt   = kDomainPrompt.c_str();

    // 3. UNIVERSAL ADAPTIVE LOGIC FOR LIVE VS FILE
    bool is_live_chunk = (len < 16000 * 7);
    if (is_live_chunk) {
        params.single_segment = true;
        params.no_context     = true; // Prevents token bleeding between live chunks
        params.audio_ctx      = 384;  // Trimmed audio context matching 3.0s window
    } else {
        params.single_segment = false;
        params.no_context     = false;
        params.audio_ctx      = 0;
    }

    // 4. STRICT HALLUCINATION SUPPRESSION THRESHOLDS
    params.suppress_blank             = true;
    params.suppress_nst               = true;   // Suppress non-speech tokens
    params.no_speech_thold            = 0.70f;  // Suppress output if no-speech prob > 70%
    params.entropy_thold              = 2.4f;   // Discard repetition loops & low-entropy noise
    params.logprob_thold              = -0.80f; // Drop low-confidence token paths
    params.temperature                = 0.0f;   // Deterministic search

    if (whisper_full(g_ctx, params, floats, len) != 0) {
        env->ReleaseFloatArrayElements(samples, floats, 0);
        return env->NewStringUTF("Error in transcription");
    }

    auto end_time = std::chrono::high_resolution_clock::now();
    long long duration = std::chrono::duration_cast<std::chrono::milliseconds>(end_time - start_time).count();

    std::string text_result = "";
    int n_segments = whisper_full_n_segments(g_ctx);
    for (int i = 0; i < n_segments; ++i) {
        const char* text = whisper_full_get_segment_text(g_ctx, i);
        text_result += text;
    }

    env->ReleaseFloatArrayElements(samples, floats, 0);

    std::string combined_output = text_result + " | BENCHMARK: " + std::to_string(duration) + " ms for " + std::to_string(static_cast<double>(len) / 16000.0) + "s audio";
    return env->NewStringUTF(combined_output.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_safepaydemo_stt_WhisperEngine_freeModel(
        JNIEnv* env,
        jobject /* this */) {
    if (g_ctx != nullptr) {
        whisper_free(g_ctx);
        g_ctx = nullptr;
    }
    if (g_vad_ctx != nullptr) {
        whisper_vad_free(g_vad_ctx);
        g_vad_ctx = nullptr;
    }
}
