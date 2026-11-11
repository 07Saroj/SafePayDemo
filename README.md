# SafePay VoiceGuardian

> **Real-Time On-Device AI Threat Detection against Phone-Based Financial Scams (Vishing & Social Engineering)**

**SafePay VoiceGuardian** is an Android application (Kotlin + Jetpack Compose) that continuously monitors live phone audio streams during calls, transcribes speech locally using an embedded **Whisper STT** engine, and evaluates live transcripts against a dual-engine threat pipeline (**Fast-Path Local Threat Cache** + **DistilBERT ONNX Model**) to detect UPI and mobile banking fraud in real time.

---

## Strict On-Device Processing Boundary

All computation, speech-to-text processing, keyword matching, and ONNX neural inference **remain 100% local to the mobile device**:
* **Zero Network Requests:** Audio and transcripts never leave the phone.
* **100% Offline Capability:** Works without internet connection or Google Play Services.
* **Complete Privacy:** Protects caller confidentiality and financial data.

---

## Architecture & Data Flow
```
┌───────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────┐
│                                           STRICT ON-DEVICE PROCESSING BOUNDARY                                                        │
│                                (All computation, lookup, and scoring remain local to the mobile device)                               │
│                                                                                                                                       │
│                                 ┌─────────────────────── ACOUSTIC PIPELINE ───────────────────────┐                                   │
│                            ┌───►│ [ MFCC and Pitch Extraction ] ──► [ Voice Analysis Module ]     │───┐                               │
│                            │    └──────────────────────────────────────── (SVM or Neural Net) ────┘   │                               │
│  [ Live Audio Stream ] ────┤                                                                          ├───► [ Risk Scoring & ] ──► Safe (<30%)
│  (Real-time mic input)     │    ┌───────────────────── TEXT ANALYSIS PIPELINE ────────────────────┐   │     [ Decision Engine ] ──► Yellow Warning (30-70%)
│                            └───►│ [ Speech to Text ] ──► [ Cleaned Text ] ──► [ NLP Fraud Model ] │───┘                         ──► Red Alert (>70%)
│                                 │ (Whisper or Vosk)       (Transcript)     │   (DistilBERT / BERT)│                                   │
│                                 └─────────────────────────────────────────┼───────────────────────┘                                   │
│                                                                           ▲                                                           │
│                                 ┌─────────────────────────────────────────┴───────────────────────┐                                   │
│                                 │ [ Local Memory / Threat Cache ]                                 │                                   │
│                                 │ (Scam keywords and hotlists)                                    │                                   │
│                                 └─────────────────────────────────────────────────────────────────┘                                   │
└───────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────┘
```
## Project Progress & Capabilities

| Feature | Status | Implementation Details |
| :--- | :---: | :--- |
| **On-Device STT Engine** | **Completed** | Integrated `whisper.cpp` (`ggml-base.en-q5_1.bin`) via C++ NDK JNI bridge with domain prompting, RMS silence gate, and hardware audio FX. |
| **Fast-Path Threat Cache** | **Completed** | `ScamKeywordMatcher` evaluates high-risk triggers (OTP, UPI PIN, AnyDesk, TeamViewer, APK downloads, KYC expiry) in <1ms. |
| **ONNX Fraud Classifier** | **Completed** | Quantized DistilBERT model (`model_quant.onnx`) running via ONNX Runtime & DJL Tokenizer. |
| **Real-Time Performance Monitor** | **Completed** | UI displays live breakdown of STT latency, ONNX model inference latency, and total end-to-end pipeline speed. |
| **Risk Tiering & Alert System** | **Completed** | Dynamic visual banner + haptic vibration pulse when entering Red Alert tier. |

---

## Pending Implementation & Roadmap

| Feature / Module |    Status     | Planned Details |
| :--- |:-------------:| :--- |
| **Acoustic Pipeline (Voice Analysis)** | **On-going**  | Extract MFCCs, pitch, and energy features to train a voice analysis model (SVM / TFLite) for vocal stress and voice cloning detection. |
| **In-Call System Overlay** |  **Pending**  | Implement a `ForegroundService` with `SYSTEM_ALERT_WINDOW` permission to display floating risk alerts over incoming phone calls and UPI apps (GPay, PhonePe, Paytm). |
| **Phone State Broadcast Receiver** |  **Pending**  | Listen to `TelephonyManager.ACTION_PHONE_STATE_CHANGED` to automatically start and stop analysis when a phone call connects or disconnects. |
| **Expanded Multilingual Dataset Fine-Tuning** | **In Future** | Fine-tune the NLP model on an expanded dataset of Indian English, Hinglish, and Hindi scam dialogues with regional loanwords. |

---

## Where Things Live

```
SafePayDemo/
├── app/
│   ├── src/main/
│   │   ├── assets/
│   │   │   ├── models/ggml-base.en-q5_1.bin  # Whisper STT model weights
│   │   │   ├── model_quant.onnx               # Quantized DistilBERT ONNX model
│   │   │   ├── tokenizer.json                 # HuggingFace tokenizer JSON
│   │   │   └── tokenizer_config.json          # Tokenizer config settings
│   │   ├── cpp/
│   │   │   ├── whisper.cpp/                   # whisper.cpp native library source
│   │   │   ├── whisper-bridge.cpp             # JNI bridge (RMS gate, beam search=3, domain prompt)
│   │   │   └── CMakeLists.txt                 # NDK CMake build script
│   │   └── java/com/example/safepaydemo/
│   │       ├── stt/
│   │       │   ├── WhisperEngine.kt           # JNI wrapper for whisper.cpp
│   │       │   ├── AudioRecorder.kt           # 16kHz PCM circular ring buffer (producer/consumer)
│   │       │   ├── WhisperConfig.kt           # Window (4s), Hop (4s), and thread count configuration
│   │       │   └── WhisperSpeechCaptureManager.kt # Continuous STT streaming manager
│   │       ├── model/
│   │       │   ├── ScamKeywordMatcher.kt      # Local Threat Cache & regex trigger engine
│   │       │   ├── FraudClassifier.kt         # ONNX Runtime inference & DJL tokenizer
│   │       │   └── RiskLevel.kt               # Risk thresholds (SAFE, WARNING, ALERT)
│   │       ├── viewmodel/
│   │       │   └── SafePayViewModel.kt        # State management, score fusion, latency calculation
│   │       └── ui/
│   │           ├── SafePayScreen.kt           # Main Jetpack Compose screen & metrics box
│   │           └── RiskBanner.kt              # Dynamic risk header
```

---

## Risk Tiers & Thresholds

| Fraud Probability | Banner Level | Visual Indicator | Haptic Feedback |
| :--- | :--- | :--- | :--- |
| **Below 30%** | **Safe** | Green Banner | None |
| **30% to 70%** | **Yellow Warning** | Amber Banner | None |
| **Above 70%** | **Red Alert** | Red Banner | Single vibration pulse on entry |

---

## Setup & Development Guide for Teammates

### Requirements
* **Android Studio:** 2024.1+ (Ladybug / Narwhal or newer) with JDK 17+.
* **Android SDK:** SDK Platform 37, NDK (Side-by-Side), CMake 3.22.1+.
* **Device:** Physical Android device running **Android 8.0 (API 26) or newer** (Emulators often lack microphone hardware/audio input support).

### 1. Fork & Clone the Repository
```bash
git clone https://github.com/YOUR-USERNAME/SafePayDemo.git
cd SafePayDemo
```

### 2. Verify Asset Files
Ensure the following 4 model files are present inside `app/src/main/assets/`:
* `models/ggml-base.en-q5_1.bin`
* `model_quant.onnx`
* `tokenizer.json`
* `tokenizer_config.json`

### 3. Open in Android Studio
1. Open Android Studio and choose **Open an Existing Project**.
2. Select the `SafePayDemo` root folder.
3. Allow Gradle to sync and compile CMake native libraries.

### 4. Run on Physical Device
1. Connect your Android phone via USB with **USB Debugging** enabled.
2. Select your device from the target dropdown in Android Studio.
3. Click **Run** (`Shift + F10`).
4. Grant the **Microphone Permission** when prompted on startup.

---

## Performance Optimization (Release Mode)

For real-time benchmarking and optimal transcription performance, switch the active build variant to **Release**:
1. Open **View -> Tool Windows -> Build Variants** in Android Studio.
2. Under `:app`, change **Active Build Variant** from `debug` to **`release`**.
3. Re-run the app. C++ LTO and `-O3` compiler optimizations will decrease Whisper STT latency by **2x–4x**.

---

## Security & Git Policy

The repository `.gitignore` is configured to exclude sensitive files:
* `local.properties` (local SDK paths)
* `*.jks` / `*.keystore` (app signing keys)
* `build/` and `.cxx/` (compiled build outputs and NDK caches)
