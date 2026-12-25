/*
 * Copyright (C) 2024 skydoves (Jaewoong Eum)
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

#include <cstdint>
#include <cstring>
#include <mutex>

#include "RenderScriptToolkit.h"
#include "Utils.h"

namespace renderscript {

#define LOG_TAG "renderscript.toolkit.BackgroundBlur"

bool RenderScriptToolkit::backgroundBlur(const uint8_t* src, uint8_t* dst, size_t srcWidth,
                                         size_t srcHeight, size_t cropX, size_t cropY,
                                         size_t cropWidth, size_t cropHeight, int radius) {
    if (cropX + cropWidth > srcWidth || cropY + cropHeight > srcHeight) {
        ALOGE("backgroundBlur: crop region exceeds source bounds");
        return false;
    }
    if (radius < 1 || radius > 25) {
        ALOGE("backgroundBlur: radius must be 1-25, got %d", radius);
        return false;
    }

    const size_t rowBytes = cropWidth * 4;

    // backgroundBlur can run on several threads at once and the buffer is in use until blur returns.
    // blur takes the task mutex inside this lock, never the other way around.
    std::lock_guard<std::mutex> lock(cropMutex);
    if (cropBuffer.size() < rowBytes * cropHeight) {
        cropBuffer.resize(rowBytes * cropHeight);
    }
    // The blur clamps at the edges of its input, so the crop has to be an image of its own.
    for (size_t y = 0; y < cropHeight; y++) {
        memcpy(cropBuffer.data() + y * rowBytes, src + ((cropY + y) * srcWidth + cropX) * 4,
               rowBytes);
    }
    blur(cropBuffer.data(), dst, cropWidth, cropHeight, 4, radius, nullptr);
    return true;
}

}  // namespace renderscript
