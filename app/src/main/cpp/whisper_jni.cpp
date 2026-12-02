#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <string>
#include <vector>
#include "whisper.h"

#define LOG_TAG "GitzWhisper"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

struct JavaProgressCallback {
    JNIEnv *env;
    jobject callback;
    jmethodID method;
};

static void whisper_progress(
        whisper_context *, whisper_state *, int progress, void * user_data) {
    auto *data = static_cast<JavaProgressCallback *>(user_data);
    if (data == nullptr || data->env == nullptr || data->callback == nullptr || data->method == nullptr) return;
    data->env->CallVoidMethod(data->callback, data->method, static_cast<jint>(progress));
    if (data->env->ExceptionCheck()) {
        data->env->ExceptionDescribe();
        data->env->ExceptionClear();
    }
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_gitz_aieditor_WhisperNativeEngine_nativeInit(
        JNIEnv *env, jobject, jstring model_path) {
    if (model_path == nullptr) return 0;
    const char *path = env->GetStringUTFChars(model_path, nullptr);
    if (path == nullptr) return 0;
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(path, params);
    env->ReleaseStringUTFChars(model_path, path);
    if (ctx == nullptr) LOGE("Failed to load Whisper model");
    return reinterpret_cast<jlong>(ctx);
}

extern "C" JNIEXPORT void JNICALL
Java_com_gitz_aieditor_WhisperNativeEngine_nativeFree(
        JNIEnv *, jobject, jlong handle) {
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    if (ctx != nullptr) whisper_free(ctx);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_gitz_aieditor_WhisperNativeEngine_nativeTranscribe(
        JNIEnv *env, jobject, jlong handle, jfloatArray audio,
        jstring language, jint requested_threads, jobject progress_callback) {
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    if (ctx == nullptr || audio == nullptr) return -1;

    jfloat *samples = env->GetFloatArrayElements(audio, nullptr);
    if (samples == nullptr) return -2;
    const jsize sample_count = env->GetArrayLength(audio);

    const char *language_chars = language != nullptr
            ? env->GetStringUTFChars(language, nullptr) : nullptr;

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.print_realtime = false;
    params.print_progress = false;
    params.print_timestamps = false;
    params.print_special = false;
    params.translate = false;
    params.language = (language_chars != nullptr && language_chars[0] != '\0')
            ? language_chars : "id";
    params.n_threads = std::max(1, std::min(2, static_cast<int>(requested_threads)));
    params.no_context = true;
    params.single_segment = false;
    params.token_timestamps = true;
    params.greedy.best_of = 1;
    params.temperature = 0.0f;
    params.temperature_inc = 0.0f;
    params.max_tokens = 128;

    JavaProgressCallback callbackData{env, progress_callback, nullptr};
    if (progress_callback != nullptr) {
        jclass callbackClass = env->GetObjectClass(progress_callback);
        callbackData.method = env->GetMethodID(callbackClass, "onProgress", "(I)V");
        if (callbackData.method != nullptr) {
            params.progress_callback = whisper_progress;
            params.progress_callback_user_data = &callbackData;
        }
        env->DeleteLocalRef(callbackClass);
    }

    const int result = whisper_full(ctx, params, samples, sample_count);
    if (language_chars != nullptr) env->ReleaseStringUTFChars(language, language_chars);
    env->ReleaseFloatArrayElements(audio, samples, JNI_ABORT);
    if (result != 0) LOGE("whisper_full failed: %d", result);
    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_gitz_aieditor_WhisperNativeEngine_nativeSegmentCount(
        JNIEnv *, jobject, jlong handle) {
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    return ctx == nullptr ? 0 : whisper_full_n_segments(ctx);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_gitz_aieditor_WhisperNativeEngine_nativeTokenCount(
        JNIEnv *, jobject, jlong handle, jint segment) {
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    if (ctx == nullptr || segment < 0 || segment >= whisper_full_n_segments(ctx)) return 0;
    return whisper_full_n_tokens(ctx, segment);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_gitz_aieditor_WhisperNativeEngine_nativeTokenText(
        JNIEnv *env, jobject, jlong handle, jint segment, jint token) {
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    if (ctx == nullptr || segment < 0 || segment >= whisper_full_n_segments(ctx)
        || token < 0 || token >= whisper_full_n_tokens(ctx, segment)) {
        return env->NewStringUTF("");
    }
    const char *text = whisper_full_get_token_text(ctx, segment, token);
    return env->NewStringUTF(text == nullptr ? "" : text);
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_gitz_aieditor_WhisperNativeEngine_nativeTokenStart(
        JNIEnv *, jobject, jlong handle, jint segment, jint token) {
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    if (ctx == nullptr) return -1;
    const whisper_token_data data = whisper_full_get_token_data(ctx, segment, token);
    return data.t0;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_gitz_aieditor_WhisperNativeEngine_nativeTokenEnd(
        JNIEnv *, jobject, jlong handle, jint segment, jint token) {
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    if (ctx == nullptr) return -1;
    const whisper_token_data data = whisper_full_get_token_data(ctx, segment, token);
    return data.t1;
}
