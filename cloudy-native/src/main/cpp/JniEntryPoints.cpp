/*
 * Copyright (C) 2021 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

#include <android/bitmap.h>
#include <cassert>
#include <cstdint>
#include <jni.h>

#include "RenderScriptToolkit.h"
#include "Utils.h"

#define LOG_TAG "renderscript.toolkit.JniEntryPoints"

using namespace renderscript;

class BitmapGuard {
private:
    JNIEnv *env;
    jobject bitmap;
    AndroidBitmapInfo info;
    void *bytes;
    bool valid;

public:
    BitmapGuard(JNIEnv *env, jobject jBitmap) : env{env}, bitmap{jBitmap}, bytes{nullptr} {
        valid = false;
        if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) {
            ALOGE("AndroidBitmap_getInfo failed");
            return;
        }
        if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
            ALOGE("AndroidBitmap in the wrong format");
            return;
        }
        if (info.stride != static_cast<uint64_t>(info.width) * 4) {
            ALOGE("Extra padding per line is not supported. width=%u stride=%u", info.width,
                  info.stride);
            return;
        }
        if (AndroidBitmap_lockPixels(env, bitmap, &bytes) != ANDROID_BITMAP_RESULT_SUCCESS) {
            ALOGE("AndroidBitmap_lockPixels failed");
            return;
        }
        valid = true;
    }

    ~BitmapGuard() {
        if (valid) {
            AndroidBitmap_unlockPixels(env, bitmap);
        }
    }

    uint8_t *get() const {
        // assert() is a no-op under NDEBUG (release), so callers must gate on isValid().
        assert(valid);
        return reinterpret_cast<uint8_t *>(bytes);
    }

    bool isValid() const { return valid; }

    int width() const { return info.width; }

    int height() const { return info.height; }
};

/**
 * The kernels index their buffers purely from the sizes they are given, so every condition that keeps
 * them in bounds is checked here. Signed 64-bit arithmetic keeps a negative or huge offset from
 * wrapping into range.
 */
static bool canBlur(const BitmapGuard &src, const BitmapGuard &dst, int64_t cropX, int64_t cropY,
                    int radius) {
    if (!src.isValid() || !dst.isValid()) {
        return false;
    }
    if (src.get() == dst.get()) {
        ALOGE("The source and destination must not share pixels");
        return false;
    }
    if (radius < 1 || radius > 25) {
        ALOGE("The radius should be between 1 and 25. %d provided", radius);
        return false;
    }
    if (cropX < 0 || cropY < 0 || cropX + dst.width() > src.width() ||
        cropY + dst.height() > src.height()) {
        ALOGE("The region (%lld, %lld) %dx%d exceeds the %dx%d source",
              static_cast<long long>(cropX), static_cast<long long>(cropY), dst.width(),
              dst.height(), src.width(), src.height());
        return false;
    }
    return true;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_skydoves_cloudy_internals_render_RenderScriptToolkit_createNative(JNIEnv * /*env*/,
                                                                              jobject /*thiz*/) {
    return reinterpret_cast<jlong>(new RenderScriptToolkit());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_skydoves_cloudy_internals_render_RenderScriptToolkit_nativeBlurBitmap(
        JNIEnv *env, jobject /*thiz*/, jlong native_handle, jobject input_bitmap,
        jobject output_bitmap, jint radius) {
    RenderScriptToolkit *toolkit = reinterpret_cast<RenderScriptToolkit *>(native_handle);
    BitmapGuard input{env, input_bitmap};
    BitmapGuard output{env, output_bitmap};
    if (!canBlur(input, output, 0, 0, radius)) {
        return JNI_FALSE;
    }
    if (input.width() != output.width() || input.height() != output.height()) {
        ALOGE("The output is %dx%d but the input is %dx%d", output.width(), output.height(),
              input.width(), input.height());
        return JNI_FALSE;
    }

    toolkit->blur(input.get(), output.get(), input.width(), input.height(), radius);
    return JNI_TRUE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_skydoves_cloudy_internals_render_RenderScriptToolkit_nativeBackgroundBlur(
        JNIEnv *env, jobject /*thiz*/, jlong native_handle,
        jobject src_bitmap, jobject dst_bitmap,
        jint cropX, jint cropY,
        jint radius) {
    RenderScriptToolkit *toolkit = reinterpret_cast<RenderScriptToolkit *>(native_handle);
    BitmapGuard src{env, src_bitmap};
    BitmapGuard dst{env, dst_bitmap};

    if (!canBlur(src, dst, cropX, cropY, radius)) {
        return JNI_FALSE;
    }

    if (!toolkit->backgroundBlur(src.get(), dst.get(), src.width(), cropX, cropY, dst.width(),
                                 dst.height(), radius)) {
        ALOGE("No memory to crop a %dx%d region", dst.width(), dst.height());
        return JNI_FALSE;
    }
    return JNI_TRUE;
}