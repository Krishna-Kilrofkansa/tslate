package com.tslate.app.translation

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Offline NLLB-200 (CTranslate2 INT8) translator: Hindi/English → Kannada.
 *
 * Model on device: filesDir/nllb-600m-ct2-int8/ (model.bin + shared.spm)
 */
class Translator {

    companion object {
        private const val TAG = "Translator"
        const val MODEL_SUBDIR = "nllb-600m-ct2-int8"
        const val SPM_FILENAME = "shared.spm"
        const val TGT_LANG = "kan_Knda"

        init {
            System.loadLibrary("ctranslate2_jni")
        }

        /** Pick NLLB source lang from Whisper output script. */
        fun resolveSrcLang(text: String): String {
            val devanagari = text.count { it.code in 0x0900..0x097F }
            val latin = text.count { it.isLetter() && it.code < 0x0280 }
            return if (devanagari > 0 && devanagari >= latin / 2) "hin_Deva" else "eng_Latn"
        }
    }

    private external fun initModel(modelPath: String, spmPath: String): Long
    private external fun translateText(
        modelPtr: Long,
        text: String,
        srcLang: String,
        tgtLang: String
    ): String
    private external fun freeModel(modelPtr: Long)

    private var modelPtr: Long = 0

    fun loadModel(modelDir: String, spmPath: String) {
        if (modelPtr == 0L) {
            modelPtr = initModel(modelDir, spmPath)
            if (modelPtr == 0L) {
                Log.e(TAG, "Failed to load NLLB model from $modelDir")
            } else {
                Log.i(TAG, "NLLB model ready at $modelDir")
            }
        }
    }

    val isLoaded: Boolean get() = modelPtr != 0L

    suspend fun translate(text: String, srcLang: String = resolveSrcLang(text)): String {
        if (text.isBlank()) return ""
        if (modelPtr == 0L) {
            Log.w(TAG, "Model not loaded")
            return "Translation model not loaded — push nllb-600m-ct2-int8 to app files"
        }
        return withContext(Dispatchers.IO) {
            Log.d(TAG, "translate $srcLang -> $TGT_LANG: $text")
            translateText(modelPtr, text, srcLang, TGT_LANG)
        }
    }

    fun release() {
        if (modelPtr != 0L) {
            freeModel(modelPtr)
            modelPtr = 0L
        }
    }
}
