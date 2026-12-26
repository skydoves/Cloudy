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
package com.skydoves.cloudy.internals.render

import android.graphics.Bitmap

// This string is used for error messages.
private const val EXTERNAL_NAME = "RenderScript Toolkit"

/**
 * Multithreaded CPU blur, implemented in C++ in the cloudy-native module.
 *
 * It is thread safe: calls from different threads execute sequentially. Its thread pool lives as long
 * as the process.
 */
internal object RenderScriptToolkit {
  /**
   * Performs a Gaussian blur of a Bitmap.
   *
   * The radius determines which pixels are used to compute each blurred pixels. This Toolkit
   * accepts values between 1 and 25. Larger values create a more blurred effect but also
   * take longer to compute. When the radius extends past the edge, the edge pixel will
   * be used as replacement for the pixel that's out off boundary.
   *
   * Both bitmaps must be ARGB_8888 and have the same size.
   *
   * @param inputBitmap The buffer of the image to be blurred.
   * @param outputBitmap The bitmap that receives the blurred image.
   * @return true if successful, false if outputBitmap was left untouched.
   */
  internal fun blur(
    inputBitmap: Bitmap,
    outputBitmap: Bitmap,
    @androidx.annotation.IntRange(from = 1, to = 25) radius: Int,
  ): Boolean {
    validate("blur", inputBitmap, outputBitmap, radius)
    return nativeBlurBitmap(nativeHandle, inputBitmap, outputBitmap, radius)
  }

  /**
   * Blurs a region of a Bitmap as if it had been cropped out first: pixels outside the region do not
   * bleed into the result.
   *
   * @param srcBitmap The source bitmap (full background).
   * @param dstBitmap The destination bitmap; its size is the size of the region divided by [reduce],
   * rounded up.
   * @param cropX X offset of the region to blur.
   * @param cropY Y offset of the region to blur.
   * @param radius The blur radius (1-25), in pixels of [dstBitmap].
   * @param cropWidth Width of the region to blur.
   * @param cropHeight Height of the region to blur.
   * @param reduce Averages blocks of this many source pixels per axis into one before the blur.
   * @return true if successful, false otherwise.
   */
  internal fun backgroundBlur(
    srcBitmap: Bitmap,
    dstBitmap: Bitmap,
    cropX: Int,
    cropY: Int,
    radius: Float,
    cropWidth: Int = dstBitmap.width,
    cropHeight: Int = dstBitmap.height,
    reduce: Int = 1,
  ): Boolean {
    validate("backgroundBlur", srcBitmap, dstBitmap, radius.toInt())
    return nativeBackgroundBlur(
      nativeHandle,
      srcBitmap,
      dstBitmap,
      cropX,
      cropY,
      cropWidth,
      cropHeight,
      reduce,
      radius,
    )
  }

  private val nativeHandle: Long

  init {
    System.loadLibrary("renderscript-toolkit")
    nativeHandle = createNative()
  }

  private external fun createNative(): Long

  private external fun nativeBlurBitmap(
    nativeHandle: Long,
    inputBitmap: Bitmap,
    outputBitmap: Bitmap,
    radius: Int,
  ): Boolean

  private external fun nativeBackgroundBlur(
    nativeHandle: Long,
    srcBitmap: Bitmap,
    dstBitmap: Bitmap,
    cropX: Int,
    cropY: Int,
    cropWidth: Int,
    cropHeight: Int,
    reduce: Int,
    radius: Float,
  ): Boolean
}

/**
 * Reports caller mistakes. Whether the sizes, the crop and the memory layout fit is checked by the
 * native entry points, which return false.
 */
private fun validate(function: String, input: Bitmap, output: Bitmap, radius: Int) {
  for (bitmap in listOf(input, output)) {
    require(bitmap.config == Bitmap.Config.ARGB_8888) {
      "$EXTERNAL_NAME $function. Only ARGB_8888 bitmaps are supported. ${bitmap.config} provided."
    }
  }
  require(input !== output) {
    "$EXTERNAL_NAME $function. The input and output must be different bitmaps."
  }
  require(radius in 1..25) {
    "$EXTERNAL_NAME $function. The radius should be between 1 and 25. $radius provided."
  }
}

/**
 * Blurs with a radius above 25 by repeating the native blur, which accepts at most 25 per pass.
 *
 * @param androidBitmap The source bitmap to blur.
 * @param outputBitmap The bitmap that receives the result of the last pass.
 * @param radius The total blur radius to achieve.
 * @return true if every pass succeeded.
 */
internal fun iterativeBlur(androidBitmap: Bitmap, outputBitmap: Bitmap, radius: Int): Boolean {
  val passes = buildList {
    if (radius % 25 != 0) add(radius % 25)
    repeat(radius / 25) { add(25) }
  }
  // Each pass reads neighbours of the pixels it writes, so it needs a buffer other than its input.
  val scratch =
    Bitmap.createBitmap(androidBitmap.width, androidBitmap.height, Bitmap.Config.ARGB_8888)
  try {
    var input = androidBitmap
    passes.forEachIndexed { index, passRadius ->
      val output = if ((passes.lastIndex - index) % 2 == 0) outputBitmap else scratch
      if (!RenderScriptToolkit.blur(input, output, passRadius)) return false
      input = output
    }
    return true
  } finally {
    scratch.recycle()
  }
}
