# SafePay VoiceGuardian

> **Real-Time On-Device AI Threat Detection against Phone-Based Financial Scams (Vishing & Social Engineering)**

**SafePay VoiceGuardian** is an Android application (Kotlin + Jetpack Compose) that continuously monitors live phone audio streams during calls, transcribes speech locally using an embedded **Whisper.cpp STT** engine, and evaluates live transcripts using an on-device **ONNX Neural Fraud Classifier** (DistilBERT / mBERT) paired with a **ScamKeywordMatcher** explainability tagger to detect UPI and mobile banking fraud in real time.

---

## Strict On-Device Processing Boundary

All speech-to-text transcription, neural inference, keyword tagging, and call history persistence **remain 100% local to the mobile device**:

* **Zero Network Requests:** Audio streams and call transcripts never leave the phone.
* **100% Offline Capability:** Operates without internet connectivity or cloud APIs.
* **Complete Privacy:** Protects caller confidentiality, financial conversations, and local Scam Vault records.

---
[![SafePayDemo](https://img.youtube.com/vi/HEftmDNvI_U?si=QPztgM-4QdipRJKi/0.jpg)](https://www.youtube.com/watch?v=HEftmDNvI_U?si=QPztgM-4QdipRJKi)
## Architecture & Data Flow

```text
┌─────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────┐
│                                              STRICT ON-DEVICE PROCESSING BOUNDARY                                               │
│                             (All computation, lookup, and scoring remain local to the mobile device)                            │
│                                                                                                                                 │
│  [ Live Call Audio ] ──► [ Whisper.cpp STT ] ──► [ Context Window & ] ──► [ ONNX Fraud Classifier ] ──► [ Risk Decision ]       │
│   (16kHz PCM Mic)         (Local C++ NDK)        [ 12-Word Min Gate ]      (DistilBERT / mBERT)          (EMA + 2-Window)       │
│                                                           │                                                     │               │
│                                                           ▼                                                     ├──► Safe       │
│                                              [ ScamKeywordMatcher ]                                             ├──► Warning    │
│                                            (Explainability Tagging) ──► [ Floating Overlay & Scam Vault ] ◄─────┴──► Alert      │
└─────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────┘
```

---

## Project Progress & Capabilities

| Feature | Status | Implementation Details |
| :--- | :---: | :--- |
| **On-Device STT Engine** | **Completed** | Integrated `whisper.cpp` (`ggml-base.en-q5_1.bin`) via C++ NDK JNI bridge with 16kHz circular ring buffer, adaptive RMS silence gate, and domain prompting. |
| **ONNX Neural Fraud Classifier** | **Completed** | Quantized Transformer model (`DistilBERT` / `mBERT` ONNX) running via ONNX Runtime & HuggingFace DJL Tokenizer with dynamic `token_type_ids` handling. |
| **False-Positive Mitigation** | **Completed** | Implemented a 12-word minimum context gate, Exponential Moving Average (EMA) temporal smoothing, and 2-window confirmation to prevent single-chunk noise spikes. |
| **Explainability Keyword Tagger** | **Completed** | `ScamKeywordMatcher` scans transcripts for OTP, UPI PIN, remote-access apps (AnyDesk, TeamViewer), KYC, and urgency cues to tag alerts without overriding AI context scoring. |
| **In-Call System Overlay & UPI Guard** | **Completed** | `SafePayOverlayService` (`SYSTEM_ALERT_WINDOW`) displays live floating risk banners over active calls and detects protected payment apps (GPay, PhonePe, Paytm) via `UsageStatsManager`. |
| **Call Simulation & In-Call UI** | **Completed** | `CallManager` and `InCallActivity` support realistic incoming call testing with heads-up `CallStyle` notifications and auto-speaker routing. |
| **Scam Vault (Local History)** | **Completed** | Room SQLite database (`SafePayDatabase`) persists flagged call transcripts, peak sustained risk scores, and matched keywords locally. |
| **Interactive Onboarding Wizard** | **Completed** | 3-step setup flow guiding users through Microphone, Display Over Other Apps, and Usage Access permissions. |
| **On-Device Telemetry (`SafePayBench`)** | **Completed** | Unified Logcat benchmarking tracking cold-start model load, Whisper STT latency, ONNX inference time, end-to-end alert latency, and resident PSS RAM. |

---

## Roadmap & Future Enhancements

| Feature / Module | Status | Planned Details |
| :--- | :---: | :--- |
| **Conversational & Multilingual Dataset Expansion** | **In Progress** | Augmenting training data with natural spoken Indian English, Hinglish, and Hindi dialogues to reduce out-of-distribution false positives on casual conversations. |
| **Sequence Length & Hardware Acceleration** | **Planned** | Capping ONNX input sequence length (`512` → `128`) and enabling NNAPI/NPU execution delegates for sub-300ms neural inference. |
| **Post-Call UPI Cooling-Off Interception** | **Planned** | Triggering a proactive confirmation guard if a user launches a UPI app immediately after disconnecting from a flagged high-risk call. |

---

## Where Things Live

```text
SafePayDemo/
├── app/
│   ├── src/main/
│   │   ├── assets/
│   │   │   ├── models/ggml-base.en-q5_1.bin          # Quantized Whisper STT model weights
│   │   │   └── Text_Model2/                         # Quantized ONNX NLP model & tokenizer files
│   │   ├── cpp/
│   │   │   ├── whisper.cpp/                         # whisper.cpp native C++ library source
│   │   │   ├── whisper-bridge.cpp                   # JNI bridge (RMS gate, beam search, domain prompt)
│   │   │   └── CMakeLists.txt                       # NDK CMake build script
│   │   └── java/com/example/safepaydemo/
│   │       ├── audio/
│   │       │   └── SpeakerphoneManager.kt           # Auto-speakerphone routing for unknown callers
│   │       ├── data/local/
│   │       │   ├── SafePayDatabase.kt               # Room database instance for Scam Vault
│   │       │   ├── ScamLogEntity.kt                 # Flagged call record schema
│   │       │   └── ScamLogDao.kt                    # Database queries for call history
│   │       ├── helper/
│   │       │   └── ProtectedAppsRepository.kt       # Monitored UPI & payment app package registry
│   │       ├── model/
│   │       │   ├── FraudClassifier.kt               # ONNX Runtime inference & DJL HuggingFace tokenizer
│   │       │   ├── ScamKeywordMatcher.kt            # Regex-based explainability keyword tagger
│   │       │   └── RiskLevel.kt                     # Risk probability thresholds (SAFE, WARNING, ALERT)
│   │       ├── service/
│   │       │   └── SafePayOverlayService.kt         # Foreground call-guard service, smoothing & overlay host
│   │       ├── speech/
│   │       │   └── SpeechEvent.kt                   # Partial/Final transcription event models
│   │       ├── stt/
│   │       │   ├── WhisperEngine.kt                 # JNI wrapper for whisper.cpp
│   │       │   ├── AudioRecorder.kt                 # 16kHz PCM circular ring buffer (producer/consumer)
│   │       │   ├── WhisperConfig.kt                 # Sliding window (4s), hop (4s), and thread settings
│   │       │   └── WhisperSpeechCaptureManager.kt   # Continuous STT streaming manager
│   │       ├── telecom/
│   │       │   └── CallManager.kt                   # Active call state & simulated call controller
│   │       └── ui/
│   │           ├── FloatingAlertOverlay.kt          # System-wide floating risk alert banner
│   │           ├── incall/InCallActivity.kt         # Custom in-call screen UI
│   │           └── ...                              # Jetpack Compose screens (Dialer, Scam Vault, UPI Hub, Onboarding)
```

---

## Risk Tiers & Thresholds

| Sustained Fraud Probability | Alert Level | Visual Indicator | Haptic & Guard Behavior |
| :--- | :--- | :--- | :--- |
| **Below 30%** *(or <12 words / <2 windows)* | **Safe** | Green Shield / Banner | Passive monitoring |
| **30% to 70%** | **Yellow Warning** | Amber Overlay Banner | Visual caution + foreground UPI app check |
| **Above 70%** | **Red Alert** | Red Overlay Banner | Haptic vibration pulse + persistent UPI payment warning |

---

## Setup & Development Guide

### Requirements
* **Android Studio:** 2024.1+ (Ladybug / Narwhal or newer) with JDK 17+.
* **Android SDK:** SDK Platform 35+, NDK (Side-by-Side), CMake 3.22.1+.
* **Device:** Physical Android device running **Android 8.0 (API 26) or newer** (emulators generally lack reliable real-time microphone capture).

### 1. Clone the Repository
```bash
git clone https://github.com/YOUR-USERNAME/SafePayDemo.git
cd SafePayDemo
```

### 2. Verify Model Assets
Ensure the Whisper weights (`app/src/main/assets/models/ggml-base.en-q5_1.bin`) and your exported quantized ONNX model plus `tokenizer.json` / `tokenizer_config.json` are placed in `app/src/main/assets/` matching the paths configured in `FraudClassifier.kt`.

### 3. Build & Run on Physical Device
1. Open the `SafePayDemo` root folder in Android Studio and let Gradle + CMake sync.
2. Connect your Android device via USB with **USB Debugging** enabled.
3. Click **Run** (`Shift + F10`) and complete the 3-step onboarding wizard to grant **Microphone**, **Display Over Other Apps**, and **Usage Access** permissions.

---

## Performance Optimization & Benchmarking

* **Release Build Mode:** For accurate latency benchmarking, switch **Active Build Variant** from `debug` to **`release`** in **View → Tool Windows → Build Variants**. Native `-O3` and LTO compiler flags reduce `whisper.cpp` transcription latency by **2x–4x**.
* **On-Device Telemetry:** Capture runtime latency and RAM metrics via ADB:
  ```bash
  adb logcat -c
  adb logcat -s SafePayBench > safepay_device_benchmarks.txt
  ```

---

## Security & Git Policy

The repository `.gitignore` is configured to exclude local environment and build artifacts:
* `local.properties` (local SDK/NDK paths)
* `*.jks` / `*.keystore` (app signing keys)
* `build/` and `.cxx/` (compiled outputs and native CMake caches)
