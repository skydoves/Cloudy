/*
 * Designed and developed by 2022 skydoves (Jaewoong Eum)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// Blurs images of many sizes and fails if the blur reads or writes outside them.
//
// AddressSanitizer does not see accesses made by assembly code. So each image also touches a page
// that cannot be accessed, once at its end and once at its start, and the input is read-only.

#include <sanitizer/common_interface_defs.h>
#include <sys/mman.h>

#include <algorithm>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <random>
#include <vector>

#include "RenderScriptToolkit.h"
#include "Utils.h"

using renderscript::RenderScriptToolkit;

// Replaces the CPU detection of Utils.cpp. A toolkit asks once, when it is created.
static bool useSimd;
bool renderscript::cpuSupportsSimd() { return useSimd; }

static char currentCase[200] = "none";

static void printCurrentCase() { fprintf(stderr, "FAILED: %s\n", currentCase); }

static void fail(const char* reason) {
    fprintf(stderr, "%s\n", reason);
    printCurrentCase();
    exit(1);
}

static RenderScriptToolkit* newToolkit(bool simd) {
    useSimd = simd;
    return new RenderScriptToolkit(2);
}

/** An RGBA image that touches an inaccessible page at its end or at its start. */
class GuardedImage {
    static constexpr size_t kPage = 64 * 1024;  // A multiple of every page size in use.
    size_t mBody;
    uint8_t* mMapping;

public:
    const size_t size;
    uint8_t* pixels;

    GuardedImage(size_t width, size_t height, bool guardEnd)
        : mBody{(width * height * 4 + kPage - 1) / kPage * kPage}, size{width * height * 4} {
        void* mapping = mmap(nullptr, mBody + 2 * kPage, PROT_NONE, MAP_ANON | MAP_PRIVATE, -1, 0);
        if (mapping == MAP_FAILED) fail("mmap failed");
        mMapping = static_cast<uint8_t*>(mapping);
        if (mprotect(mMapping + kPage, mBody, PROT_READ | PROT_WRITE)) fail("mprotect failed");
        pixels = mMapping + kPage + (guardEnd ? mBody - size : 0);
    }
    GuardedImage(const GuardedImage&) = delete;
    ~GuardedImage() { munmap(mMapping, mBody + 2 * kPage); }

    void fillAndLock(std::mt19937& random) {
        for (size_t i = 0; i < size; i++) pixels[i] = i / 4 % 7 == 0 ? 255 : random();
        if (mprotect(mMapping + kPage, mBody, PROT_READ)) fail("mprotect failed");
    }
};

static bool sawDifference = false;

/** SIMD and plain code round differently, so they may differ by one. */
static void compare(const uint8_t* actual, const uint8_t* expected, size_t size, int tolerance) {
    for (size_t i = 0; i < size; i++) {
        const int difference = abs(actual[i] - expected[i]);
        sawDifference |= difference != 0;
        if (difference > tolerance) {
            fprintf(stderr, "byte %zu is %d instead of %d\n", i, actual[i], expected[i]);
            fail("wrong pixel");
        }
    }
}

static size_t blurs = 0;

static void testBlur(size_t width, size_t height, const std::vector<float>& radii,
                     RenderScriptToolkit& simd, RenderScriptToolkit& plain, std::mt19937& random) {
    for (bool guardEnd : {true, false}) {
        GuardedImage in(width, height, guardEnd);
        GuardedImage out(width, height, guardEnd);
        GuardedImage expected(width, height, guardEnd);
        in.fillAndLock(random);
        for (float radius : radii) {
            snprintf(currentCase, sizeof(currentCase), "blur %zux%zu radius %g, guard at the %s",
                     width, height, radius, guardEnd ? "end" : "start");
            std::fill_n(out.pixels, out.size, 0x5a);
            plain.blur(in.pixels, expected.pixels, width, height, radius);
            simd.blur(in.pixels, out.pixels, width, height, radius);
            compare(out.pixels, expected.pixels, out.size, 1);
            blurs++;
        }
    }
}

/** The region of the image, with blocks of reduce x reduce pixels averaged into one. */
static std::vector<uint8_t> cropAndReduce(const uint8_t* image, size_t imageWidth, size_t left,
                                          size_t top, size_t width, size_t height, size_t reduce) {
    std::vector<uint8_t> result;
    for (size_t y = 0; y < height; y += reduce) {
        for (size_t x = 0; x < width; x += reduce) {
            for (size_t channel = 0; channel < 4; channel++) {
                size_t sum = 0, count = 0;
                for (size_t v = y; v < std::min(y + reduce, height); v++) {
                    for (size_t u = x; u < std::min(x + reduce, width); u++, count++) {
                        sum += image[((top + v) * imageWidth + left + u) * 4 + channel];
                    }
                }
                result.push_back((sum + count / 2) / count);
            }
        }
    }
    return result;
}

static void testBackgroundBlur(size_t cropWidth, size_t cropHeight, RenderScriptToolkit& reused,
                               std::mt19937& random) {
    const size_t srcWidth = 41, srcHeight = 35;
    for (bool guardEnd : {true, false}) {
        GuardedImage src(srcWidth, srcHeight, guardEnd);
        src.fillAndLock(random);
        // Against the end of the image when the guard is there, otherwise against its start.
        const size_t left = guardEnd ? srcWidth - cropWidth : 0;
        const size_t top = guardEnd ? srcHeight - cropHeight : 0;
        for (size_t reduce : {1, 2, 3, 4, 8, 16}) {
            const size_t width = renderscript::divideRoundingUp(cropWidth, reduce);
            const size_t height = renderscript::divideRoundingUp(cropHeight, reduce);
            for (float radius : {1.0f, 3.6f, 25.0f}) {
                snprintf(currentCase, sizeof(currentCase),
                         "backgroundBlur of %zux%zu at (%zu, %zu) in %zux%zu, reduce %zu, "
                         "radius %g, guard at the %s",
                         cropWidth, cropHeight, left, top, srcWidth, srcHeight, reduce, radius,
                         guardEnd ? "end" : "start");
                GuardedImage out(width, height, guardEnd);
                GuardedImage expected(width, height, guardEnd);
                std::unique_ptr<RenderScriptToolkit> fresh{newToolkit(true)};
                const std::vector<uint8_t> crop = cropAndReduce(src.pixels, srcWidth, left, top,
                                                                cropWidth, cropHeight, reduce);
                fresh->blur(crop.data(), expected.pixels, width, height, radius);
                // A toolkit keeps its crop buffer. A new one shows writes past a buffer of the exact
                // size, and a reused one shows a buffer that did not grow.
                for (RenderScriptToolkit* toolkit : {fresh.get(), &reused}) {
                    std::fill_n(out.pixels, out.size, 0x5a);
                    if (!toolkit->backgroundBlur(src.pixels, out.pixels, srcWidth, left, top,
                                                 cropWidth, cropHeight, radius, reduce)) {
                        fail("no memory for the crop");
                    }
                    compare(out.pixels, expected.pixels, out.size, 0);
                    blurs++;
                }
            }
        }
    }
}

// Usage: blur-bounds [PART PARTS] runs every PARTS-th size, starting with number PART.
int main(int argc, char** argv) {
    __sanitizer_set_death_callback(printCurrentCase);
    const size_t part = argc > 2 ? atoi(argv[1]) : 0;
    const size_t parts = argc > 2 ? atoi(argv[2]) : 1;
    std::unique_ptr<RenderScriptToolkit> simd{newToolkit(true)};
    std::unique_ptr<RenderScriptToolkit> plain{newToolkit(false)};
    std::mt19937 random(1);
    size_t number = 0;
    const auto mine = [&] { return number++ % parts == part; };

    // Every radius, and widths and heights on both sides of the widest kernel, 51 pixels.
    std::vector<float> radii{1.5f, 24.5f};
    for (int radius = 1; radius <= 25; radius++) radii.push_back(radius);
    for (size_t width = 1; width <= 72; width++) {
        for (size_t height = 1; height <= 56; height++) {
            if (mine()) testBlur(width, height, radii, *simd, *plain, random);
        }
    }
    // Rows are split into tiles of up to 4096 pixels, and rows over 2048 use memory from the heap.
    for (size_t width : {2046, 2047, 2048, 2049, 2050, 4095, 4096, 4097, 4098, 4099, 4100, 4101,
                         4121, 4147, 4148, 8191, 8192, 8193, 8194, 8197, 8243, 12289}) {
        for (size_t height : {1, 2, 3, 25, 26, 51, 52, 53, 60}) {
            if (mine()) testBlur(width, height, {1, 2, 5, 13, 25}, *simd, *plain, random);
        }
    }
    for (size_t width = 1; width <= 41; width++) {
        for (size_t height : {1, 2, 3, 7, 8, 9, 16, 17, 35}) {
            if (mine()) testBackgroundBlur(width, height, *simd, random);
        }
    }
    if (!sawDifference) {
        fail("The SIMD code did not run: its results never differ from the plain code by rounding");
    }
    printf("OK: %zu blurs in part %zu of %zu\n", blurs, part + 1, parts);
}
