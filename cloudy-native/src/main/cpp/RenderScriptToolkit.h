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

#ifndef ANDROID_RENDERSCRIPT_TOOLKIT_TOOLKIT_H
#define ANDROID_RENDERSCRIPT_TOOLKIT_TOOLKIT_H

#include <cstdint>
#include <memory>
#include <mutex>

namespace renderscript {

class TaskProcessor;

/**
 * Multithreaded CPU blur of RGBA images.
 *
 * You should instantiate the Toolkit once and reuse it throughout your application.
 * On instantiation, the Toolkit creates a thread pool that's used for processing all the functions.
 * You can limit the number of pool threads used by the Toolkit via the constructor. The pool
 * threads are destroyed once the Toolkit is destroyed, after any pending work is done.
 *
 * This library is thread safe. You can call methods from different pool threads. The functions will
 * execute sequentially.
 *
 * Arguments are not validated here; the JNI entry points do that.
 */
class RenderScriptToolkit {
    /** Each Toolkit method call is converted to a Task. The processor owns the thread pool. It
     * tiles the tasks and schedule them over the pool threads.
     */
    std::unique_ptr<TaskProcessor> processor;

    /** The cropped input of backgroundBlur, kept between calls to avoid reallocating it. */
    std::mutex cropMutex;
    std::unique_ptr<uint8_t[]> cropBuffer;
    size_t cropBufferSize = 0;

public:
    /**
     * Creates the pool threads that are used for processing the method calls.
     */
    RenderScriptToolkit(int numberOfThreads = 0);

    /**
     * Destroys the thread pool. This stops any in-progress work; the Toolkit methods called from
     * other pool threads will return without having completed the work. Because of the undefined
     * state of the output buffers, an application should avoid destroying the Toolkit if other pool
     * threads are executing Toolkit methods.
     */
    ~RenderScriptToolkit();

    /**
     * Blur an image.
     *
     * Performs a Gaussian blur of the input image and stores the result in the out buffer.
     *
     * The radius determines which pixels are used to compute each blurred pixels. This Toolkit
     * accepts values between 1 and 25. Larger values create a more blurred effect but also
     * take longer to compute. When the radius extends past the edge, the edge pixel will
     * be used as replacement for the pixel that's out off boundary.
     *
     * The input and output buffers must have the same dimensions. They must not
     * overlap, and should be large enough for sizeX * sizeY * 4 bytes. The buffers have a row-major layout.
     *
     * @param in The buffer of the image to be blurred.
     * @param out The buffer that receives the blurred image.
     * @param sizeX The width of both buffers, in pixels.
     * @param sizeY The height of both buffers, in pixels.
     * @param radius The radius of the pixels used to blur.
     */
    void blur(const uint8_t *_Nonnull in, uint8_t *_Nonnull out, size_t sizeX, size_t sizeY,
              float radius);

    /**
     * Blur a region of an RGBA image as if it had been cropped out first: pixels outside the region
     * do not bleed into the result.
     *
     * @param src The source image buffer.
     * @param dst The buffer that receives the blurred region (cropWidth * cropHeight * 4 bytes).
     * @param srcWidth Width of the source image.
     * @param cropX X offset of the region to blur.
     * @param cropY Y offset of the region to blur.
     * @param cropWidth Width of the region to blur.
     * @param cropHeight Height of the region to blur.
     * @param radius The blur radius (1-25), in pixels of dst.
     * @param reduce Averages reduce x reduce source pixels into one, so dst is that much smaller.
     * @return false if there is no memory for the cropped region; dst is left untouched.
     */
    bool backgroundBlur(const uint8_t *_Nonnull src, uint8_t *_Nonnull dst, size_t srcWidth,
                        size_t cropX, size_t cropY, size_t cropWidth, size_t cropHeight,
                        float radius, size_t reduce);
};
}  // namespace renderscript

#endif  // ANDROID_RENDERSCRIPT_TOOLKIT_TOOLKIT_H
