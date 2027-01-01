#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <string>
#include <vector>
#include <cstdint>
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


// Fast YUV_420_888 to ARGB conversion for the Remove Background video decoder.
// The caller supplies a reusable Java pixel array to avoid allocating a vector and
// copying it into a newly-created jintArray for every decoded frame.
extern "C" JNIEXPORT jboolean JNICALL
Java_com_gitz_aieditor_BackgroundYuvConverter_nativeConvert(
        JNIEnv *env, jobject,
        jobject y_buffer, jobject u_buffer, jobject v_buffer,
        jint width, jint height, jint crop_left, jint crop_top,
        jint y_row_stride, jint y_pixel_stride,
        jint u_row_stride, jint u_pixel_stride,
        jint v_row_stride, jint v_pixel_stride,
        jint y_position, jint u_position, jint v_position,
        jintArray output_pixels) {
    auto *y_data = static_cast<const uint8_t *>(env->GetDirectBufferAddress(y_buffer));
    auto *u_data = static_cast<const uint8_t *>(env->GetDirectBufferAddress(u_buffer));
    auto *v_data = static_cast<const uint8_t *>(env->GetDirectBufferAddress(v_buffer));
    if (y_data == nullptr || u_data == nullptr || v_data == nullptr ||
        output_pixels == nullptr || width <= 0 || height <= 0) return JNI_FALSE;

    const int64_t pixel_count = static_cast<int64_t>(width) * height;
    if (pixel_count <= 0 || pixel_count > env->GetArrayLength(output_pixels)) return JNI_FALSE;
    jint *pixels = env->GetIntArrayElements(output_pixels, nullptr);
    if (pixels == nullptr) return JNI_FALSE;

    for (jint row = 0; row < height; ++row) {
        const jint source_y = row + crop_top;
        for (jint col = 0; col < width; ++col) {
            const jint source_x = col + crop_left;
            const jint yy = y_data[y_position + source_y * y_row_stride +
                                   source_x * y_pixel_stride] & 0xff;
            const jint uv_x = source_x / 2;
            const jint uv_y = source_y / 2;
            const jint u = (u_data[u_position + uv_y * u_row_stride +
                                   uv_x * u_pixel_stride] & 0xff) - 128;
            const jint v = (v_data[v_position + uv_y * v_row_stride +
                                   uv_x * v_pixel_stride] & 0xff) - 128;
            const jint c = std::max(0, yy - 16);
            const jint r = std::clamp((298 * c + 409 * v + 128) >> 8, 0, 255);
            const jint g = std::clamp((298 * c - 100 * u - 208 * v + 128) >> 8, 0, 255);
            const jint b = std::clamp((298 * c + 516 * u + 128) >> 8, 0, 255);
            pixels[static_cast<size_t>(row) * width + col] =
                    static_cast<jint>(0xff000000u |
                    (static_cast<uint32_t>(r) << 16) |
                    (static_cast<uint32_t>(g) << 8) |
                    static_cast<uint32_t>(b));
        }
    }
    env->ReleaseIntArrayElements(output_pixels, pixels, 0);
    return JNI_TRUE;
}


// Applies the same confidence-to-alpha operation to canonical ARGB jint pixels.
// This deliberately avoids AndroidBitmap raw byte access, preserving Android's
// unpremultiplied getPixels()/setPixels() semantics used by the Kotlin path.
extern "C" JNIEXPORT jboolean JNICALL
Java_com_gitz_aieditor_BackgroundYuvConverter_nativeApplyMask(
        JNIEnv *env, jobject, jintArray pixels_array, jfloatArray confidence_array,
        jintArray x_map_array, jintArray y_map_array,
        jint width, jint height, jint mask_width) {
    if (pixels_array == nullptr || confidence_array == nullptr ||
        x_map_array == nullptr || y_map_array == nullptr ||
        width <= 0 || height <= 0 || mask_width <= 0) return JNI_FALSE;
    const jsize pixel_count = env->GetArrayLength(pixels_array);
    const jsize confidence_count = env->GetArrayLength(confidence_array);
    if (pixel_count < width * height || env->GetArrayLength(x_map_array) < width ||
        env->GetArrayLength(y_map_array) < height || confidence_count < mask_width) return JNI_FALSE;

    jint *pixels = env->GetIntArrayElements(pixels_array, nullptr);
    jfloat *confidence = env->GetFloatArrayElements(confidence_array, nullptr);
    jint *x_map = env->GetIntArrayElements(x_map_array, nullptr);
    jint *y_map = env->GetIntArrayElements(y_map_array, nullptr);
    if (pixels == nullptr || confidence == nullptr || x_map == nullptr || y_map == nullptr) {
        if (pixels != nullptr) env->ReleaseIntArrayElements(pixels_array, pixels, JNI_ABORT);
        if (confidence != nullptr) env->ReleaseFloatArrayElements(confidence_array, confidence, JNI_ABORT);
        if (x_map != nullptr) env->ReleaseIntArrayElements(x_map_array, x_map, JNI_ABORT);
        if (y_map != nullptr) env->ReleaseIntArrayElements(y_map_array, y_map, JNI_ABORT);
        return JNI_FALSE;
    }

    for (jint y = 0; y < height; ++y) {
        const jint mask_row = y_map[y] * mask_width;
        const jint source_row = y * width;
        for (jint x = 0; x < width; ++x) {
            const jint index = source_row + x;
            const jfloat value = std::clamp(confidence[mask_row + x_map[x]], 0.0f, 1.0f);
            const jint alpha = static_cast<jint>(value * 255.0f);
            pixels[index] = (pixels[index] & 0x00ffffff) | (alpha << 24);
        }
    }

    env->ReleaseIntArrayElements(pixels_array, pixels, 0);
    env->ReleaseFloatArrayElements(confidence_array, confidence, JNI_ABORT);
    env->ReleaseIntArrayElements(x_map_array, x_map, JNI_ABORT);
    env->ReleaseIntArrayElements(y_map_array, y_map, JNI_ABORT);
    return JNI_TRUE;
}
