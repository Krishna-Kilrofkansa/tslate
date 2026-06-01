#include <jni.h>
#include <string>
#include <vector>
#include <android/log.h>
#include "ctranslate2/translator.h"
#include "sentencepiece_processor.h"

#define TAG "NLLBJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static const char* kEosToken = "</s>";

struct NllbEngine {
    ctranslate2::Translator* translator = nullptr;
    sentencepiece::SentencePieceProcessor spm;
};

extern "C"
JNIEXPORT jlong JNICALL
Java_com_tslate_app_translation_Translator_initModel(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring model_path,
    jstring spm_path) {
    const char* model_path_cstr = env->GetStringUTFChars(model_path, nullptr);
    const char* spm_path_cstr = env->GetStringUTFChars(spm_path, nullptr);

    auto* engine = new NllbEngine();

    try {
        engine->translator = new ctranslate2::Translator(
            model_path_cstr,
            ctranslate2::Device::CPU,
            ctranslate2::ComputeType::DEFAULT);
        LOGI("Loaded NLLB CT2 model from %s", model_path_cstr);

        auto spm_status = engine->spm.Load(spm_path_cstr);
        if (!spm_status.ok()) {
            LOGE("Failed to load SentencePiece: %s", spm_status.ToString().c_str());
            delete engine->translator;
            delete engine;
            engine = nullptr;
        } else {
            LOGI("Loaded SentencePiece from %s", spm_path_cstr);
        }
    } catch (const std::exception& e) {
        LOGE("initModel failed: %s", e.what());
        if (engine->translator) {
            delete engine->translator;
        }
        delete engine;
        engine = nullptr;
    }

    env->ReleaseStringUTFChars(model_path, model_path_cstr);
    env->ReleaseStringUTFChars(spm_path, spm_path_cstr);

    return engine ? reinterpret_cast<jlong>(engine) : 0;
}

static bool is_skipped_token(const std::string& token, const std::string& src_lang, const std::string& tgt_lang) {
    return token == kEosToken || token == "<s>" || token == src_lang || token == tgt_lang;
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_tslate_app_translation_Translator_translateText(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong model_ptr,
    jstring text,
    jstring src_lang,
    jstring tgt_lang) {
    if (model_ptr == 0) {
        LOGE("Invalid engine pointer");
        return env->NewStringUTF("");
    }

    auto* engine = reinterpret_cast<NllbEngine*>(model_ptr);
    const char* text_cstr = env->GetStringUTFChars(text, nullptr);
    const char* src_lang_cstr = env->GetStringUTFChars(src_lang, nullptr);
    const char* tgt_lang_cstr = env->GetStringUTFChars(tgt_lang, nullptr);

    std::string input_text(text_cstr);
    std::string src_lang_str(src_lang_cstr);
    std::string tgt_lang_str(tgt_lang_cstr);

    env->ReleaseStringUTFChars(text, text_cstr);
    env->ReleaseStringUTFChars(src_lang, src_lang_cstr);
    env->ReleaseStringUTFChars(tgt_lang, tgt_lang_cstr);

    try {
        // NLLB source: [src_lang] + SPM(text) + [</s>]
        std::vector<std::string> pieces;
        engine->spm.Encode(input_text, &pieces);

        std::vector<std::string> source_tokens;
        source_tokens.reserve(pieces.size() + 2);
        source_tokens.push_back(src_lang_str);
        for (const auto& piece : pieces) {
            source_tokens.push_back(piece);
        }
        source_tokens.push_back(kEosToken);

        std::vector<std::vector<std::string>> batch_source = {source_tokens};
        std::vector<std::vector<std::string>> batch_target_prefix = {{tgt_lang_str}};

        ctranslate2::TranslationOptions options;
        options.beam_size = 1;
        options.max_decoding_length = 128;

        std::vector<ctranslate2::TranslationResult> results =
            engine->translator->translate_batch(batch_source, batch_target_prefix, options);

        if (!results.empty() && !results[0].hypotheses.empty() && !results[0].hypotheses[0].empty()) {
            const auto& hyp = results[0].hypotheses[0];
            std::vector<std::string> clean_pieces;
            clean_pieces.reserve(hyp.size());
            for (const auto& token : hyp) {
                if (!is_skipped_token(token, src_lang_str, tgt_lang_str)) {
                    clean_pieces.push_back(token);
                }
            }

            std::string decoded_text;
            engine->spm.Decode(clean_pieces, &decoded_text);
            LOGI("Translation: %s", decoded_text.c_str());
            return env->NewStringUTF(decoded_text.c_str());
        }
    } catch (const std::exception& e) {
        LOGE("translateText failed: %s", e.what());
    }

    return env->NewStringUTF("");
}

extern "C"
JNIEXPORT void JNICALL
Java_com_tslate_app_translation_Translator_freeModel(JNIEnv* /*env*/, jobject /*thiz*/, jlong model_ptr) {
    if (model_ptr != 0) {
        auto* engine = reinterpret_cast<NllbEngine*>(model_ptr);
        delete engine->translator;
        delete engine;
        LOGI("Freed NLLB engine");
    }
}
