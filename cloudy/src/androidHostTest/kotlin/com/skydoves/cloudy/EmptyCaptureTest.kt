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

import android.graphics.Bitmap
import android.os.Build
import com.skydoves.cloudy.internal.LegacyForegroundBlurrer
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.graphics.Color as AndroidColor

/** The CPU blur drops an empty capture, so content that counts as empty would stay readable. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.R])
internal class EmptyCaptureTest {

  @Test
  fun aSinglePixelAnywhere_isContent() {
    for (x in 0 until SIZE) {
      for (y in 0 until SIZE) {
        val bitmap = emptyBitmap().apply { setPixel(x, y, AndroidColor.RED) }
        assertFalse("pixel ($x, $y)", isTransparent(bitmap))
      }
    }
  }

  @Test
  fun aBitmapWithoutAnyPixel_isEmpty() {
    assertTrue(isTransparent(emptyBitmap()))
  }

  /** The node left, so nothing else would release the blurred bitmap. */
  @Test
  fun aCancelledCheck_releasesTheBitmap() {
    val bitmap = emptyBitmap()
    runBlocking {
      launch {
        // Before the check, which could be faster than a cancellation from outside.
        cancel()
        LegacyForegroundBlurrer().isTransparentBitmap(bitmap)
      }
    }
    assertTrue(bitmap.isRecycled)
  }

  private fun isTransparent(bitmap: Bitmap) =
    runBlocking { LegacyForegroundBlurrer().isTransparentBitmap(bitmap) }

  private fun emptyBitmap() = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)

  private companion object {
    const val SIZE = 12
  }
}
