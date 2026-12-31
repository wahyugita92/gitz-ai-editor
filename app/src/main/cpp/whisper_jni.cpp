#include <jni.h>
#include <android/log.h>
#include <android/bitmap.h>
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
// The plane buffers are direct buffers supplied by MediaCodec Image.
extern "C" JNIEXPORT jintArray JNICALL
Java_com_gitz_aieditor_BackgroundYuvConverter_nativeConvert(
        JNIEnv *env, jobject,
        jobject y_buffer, jobject u_buffer, jobject v_buffer,
        jint width, jint height, jint crop_left, jint crop_top,
        jint y_row_stride, jint y_pixel_stride,
        jint u_row_stride, jint u_pixel_stride,
        jint v_row_stride, jint v_pixel_stride,
        jint y_position, jint u_position, jint v_position) {
    auto *y_data = static_cast<const uint8_t *>(env->GetDirectBufferAddress(y_buffer));
    auto *u_data = static_cast<const uint8_t *>(env->GetDirectBufferAddress(u_buffer));
    auto *v_data = static_cast<const uint8_t *>(env->GetDirectBufferAddress(v_buffer));
    if (y_data == nullptr || u_data == nullptr || v_data == nullptr ||
        width <= 0 || height <= 0) return nullptr;

    std::vector<jint> pixels(static_cast<size_t>(width) * height);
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
    jintArray result = env->NewIntArray(width * height);
    if (result != nullptr) {
        env->SetIntArrayRegion(result, 0, width * height, pixels.data());
    }
    return result;
}


// Apply a segmentation alpha mask directly to a mutable RGBA_8888 bitmap.
// The bitmap is premultiplied in place so Canvas can composite it correctly.
extern "C" JNIEXPORT jboolean JNICALL
Java_com_gitz_aieditor_BackgroundYuvConverter_nativeApplyMask(
        JNIEnv *env, jobject, jobject source_bitmap, jfloatArray confidence_array,
        jint mask_width, jint mask_height) {
    if (source_bitmap == nullptr || confidence_array == nullptr ||
        mask_width <= 0 || mask_height <= 0) return JNI_FALSE;

    AndroidBitmapInfo info{};
    if (AndroidBitmap_getInfo(env, source_bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || info.width == 0 || info.height == 0) {
        return JNI_FALSE;
    }
    const jlong required = static_cast<jlong>(mask_width) * mask_height;
    if (required <= 0 || required > env->GetArrayLength(confidence_array)) return JNI_FALSE;

    jfloat *confidence = env->GetFloatArrayElements(confidence_array, nullptr);
    if (confidence == nullptr) return JNI_FALSE;
    void *pixels_void = nullptr;
    if (AndroidBitmap_lockPixels(env, source_bitmap, &pixels_void) != ANDROID_BITMAP_RESULT_SUCCESS ||
        pixels_void == nullptr) {
        env->ReleaseFloatArrayElements(confidence_array, confidence, JNI_ABORT);
        return JNI_FALSE;
    }

    auto *pixels = static_cast<uint8_t *>(pixels_void);
    const bool premultiplied = (info.flags & ANDROID_BITMAP_FLAGS_ALPHA_PREMUL) != 0;
    for (uint32_t y = 0; y < info.height; ++y) {
        const int my = std::clamp(
                static_cast<int>(((static_cast<float>(y) + 0.5f) * mask_height) / info.height),
                0, mask_height - 1);
        uint8_t *row = pixels + static_cast<size_t>(y) * info.stride;
        for (uint32_t x = 0; x < info.width; ++x) {
            const int mx = std::clamp(
                    static_cast<int>(((static_cast<float>(x) + 0.5f) * mask_width) / info.width),
                    0, mask_width - 1);
            const size_t pixel_index = static_cast<size_t>(x) * 4;
            const float value = std::clamp(confidence[static_cast<size_t>(my) * mask_width + mx], 0.0f, 1.0f);
            const uint8_t alpha = static_cast<uint8_t>(value * 255.0f);
            row[pixel_index + 3] = alpha;
            if (premultiplied) {
                row[pixel_index + 0] = static_cast<uint8_t>((row[pixel_index + 0] * alpha + 127) / 255);
                row[pixel_index + 1] = static_cast<uint8_t>((row[pixel_index + 1] * alpha + 127) / 255);
                row[pixel_index + 2] = static_cast<uint8_t>((row[pixel_index + 2] * alpha + 127) / 255);
            }
        }
    }

    AndroidBitmap_unlockPixels(env, source_bitmap);
    env->ReleaseFloatArrayElements(confidence_array, confidence, JNI_ABORT);
    return JNI_TRUE;
}
