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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.floats.shouldBeBetween
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.jetbrains.skia.Bitmap
import kotlin.math.abs

/** Renders the production modifier over black, so every lit pixel comes from the highlight. */
internal class LiquidGlassRimWidthRasterTest :
  FunSpec({
    test("the rim reaches as far inward as rimWidth") {
      val noRim = renderGlass(rimWidth = 0f)
      for (rimWidth in listOf(12f, 24f, 48f)) {
        val depth = litDepth(noRim, renderGlass(rimWidth))
        // The rim fades out, so its last few pixels fall below one 8-bit step.
        depth.shouldBeBetween(rimWidth * 0.6f, rimWidth + 1f, 0f)
      }
    }

    test("a rimWidth of 0 keeps the rest of the highlight and NoSpecular removes all of it") {
      renderGlass(rimWidth = 0f).max().shouldBeGreaterThan(100)
      renderGlass(rimWidth = 24f, specular = LiquidGlassDefaults.NoSpecular).max().shouldBe(0)
    }
  })

private const val RIM_SCENE_SIZE = 240
private const val RIM_LENS_SIZE = 200f

private fun renderGlass(
  rimWidth: Float,
  specular: LiquidGlassSpecular = LiquidGlassDefaults.Specular,
): IntArray = ImageComposeScene(RIM_SCENE_SIZE, RIM_SCENE_SIZE, Density(1f)) {
  Box(
    Modifier
      .size(RIM_SCENE_SIZE.dp)
      .liquidGlass(
        lensCenter = Offset(RIM_SCENE_SIZE / 2f, RIM_SCENE_SIZE / 2f),
        lensSize = DpSize(RIM_LENS_SIZE.dp, RIM_LENS_SIZE.dp),
        rimWidth = rimWidth.dp,
        specular = specular,
      )
      .background(Color.Black),
  )
}.use { scene ->
  Bitmap.makeFromImage(scene.render()).use { bitmap ->
    IntArray(RIM_SCENE_SIZE * RIM_SCENE_SIZE) {
      bitmap.getColor(
        it % RIM_SCENE_SIZE,
        it / RIM_SCENE_SIZE,
      ) and
        0xFF
    }
  }
}

/** Largest distance from the lens edge, away from the corners, at which the two renders differ. */
private fun litDepth(before: IntArray, after: IntArray): Float {
  val half = RIM_SCENE_SIZE / 2f
  return before.indices.maxOf { i ->
    val x = abs(i % RIM_SCENE_SIZE + 0.5f - half)
    val y = abs(i / RIM_SCENE_SIZE + 0.5f - half)
    if (before[i] == after[i] || (x > 50f && y > 50f)) 0f else RIM_LENS_SIZE / 2f - maxOf(x, y)
  }
}
