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

#include <algorithm>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <new>

#include "RenderScriptToolkit.h"
#include "Utils.h"

namespace renderscript {

/**
 * Averages blocks of reduce x reduce pixels of the image at in into one row of pixels at out. Blocks
 * that reach past the image average only the pixels inside, so nothing dark bleeds in at the edges.
 */
static void averageRow(const uint8_t* in, size_t stride, size_t inWidth, size_t blockHeight,
                       size_t reduce, uint8_t* out) {
    for (size_t left = 0; left < inWidth; left += reduce, out += 4) {
        const size_t blockWidth = std::min(reduce, inWidth - left);
        uint32_t sum[4] = {};
        for (size_t y = 0; y < blockHeight; y++) {
            const uint8_t* pixel = in + y * stride + left * 4;
            for (size_t x = 0; x < blockWidth; x++, pixel += 4) {
                for (size_t c = 0; c < 4; c++) {
                    sum[c] += pixel[c];
                }
            }
        }
        const uint32_t count = blockWidth * blockHeight;
        for (size_t c = 0; c < 4; c++) {
            out[c] = static_cast<uint8_t>((sum[c] + count / 2) / count);
        }
    }
}

bool RenderScriptToolkit::backgroundBlur(const uint8_t* src, uint8_t* dst, size_t srcWidth,
                                         size_t cropX, size_t cropY,
                                         size_t cropWidth, size_t cropHeight, float radius,
                                         size_t reduce) {
    const size_t width = divideRoundingUp(cropWidth, reduce);
    const size_t height = divideRoundingUp(cropHeight, reduce);
    const size_t rowBytes = width * 4;

    // backgroundBlur can run on several threads at once and the buffer is in use until blur returns.
    // blur takes the task mutex inside this lock, never the other way around.
    std::lock_guard<std::mutex> lock(cropMutex);
    if (cropBufferSize < rowBytes * height) {
        // An exception must not unwind into the JNI caller. The old buffer goes first to lower the peak.
        cropBufferSize = 0;
        cropBuffer.reset();
        cropBuffer.reset(new (std::nothrow) uint8_t[rowBytes * height]);
        if (!cropBuffer) {
            return false;
        }
        cropBufferSize = rowBytes * height;
    }
    // The blur clamps at the edges of its input, so the crop has to be an image of its own.
    const uint8_t* crop = src + (cropY * srcWidth + cropX) * 4;
    for (size_t y = 0; y < height; y++) {
        uint8_t* out = cropBuffer.get() + y * rowBytes;
        const uint8_t* in = crop + y * reduce * srcWidth * 4;
        if (reduce == 1) {
            memcpy(out, in, rowBytes);
        } else {
            averageRow(in, srcWidth * 4, cropWidth, std::min(reduce, cropHeight - y * reduce),
                       reduce, out);
        }
    }
    blur(cropBuffer.get(), dst, width, height, radius);
    return true;
}

}  // namespace renderscript
