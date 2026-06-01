# Implementation Details

## Goal
Build an Android-only offline multilingual voice translation app focused on real-time household communication between Hindi/Hinglish-speaking users and Kannada-speaking househelp/workers.

## Architecture
1. **Audio Input Layer:** Android microphone capture via `AudioRecord`, using a tap-to-record/tap-to-stop interaction model. Short utterances optimized for whisper.cpp.
2. **Speech Recognition Layer:** `whisper.cpp` (C++ via JNI) using quantized `ggml-tiny.bin` or `base` models for fast offline inference.
3. **Normalization Layer:** Deterministic Kotlin-based cleanup layer using regex and dictionary replacements to map colloquial Hinglish (e.g., "meko") to clean Hindi.
4. **Translation Layer:** `nllb-200-distilled-600M` (CTranslate2 INT8, `hin_Deva`/`eng_Latn` → `kan_Knda`) via existing `ctranslate2_jni` bindings.
5. **Text to Speech Layer:** Android native `TextToSpeech` engine configured for Kannada.
6. **User Interface:** Jetpack Compose Minimal UI.

## Setup Steps
*(To be populated as steps are executed)*

## Folder Structure
```text
app/                 # Android Jetpack Compose app module
models/              # Stores the converted CTranslate2 models and whisper ggml models
whisper/             # C++ JNI bindings and Whisper Engine Kotlin wrapper
translation/         # CTranslate2 JNI bindings and Translation pipeline
normalization/       # Text cleanup utilities
tts/                 # TextToSpeech wrappers
ui/                  # Jetpack Compose UI screens
docs/                # Any additional documentation
```

## Milestones
- Phase 1: Microphone recording + whisper.cpp integration
- Phase 2: Normalization pipeline + NLLB CT2 integration (replaces IndicTrans2)
- Phase 3: Android native TTS + Kannada playback
- Phase 4: Latency optimization + UI polishing + offline packaging

## Dependencies
*(To be updated as dependencies are added)*
- `CTranslate2` (compiled from source for Android)
- Jetpack Compose
- `whisper.cpp` Android JNI

## Android Integration Steps
*(To be detailed)*

## Optimization Notes
*(To be detailed during optimization phase)*

## Implementation Progress
- [x] Initialized architecture documentation.
- [x] Compiled `libctranslate2.so` natively using Android NDK.
- [x] Developed Android JNI wrapper for CTranslate2.
- [x] Migrated translation from IndicTrans2 to NLLB-200 CT2 INT8 (`hin_Deva`/`eng_Latn` → `kan_Knda`).
