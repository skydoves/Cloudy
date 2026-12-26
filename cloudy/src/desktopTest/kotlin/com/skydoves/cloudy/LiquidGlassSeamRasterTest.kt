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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThan
import org.jetbrains.skia.Bitmap
import kotlin.math.abs
import kotlin.math.hypot

/** Looks for creases inside the lens, where the nearest edge changes from one side to another. */
internal class LiquidGlassSeamRasterTest :
  FunSpec({
    val lenses = mapOf(
      "square" to Lens(Size(240f, 240f), 50f),
      "wide" to Lens(Size(440f, 200f), 40f),
      "tall" to Lens(Size(200f, 440f), 40f),
      "pill" to Lens(Size(440f, 200f), 100f),
      "square corners" to Lens(Size(240f, 240f), 0f),
    )
    val lights = listOf(
      Offset(-1f, -1f),
      Offset(0f, -1f),
      Offset(1f, 0.3f),
      Offset(1f, 1f),
      Offset(-0.4f, 1f),
    )

    for ((name, lens) in lenses) {
      test("the highlight has no crease inside a $name lens") {
        for (light in lights) {
          for (rimWidth in listOf(4f, 40f)) {
            val pixels = renderLens(lens, light = light, rimWidth = rimWidth)
            pixels.max().shouldBeGreaterThan(100)
            largestBend(pixels, lens).shouldBeLessThan(15)
          }
        }
      }
    }

    test("refraction does not tear along the diagonals of a lens with sharp corners") {
      val ramp = Brush.horizontalGradient(listOf(Color.Black, Color.White))
      for (cornerRadius in listOf(0f, 10f)) {
        val lens = Lens(Size(240f, 240f), cornerRadius)
        for (refractionHeight in listOf(0.25f, 1f, 1.5f)) {
          val pixels = renderLens(
            lens,
            content = ramp,
            refractionHeight = refractionHeight,
            specular = LiquidGlassDefaults.NoSpecular,
          )
          largestStep(pixels, lens).shouldBeLessThan(5)
        }
      }
    }
  })

private const val SEAM_SCENE_SIZE = 480

/** The antialiased edge and the steep start of the refraction are left out. */
private const val EDGE_MARGIN = 10f

private class Lens(val size: Size, val cornerRadius: Float) {
  /** Whether the pixel at ([x], [y]) is at least [margin] away from the lens edge. */
  fun contains(x: Int, y: Int, margin: Float): Boolean {
    val dx = abs(x + 0.5f - SEAM_SCENE_SIZE / 2f) - size.width / 2f + cornerRadius
    val dy = abs(y + 0.5f - SEAM_SCENE_SIZE / 2f) - size.height / 2f + cornerRadius
    val distance = hypot(maxOf(dx, 0f), maxOf(dy, 0f)) + minOf(maxOf(dx, dy), 0f) - cornerRadius
    return distance <= -margin
  }
}

private fun renderLens(
  lens: Lens,
  content: Brush = SolidColor(Color.Black),
  light: Offset = LiquidGlassDefaults.LIGHT_DIR,
  rimWidth: Float = LiquidGlassDefaults.RIM_WIDTH,
  refractionHeight: Float = LiquidGlassDefaults.REFRACTION_HEIGHT,
  specular: LiquidGlassSpecular = LiquidGlassDefaults.Specular,
): IntArray = ImageComposeScene(SEAM_SCENE_SIZE, SEAM_SCENE_SIZE, Density(1f)) {
  Box(
    Modifier
      .size(SEAM_SCENE_SIZE.dp)
      .liquidGlass(
        lensCenter = Offset(SEAM_SCENE_SIZE / 2f, SEAM_SCENE_SIZE / 2f),
        lensSize = lens.size,
        cornerRadius = lens.cornerRadius,
        refractionHeight = refractionHeight,
        dispersion = 0f,
        saturation = 1f,
        contrast = 1f,
        rimWidth = rimWidth,
        light = LiquidGlassLight(light),
        specular = specular,
      )
      .background(content),
  )
}.use { scene ->
  Bitmap.makeFromImage(scene.render()).use { bitmap ->
    IntArray(SEAM_SCENE_SIZE * SEAM_SCENE_SIZE) {
      bitmap.getColor(it % SEAM_SCENE_SIZE, it / SEAM_SCENE_SIZE) and 0xFF
    }
  }
}

/** Largest change of slope over 8 pixels, in 8-bit levels. */
private fun largestBend(pixels: IntArray, lens: Lens): Int = largest(lens, reach = 4) { i, step ->
  abs(pixels[i - step * 4] - 2 * pixels[i] + pixels[i + step * 4])
}

/** Largest difference between neighboring pixels, in 8-bit levels. */
private fun largestStep(pixels: IntArray, lens: Lens): Int = largest(lens, reach = 1) { i, step ->
  abs(pixels[i + step] - pixels[i])
}

private inline fun largest(lens: Lens, reach: Int, measure: (index: Int, step: Int) -> Int): Int {
  val directions =
    intArrayOf(1, SEAM_SCENE_SIZE, SEAM_SCENE_SIZE + 1, SEAM_SCENE_SIZE - 1)
  var largest = 0
  for (y in 0 until SEAM_SCENE_SIZE) {
    for (x in 0 until SEAM_SCENE_SIZE) {
      if (!lens.contains(x, y, EDGE_MARGIN + reach * 1.5f)) continue
      for (step in directions) {
        largest = maxOf(largest, measure(y * SEAM_SCENE_SIZE + x, step))
      }
    }
  }
  return largest
}
