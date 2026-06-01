# NLLB hi→kn integration plan (TSlate Android)

Replace IndicTrans2 with **NLLB-200 distilled 600M (CTranslate2 INT8)** while reusing the existing `libctranslate2.so` + `ctranslate2_jni` stack.

## Why NLLB fits this project

| Concern | IndicTrans2 | NLLB-200 distilled |
|--------|-------------|-------------------|
| hi→kn pair | Supported (`hin_Deva` → `kan_Knda`) | Same FLORES codes |
| Pre/post processor | Requires `IndicProcessor` on device | Not required |
| Tokenizer | Dual SPM (`model.SRC` / `model.TGT`) + custom tags | Single SPM + lang tokens |
| CT2 support | Custom `IndicTransLoader` patches | Native NLLB/M2M100 path |
| English fallback | Separate en-indic checkpoint | Same model: `eng_Latn` → `kan_Knda` |

## Architecture (unchanged layers)

```
Mic → Whisper (hi) → TextNormalizer → NLLB CT2 (JNI) → Kannada text → Android TTS
```

Only the **translation box** changes. Whisper + TTS stay as-is.

## Model artifact

- **Repo:** `AlaminI/nllb-200-600M-ct2-int8` (~600 MB INT8)
- **Local path:** `models/nllb-600m-ct2-int8/`
- **On device:** `/data/data/com.tslate.app/files/nllb-600m-ct2-int8/`
- **Do not bundle in APK** — push via ADB or first-run download.

Required files on device:

- `model.bin`
- `config.json`
- `shared.spm` (SentencePiece; name may vary — script copies canonical name)

## NLLB token contract (must match HF exactly)

Source side (`hin_Deva` example):

```
[hin_Deva] + SentencePiece(text) + [</s>]
```

Decoder prefix:

```
[kan_Knda]
```

CTranslate2 call:

```python
results = translator.translate_batch(
    [source_tokens],
    target_prefix=[[tgt_lang]],
    beam_size=1,           # mobile: greedy/beam=1 first
    max_decoding_length=128,
)
```

Decode: strip `kan_Knda`, `</s>`, then SPM-decode remaining pieces.

JNI implements the same string-token flow (no Python on device).

## Source language routing (Whisper mismatch fix)

Whisper often outputs **Latin** Hindi/English. Route before translation:

| Detected script | `src_lang` | Notes |
|-----------------|------------|-------|
| Devanagari (U+0900–U+097F) | `hin_Deva` | Best for Hindi speech transcribed in Devanagari |
| Otherwise (Latin) | `eng_Latn` | Roman Hindi / Hinglish / English from Whisper |
| Target (always) | `kan_Knda` | Output is already Kannada script — **no ICU transliteration** |

`Translator.resolveSrcLang(text)` implements this heuristic in Kotlin.

## JNI API (simplified)

```kotlin
// Translator.kt
external fun initModel(modelDir: String, spmPath: String): Long
external fun translateText(modelPtr: Long, text: String, srcLang: String, tgtLang: String): String
external fun freeModel(modelPtr: Long)
```

C++ changes vs IndicTrans2:

- One `SentencePieceProcessor` (not two).
- Source tokens: `src_lang + spm.Encode(text) + "</s>"`.
- `target_prefix = { tgt_lang }`.
- No `IndicProcessor`, no `Devanagari-Kannada` ICU step.

## Deployment steps

### 1. Download (desktop)

```powershell
cd c:\projects\tslate
.\translation-env\Scripts\python.exe scripts\download_nllb_model.py
```

### 2. Validate (desktop)

```powershell
.\translation-env\Scripts\python.exe testing_phase\test_nllb.py
```

### 3. Push to phone

```powershell
.\scripts\deploy_nllb_adb.ps1
adb push models\nllb-600m-ct2-int8 /data/data/com.tslate.app/files/nllb-600m-ct2-int8
```

Also push Whisper: `adb push ggml-tiny.bin /data/data/com.tslate.app/files/`

### 4. Build & run app

Gradle already links `ctranslate2_jni` + `libctranslate2.so` (arm64-v8a).

## Performance targets (Phase 1)

| Step | Target |
|------|--------|
| Whisper tiny | 1–3 s |
| NLLB INT8 beam=1 | 2–6 s |
| TTS | < 1 s |
| **Total** | < 10 s |

Tune later: `beam_size`, `max_decoding_length`, shorter recordings.

## Future optimizations (Phase 2+)

1. **First-run download** — WorkManager + HF snapshot into `filesDir`.
2. **Roman Hindi bridge** — Optional `indic-transliteration` on device before `hin_Deva` (better than `eng_Latn` for Hinglish).
3. **Smaller model** — Distilled 1.3B is too large; stay on 600M or explore 200M if quality suffices.
4. **GPU/NPU** — CT2 CUDA/CoreML not applicable on Android CPU path today.

## Files touched in this migration

| File | Change |
|------|--------|
| `app/src/main/cpp/ctranslate2_jni.cpp` | NLLB tokenization |
| `app/.../translation/Translator.kt` | API + `resolveSrcLang` |
| `app/.../MainActivity.kt` | Model paths, remove ICU |
| `scripts/download_nllb_model.py` | HF download |
| `scripts/deploy_nllb_adb.ps1` | ADB helper |
| `testing_phase/test_nllb.py` | Desktop smoke test |

## Rollback

IndicTrans2 artifacts were removed from the app and device storage. NLLB is the only translation backend.
