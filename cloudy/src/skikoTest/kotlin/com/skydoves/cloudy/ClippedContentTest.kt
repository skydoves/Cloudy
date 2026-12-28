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

import androidx.compose.ui.geometry.Size
import com.skydoves.cloudy.internal.contentFilter
import com.skydoves.cloudy.internal.maxWholeSide
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A shader that reads its content outside the clip it is drawn in, on every platform with Skia. */
internal class ClippedContentTest {

  @Test
  fun aShaderFindsTheContentOutsideTheClip() = assertFilled(contentBlur = 0f)

  @Test
  fun aShaderFindsTheBlurredContentOutsideTheClip() = assertFilled(contentBlur = 2f)

  private fun assertFilled(contentBlur: Float) {
    val shader = RuntimeEffect.makeForShader(
      "uniform shader content; half4 main(float2 xy) { return content.eval(100.0 - xy); }",
    )
    val filter = RuntimeShaderBuilder(shader).contentFilter(Size(100f, 100f), contentBlur)
    val surface = Surface.makeRasterN32Premul(100, 100)
    val canvas = surface.canvas
    canvas.clipRect(Rect.makeXYWH(10f, 10f, 20f, 20f))
    val layer = Rect.makeWH(100f, 100f)
    canvas.saveLayer(layer, Paint().apply { imageFilter = filter })
    canvas.drawRect(layer, Paint().apply { color = RED })
    canvas.restore()
    val pixels = Bitmap()
    pixels.allocN32Pixels(100, 100)
    surface.readPixels(pixels, 0, 0)
    for (y in 10 until 30) for (x in 10 until 30) assertEquals(RED, pixels.getColor(x, y), "$x, $y")
  }

  /** The GPU has no texture for a very large layer, and Skia would draw nothing. */
  @Test
  fun onlyALayerOfUpToAScreenIsDrawnWhole() {
    val side = maxWholeSide.toInt()
    for (contentBlur in listOf(0f, 2f)) {
      assertTrue(isDrawnWhole(width = 100, height = 3840, contentBlur))
      assertTrue(isDrawnWhole(width = 100, height = side, contentBlur))
      assertFalse(isDrawnWhole(width = 100, height = side + 1, contentBlur))
      assertFalse(isDrawnWhole(width = 20_000, height = 100, contentBlur))
      assertFalse(isDrawnWhole(width = side, height = side, contentBlur))
    }
  }

  /** Whether a shader finds the content at the start of a layer while only the end is in view. */
  private fun isDrawnWhole(width: Int, height: Int, contentBlur: Float): Boolean {
    val shader = RuntimeEffect.makeForShader(
      "uniform shader content; uniform float2 size; " +
        "half4 main(float2 xy) { return content.eval(size - xy); }",
    )
    val builder = RuntimeShaderBuilder(shader)
    builder.uniform("size", width.toFloat(), height.toFloat())
    val surface = Surface.makeRasterN32Premul(20, 20)
    val canvas = surface.canvas
    canvas.translate(20f - width, 20f - height)
    val layer = Rect.makeWH(width.toFloat(), height.toFloat())
    val filter = builder.contentFilter(Size(layer.width, layer.height), contentBlur)
    canvas.saveLayer(layer, Paint().apply { imageFilter = filter })
    canvas.drawRect(layer, Paint().apply { color = RED })
    canvas.restore()
    val pixels = Bitmap()
    pixels.allocN32Pixels(20, 20)
    surface.readPixels(pixels, 0, 0)
    return pixels.getColor(10, 10) == RED
  }

  private companion object {
    const val RED = 0xFFFF0000.toInt()
  }
}
