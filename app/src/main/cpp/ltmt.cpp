#include <jni.h>

#include <memory>
#include <mutex>
#include <string>
#include <vector>

#include <ctranslate2/translator.h>
#include <sentencepiece_processor.h>

namespace {

struct Engine {
    std::unique_ptr<ctranslate2::Translator> translator;
    sentencepiece::SentencePieceProcessor source;
    sentencepiece::SentencePieceProcessor target;
    std::string compute;
};

std::string from_jstring(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    std::string out = chars == nullptr ? std::string() : std::string(chars);
    if (chars != nullptr) env->ReleaseStringUTFChars(value, chars);
    return out;
}

jstring to_jstring(JNIEnv* env, const std::string& value) {
    return env->NewStringUTF(value.c_str());
}

void throw_runtime(JNIEnv* env, const std::string& message) {
    jclass type = env->FindClass("java/lang/RuntimeException");
    if (type != nullptr) env->ThrowNew(type, message.c_str());
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_livetranslator_app_translate_NativeMt_open(
    JNIEnv* env,
    jobject,
    jstring model_dir,
    jstring source_spm,
    jstring target_spm,
    jstring compute_type) {
    try {
        auto engine = std::make_unique<Engine>();
        const std::string model = from_jstring(env, model_dir);
        const std::string source = from_jstring(env, source_spm);
        const std::string target = from_jstring(env, target_spm);
        engine->compute = from_jstring(env, compute_type);
        if (!engine->source.Load(source).ok()) {
            throw_runtime(env, "Could not load the source tokenizer.");
            return 0;
        }
        if (target == source) {
            if (!engine->target.Load(source).ok()) {
                throw_runtime(env, "Could not load the tokenizer.");
                return 0;
            }
        } else if (!engine->target.Load(target).ok()) {
            throw_runtime(env, "Could not load the target tokenizer.");
            return 0;
        }
        ctranslate2::ComputeType compute = ctranslate2::ComputeType::INT8;
        if (engine->compute == "int16") compute = ctranslate2::ComputeType::INT16;
        if (engine->compute == "float32") compute = ctranslate2::ComputeType::FLOAT32;
        engine->translator = std::make_unique<ctranslate2::Translator>(
            model,
            ctranslate2::Device::CPU,
            compute,
            std::vector<int>{0},
            false,
            ctranslate2::ReplicaPoolConfig{1, 4});
        return reinterpret_cast<jlong>(engine.release());
    } catch (const std::exception& error) {
        throw_runtime(env, error.what());
        return 0;
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_livetranslator_app_translate_NativeMt_translate(
    JNIEnv* env,
    jobject,
    jlong handle,
    jstring text,
    jstring source_prefix,
    jstring target_prefix,
    jboolean add_eos) {
    auto* engine = reinterpret_cast<Engine*>(handle);
    if (engine == nullptr || engine->translator == nullptr) {
        throw_runtime(env, "Translator is not open.");
        return nullptr;
    }
    try {
        std::vector<std::string> pieces;
        engine->source.Encode(from_jstring(env, text), &pieces);
        std::vector<std::string> source;
        const std::string prefix = from_jstring(env, source_prefix);
        if (!prefix.empty()) source.push_back(prefix);
        source.insert(source.end(), pieces.begin(), pieces.end());
        if (add_eos == JNI_TRUE) source.push_back("</s>");

        ctranslate2::TranslationOptions options;
        options.beam_size = 2;
        options.max_decoding_length = 128;
        std::vector<std::vector<std::string>> batch{source};
        std::vector<ctranslate2::TranslationResult> results;
        const std::string target = from_jstring(env, target_prefix);
        if (target.empty()) {
            results = engine->translator->translate_batch(batch, options);
        } else {
            std::vector<std::vector<std::string>> prefixes{{target}};
            results = engine->translator->translate_batch(batch, prefixes, options);
        }
        if (results.empty() || results[0].hypotheses.empty()) {
            return to_jstring(env, "");
        }
        std::vector<std::string> hypothesis = results[0].hypotheses[0];
        if (!target.empty() && !hypothesis.empty() && hypothesis.front() == target) {
            hypothesis.erase(hypothesis.begin());
        }
        if (!hypothesis.empty() && hypothesis.back() == "</s>") hypothesis.pop_back();
        std::string decoded;
        engine->target.Decode(hypothesis, &decoded);
        return to_jstring(env, decoded);
    } catch (const std::exception& error) {
        throw_runtime(env, error.what());
        return nullptr;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_livetranslator_app_translate_NativeMt_close(JNIEnv*, jobject, jlong handle) {
    delete reinterpret_cast<Engine*>(handle);
}
