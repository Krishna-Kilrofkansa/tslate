# TSlate 🗣️➡️🗣️

**Offline voice translator for Android** — real-time Hindi/Hinglish → Kannada translation built for household communication.

> Speak in Hindi or Hinglish, hear the Kannada translation instantly — no internet required.

---

## 📥 Download Debug APK

| Build | Link | Size |
|-------|------|------|
| `app-debug.apk` (arm64-v8a) | [`app/build/outputs/apk/debug/app-debug.apk`](app/build/outputs/apk/debug/app-debug.apk) | ~33 MB |

> [!IMPORTANT]
> The APK does **not** bundle the models. After installing, push models via ADB:
> ```bash
> adb push models/nllb-600m-ct2-int8 /data/data/com.tslate.app/files/nllb-600m-ct2-int8
> adb push ggml-tiny.bin /data/data/com.tslate.app/files/
> ```

---

## Architecture (Current) — NLLB-200

The current architecture is completely offline, optimized for Android devices with 4–8 GB RAM, targeting **< 10 s end-to-end latency**.

```mermaid
flowchart LR
    subgraph Android Device
        direction LR
        MIC["🎤 Microphone\n(AudioRecord)"]
        WHI["🧠 Whisper.cpp\n(ggml-tiny, JNI)"]
        NORM["🔤 TextNormalizer\n(Kotlin regex)"]
        NLLB["🌐 NLLB-200 600M\n(CTranslate2 INT8, JNI)"]
        TTS["🔊 Android TTS\n(Kannada)"]
    end

    MIC -->|PCM audio| WHI
    WHI -->|Hindi / English text| NORM
    NORM -->|Clean Devanagari / Latin| NLLB
    NLLB -->|Kannada text| TTS
```

### Layer Breakdown

| # | Layer | Technology | Details |
|---|-------|-----------|---------|
| 1 | **Audio Input** | `AudioRecord` (Kotlin) | Tap-to-record / tap-to-stop, short utterances |
| 2 | **Speech-to-Text** | `whisper.cpp` via C++ JNI | Quantized `ggml-tiny.bin`, offline |
| 3 | **Normalization** | Kotlin regex + dictionary | Maps colloquial Hinglish (e.g. "meko") → clean Hindi |
| 4 | **Translation** | NLLB-200 distilled 600M via `CTranslate2` INT8 JNI | `hin_Deva`/`eng_Latn` → `kan_Knda` |
| 5 | **Text-to-Speech** | Android native `TextToSpeech` | Configured for Kannada output |
| 6 | **UI** | Jetpack Compose | Minimal, fast, modern |

### Source Language Routing

Whisper sometimes outputs Latin script for Hindi speech. We route based on Unicode detection:

```mermaid
flowchart TD
    INPUT["Whisper Output"]
    CHECK{"Contains Devanagari?\n(U+0900–U+097F)"}
    HIN["src = hin_Deva"]
    ENG["src = eng_Latn"]
    NLLB["NLLB → kan_Knda"]

    INPUT --> CHECK
    CHECK -->|Yes| HIN
    CHECK -->|No| ENG
    HIN --> NLLB
    ENG --> NLLB
```

---

## Previous Architecture — IndicTrans2 (Abandoned)

We originally attempted to use **IndicTrans2** (`ai4bharat/indictrans2-indic-indic-dist-320M`) with ONNX Runtime.

```mermaid
flowchart LR
    subgraph "Previous Pipeline (Abandoned)"
        direction LR
        MIC2["🎤 Mic"]
        WHI2["🧠 Whisper.cpp"]
        IP["⚙️ IndicProcessor\n(Python dep)"]
        ICU["🔠 ICU Transliteration\n(Devanagari↔Kannada)"]
        IT2["🌐 IndicTrans2\n(ONNX / CTranslate2)"]
        TTS2["🔊 TTS"]
    end

    MIC2 --> WHI2 --> IP --> ICU --> IT2 --> TTS2

    style IP fill:#ff6b6b,color:#fff
    style ICU fill:#ff6b6b,color:#fff
    style IT2 fill:#ff6b6b,color:#fff
```

### Why It Failed

| Problem | Details |
|---------|---------|
| **ONNX Export** | IndicTrans2's custom architecture made ONNX export extremely difficult without heavy modifications |
| **CTranslate2 Conversion** | "No conversion is registered for `IndicTransConfig`" — required manually patching CTranslate2's `transformers.py` to add an `IndicTransLoader` |
| **Vocab Mismatch** | Encoder vocab = 122,706 vs. decoder vocab = 122,672; CTranslate2 expects them to match, requiring hacky zero-padding bypasses |
| **`dtype` kwarg Bug** | CTranslate2's `load_model` passed `dtype=` which broke `IndicTransForConditionalGeneration.__init__`; had to patch to use `torch_dtype` |
| **Android NDK Nightmares** | SentencePiece CMake linking conflicts, missing `__android_log_write`, `Ruy` CPU backend not compiled, `armeabi-v7a` ABI errors |
| **Extra Dependencies** | Required `IndicProcessor` + ICU `Devanagari-Kannada` transliteration on device — too many moving parts |

**Verdict:** Abandoned in favor of **NLLB-200**, which integrates natively with CTranslate2 (no custom loaders), uses a single SentencePiece tokenizer, and needs zero pre/post-processing hacks.

---

## Future Architecture — Sarvam Edge

We plan to vastly simplify the pipeline by migrating to **Sarvam Edge**, which provides direct on-device translation capabilities.

```mermaid
flowchart LR
    subgraph "Future Pipeline (Sarvam Edge)"
        direction LR
        MIC3["🎤 Mic"]
        SARVAM["✨ Sarvam Edge\n(STT + Translation + TTS)"]
        OUT["🔊 Kannada Audio"]
    end

    MIC3 -->|Audio| SARVAM
    SARVAM -->|Translated Audio| OUT

    style SARVAM fill:#4ecdc4,color:#fff,stroke:#2d9e96
```

### What Changes

| Aspect | Current (NLLB) | Future (Sarvam Edge) |
|--------|----------------|---------------------|
| **STT** | whisper.cpp (custom JNI build) | Sarvam Edge built-in |
| **Translation** | NLLB-200 CT2 INT8 (custom JNI build) | Sarvam Edge built-in |
| **TTS** | Android native TTS | Sarvam Edge built-in |
| **Native Code** | ~3 C++ JNI files, CMake, NDK toolchain | SDK integration only |
| **Model Management** | Manual ADB push of ~700 MB models | Managed by Sarvam Edge SDK |
| **Maintenance** | High (custom builds, patches) | Low (SDK updates) |

> [!TIP]
> Sarvam Edge will eliminate the need for maintaining complex CTranslate2 JNI bindings, custom whisper.cpp builds, and manual model deployment — making the app significantly easier to develop and distribute.

---

## Architecture Evolution Summary

```mermaid
timeline
    title TSlate Architecture Evolution
    section Phase 1 (Abandoned)
        IndicTrans2 + ONNX : Custom CTranslate2 patches
                            : IndicProcessor dependency
                            : ICU transliteration
                            : ❌ Too brittle for mobile
    section Phase 2 (Current)
        NLLB-200 + CTranslate2 INT8 : Native CT2 support
                                     : Single SentencePiece tokenizer
                                     : No pre/post processing hacks
                                     : ✅ Stable offline translation
    section Phase 3 (Future)
        Sarvam Edge : Direct on-device translation
                    : SDK-managed models
                    : Minimal native code
                    : 🚀 Push to GitHub
```

---

## Project Structure

```
tslate/
├── app/
│   └── src/main/
│       ├── cpp/                      # Native C++ layer
│       │   ├── CMakeLists.txt        # Build config for JNI libs
│       │   ├── ctranslate2_jni.cpp   # NLLB translation JNI bridge
│       │   ├── jni.c                 # Whisper.cpp JNI bridge
│       │   ├── sentencepiece/        # SentencePiece tokenizer (vendored)
│       │   └── include/              # Whisper + CT2 headers
│       ├── java/com/tslate/app/
│       │   ├── MainActivity.kt       # App entry point + pipeline orchestration
│       │   ├── audio/                # AudioRecorder (mic capture)
│       │   ├── normalization/        # TextNormalizer (Hinglish cleanup)
│       │   ├── translation/          # Translator.kt (NLLB wrapper + lang routing)
│       │   └── tts/                  # TTS wrapper (Kannada playback)
│       └── jniLibs/                  # Pre-compiled .so libraries (arm64-v8a)
├── models/                           # NLLB CT2 INT8 model + Whisper ggml
├── scripts/                          # Download & ADB deploy helpers
├── testing_phase/                    # Desktop validation scripts
├── docs/                             # Integration plans & notes
├── learning.md                       # Development learnings & debugging notes
├── implementation.md                 # Implementation details & progress
└── README.md                         # ← You are here
```

---

## Quick Start

```bash
# 1. Build the APK
./gradlew assembleDebug

# 2. Install on device
adb install app/build/outputs/apk/debug/app-debug.apk

# 3. Push models (not bundled in APK)
adb push models/nllb-600m-ct2-int8 /data/data/com.tslate.app/files/nllb-600m-ct2-int8
adb push ggml-tiny.bin /data/data/com.tslate.app/files/

# 4. Launch the app and start translating!
```

---

## Performance Targets

| Step | Target Latency |
|------|---------------|
| Whisper tiny (STT) | 1–3 s |
| NLLB INT8 beam=1 (Translation) | 5–10 s |
| Android TTS | < 1 s |
| **End-to-end** | **< 15 s** |
