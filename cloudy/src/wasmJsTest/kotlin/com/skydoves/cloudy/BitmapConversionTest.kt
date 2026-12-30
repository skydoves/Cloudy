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
package com.skydoves.cloudy

import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import kotlin.test.Test

internal class BitmapConversionTest {
  @Test
  fun translucentCopyIsPremultipliedAndIndependent() {
    val source = Bitmap()
    try {
      check(source.allocN32Pixels(1, 1, false))
      source.erase(0x80402010.toInt())
      val copy = source.asComposeImageBitmap().toSkiaBitmap()
      try {
        val rgba = ImageInfo(1, 1, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        val bytes = checkNotNull(copy.readPixels(rgba, 4, 0, 0))
        check(bytes.contentEquals(byteArrayOf(32, 16, 8, -128))) { bytes.contentToString() }
      } finally {
        copy.close()
      }
      check(source.getColor(0, 0) == 0x80402010.toInt())
    } finally {
      source.close()
    }
  }
}
