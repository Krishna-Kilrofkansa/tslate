# Development Learnings & Notes

## Debugging Notes
- **CTranslate2 Converter for IndicTrans2:** `ai4bharat/indictrans2-indic-indic-dist-320M` is structurally similar to standard `MBart/Bart` models, but it uses custom config names (`encoder_normalize_before`, `encoder_embed_dim`). It failed initially because "No conversion is registered for IndicTransConfig". We had to manually modify `CTranslate2/python/ctranslate2/converters/transformers.py` to add an `IndicTransLoader`.
- **Vocab Mismatch Issue:** The custom architecture defines separate vocabulary sizes (`encoder_vocab_size=122706`, `decoder_vocab_size=122672`). CTranslate2 expects them to match the tokenizer's tokens. We patched `get_vocabulary` and `set_vocabulary` to zero-pad the source vocabulary to 122706 to bypass validation.
- **Transformers dtype kwarg Issue:** We also discovered `CTranslate2`'s `load_model` method was passing `dtype=` keyword argument, which caused `IndicTransForConditionalGeneration.__init__` to fail. We resolved this by patching it to pop `dtype` and pass `torch_dtype` instead.

## Dependency Issues Faced
- **Android NDK C++ Linking Conflicts:** 
  - When linking SentencePiece via CMake's `add_subdirectory`, we encountered issues where `spm_encode` and other training binaries would fail to compile because they required `__android_log_write` but didn't link the Android `log` library by default. We solved this by patching `sentencepiece/src/CMakeLists.txt` to properly respect the `SPM_BUILD_BIN=OFF` flag to skip compiling executables entirely.
  - CMake threw an error about mixing keyword and non-keyword arguments (`target_link_libraries`). SentencePiece uses `INTERFACE`, so when we linked `sentencepiece-static` to `${LOG_LIB}`, we had to explicitly use `PUBLIC` to satisfy CMake's strict scoping rules.
- **Whisper.cpp Integration:** 
  - `whisper.cpp` requires `WHISPER_VERSION` to be explicitly defined during compilation, which we passed via `target_compile_definitions`.
  - The repository's structure updated recently to split `whisper.h` and `whisper.cpp` into `include/` and `src/` directories, requiring us to update our CMake include paths.
- **C++17 Requirement:** The underlying `abseil-cpp` library used by SentencePiece required bumping our Android NDK C++ standard from `c++14` to `c++17`.
- **ABI Restrictions:** When running the final Gradle build, we encountered a `ninja: error` regarding missing `libctranslate2.so` for the `armeabi-v7a` architecture. This is because we only compiled the CTranslate2 binary for 64-bit ARM (`arm64-v8a`). We updated `app/build.gradle.kts` to restrict the ABI filters to only `arm64-v8a`, which is standard for modern devices anyway.
- **Hardware-Specific Compute Limitations:** Even though we exported the model with `int8` quantization, hardcoding `ctranslate2::ComputeType::INT8` inside our C++ wrapper caused CTranslate2 to throw an initialization exception on the Android device (`Requested int8 compute type, but the target device or backend do not support efficient int8 computation`). We resolved this by changing it to `ctranslate2::ComputeType::DEFAULT`, which allows CTranslate2 to intelligently fallback to the fastest supported precision on the user's specific chipset.
- **Missing CPU Backend (`No SGEMM backend on CPU`):** Even after fixing the compute type, inference failed because the `libctranslate2.so` was originally compiled WITHOUT any CPU math backend (`WITH_RUY=OFF`). Without an SGEMM backend (like OpenBLAS, MKL, or Ruy), CTranslate2 cannot perform any neural network operations on the CPU. We fixed this by manually recompiling CTranslate2 from source using CMake and ninja with `-DWITH_RUY=ON` (and disabling MKL/OpenMP requirements), and copied the new `libctranslate2.so` into the Android project's `jniLibs` folder.

## Benchmark Observations
*(To be populated during testing)*

## Latency Findings
*(To be populated during testing)*

## Model Comparisons
- **IndicTrans2 Integration:** We originally planned to use ONNX Runtime, but IndicTrans2's custom architecture makes ONNX export extremely difficult without heavy modifications. Since true offline performance for South Indian languages is critical, the best path is to use **CTranslate2**.
  - **Why CTranslate2?** It natively supports the custom architecture through AI4Bharat's CTranslate2 exports, and it provides massive speed and memory improvements using INT8 quantization, making it ideal for 4GB-8GB RAM Android devices.
  - **What's Needed:** CTranslate2 must be compiled for Android (via NDK) using a custom `CMakeLists.txt` build. Once built, a JNI wrapper must be written in C++ to expose the translation function to our `Translator.kt` class. This is marked as a "Hard" task due to the complex C++ build environment required for Android, but the Kotlin boilerplate has been provided to hook into it.

## Architectural Decisions
- **Jetpack Compose:** Chosen for a minimal, fast, and modern UI.
- **ONNX Runtime:** Chosen over native PyTorch for Android to improve latency and reduce app footprint for `IndicTrans2`.
- **Whisper.cpp JNI:** Chosen over other STT implementations for its optimized C++ performance on mid-range devices.
- **Android Native TTS:** Used as a fallback instead of a generative TTS model because immediate real-time response (< 5s total latency) is the highest priority.

## Lessons Learned
- **NLLB replaces IndicTrans2 on Android:** Use `AlaminI/nllb-200-600M-ct2-int8` with existing `ctranslate2_jni`. Token format: `[src_lang] + SPM(text) + </s>`, decoder prefix `[kan_Knda]`. No `IndicProcessor`, no ICU `Devanagari-Kannada` step.
- **SPM file not in CT2 repo:** The INT8 CT2 snapshot ships `tokenizer.json` only; copy `sentencepiece.bpe.model` from `facebook/nllb-200-distilled-600M` as `shared.spm` for JNI.
- **Whisper script routing:** Devanagari → `hin_Deva`; Latin → `eng_Latn`. Roman Hinglish still translates poorly via `eng_Latn` — needs transliteration to Devanagari for best hi→kn quality.
- **Desktop validation:** `testing_phase/test_nllb.py` — Hindi and English sentences translate to Kannada in ~20s CPU.
