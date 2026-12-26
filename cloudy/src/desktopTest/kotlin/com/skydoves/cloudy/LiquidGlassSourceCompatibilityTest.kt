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
@file:Suppress("DEPRECATION")

package com.skydoves.cloudy

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.jetbrains.skia.Bitmap

/** Each 0.7.x call has to compile and to draw the same pixels as its current equivalent. */
internal class LiquidGlassSourceCompatibilityTest :
  FunSpec({
    val default = renderPixels { liquidGlass(CENTER, LENS) }

    fun checkSame(name: String, old: Glass, current: Glass) = test(name) {
      val pixels = renderPixels(current)
      pixels shouldNotBe default
      renderPixels(old) shouldBe pixels
    }

    checkSame(
      "refraction",
      { liquidGlass(lensCenter = CENTER, lensSize = LENS, refraction = 0.6f) },
      { liquidGlass(lensCenter = CENTER, lensSize = LENS, refractionHeight = 0.6f) },
    )
    checkSame(
      "curve",
      { liquidGlass(lensCenter = CENTER, lensSize = LENS, curve = 0.6f) },
      { liquidGlass(lensCenter = CENTER, lensSize = LENS, refractionAmount = 0.6f) },
    )
    checkSame(
      "edge is multiplied by 20",
      { liquidGlass(lensCenter = CENTER, lensSize = LENS, edge = 1f) },
      { liquidGlass(lensCenter = CENTER, lensSize = LENS, rimWidth = 20f) },
    )
    checkSame(
      "an edge of 0 turns the whole highlight off",
      { liquidGlass(lensCenter = CENTER, lensSize = LENS, edge = 0f) },
      {
        liquidGlass(
          lensCenter = CENTER,
          lensSize = LENS,
          rimWidth = 0f,
          specular = LiquidGlassDefaults.NoSpecular,
        )
      },
    )
    checkSame(
      "glow",
      { liquidGlass(lensCenter = CENTER, lensSize = LENS, glow = LiquidGlassGlow(0.3f, 4f)) },
      {
        liquidGlass(lensCenter = CENTER, lensSize = LENS, specular = LiquidGlassSpecular(0.3f, 4f))
      },
    )
    checkSame(
      "every old name",
      {
        liquidGlass(
          lensCenter = CENTER,
          lensSize = LENS,
          refraction = 0.6f,
          curve = 0.4f,
          tint = TINT,
          edge = 0.8f,
          glow = LiquidGlassGlow(intensity = 0.4f),
          zoom = 1.2f,
        )
      },
      {
        liquidGlass(
          lensCenter = CENTER,
          lensSize = LENS,
          refractionHeight = 0.6f,
          refractionAmount = 0.4f,
          tint = TINT,
          rimWidth = 16f,
          specular = LiquidGlassSpecular(intensity = 0.4f),
          zoom = 1.2f,
        )
      },
    )
    checkSame(
      "positional arguments up to glow",
      {
        liquidGlass(
          CENTER, LENS, 30f, 0.6f, 0.4f, 0f, 1f, 1f, TINT, 1f, LiquidGlassDefaults.Light,
          LiquidGlassDefaults.Glow,
        )
      },
      {
        liquidGlass(
          CENTER, LENS, 30f, 0.6f, 0.4f, 0f, 1f, 1f, TINT, 20f, LiquidGlassDefaults.Light,
          LiquidGlassDefaults.Specular,
        )
      },
    )
    checkSame(
      "positional edge with a named glow",
      {
        liquidGlass(
          CENTER, LENS, 30f, 0.6f, 0.4f, 0f, 1f, 1f, TINT, 1f,
          glow = LiquidGlassDefaults.Glow,
        )
      },
      { liquidGlass(CENTER, LENS, 30f, 0.6f, 0.4f, 0f, 1f, 1f, TINT, 20f) },
    )
    // Its argument types also match the current function, which wins. The README warns about it.
    checkSame(
      "a positional edge without glow is read as rimWidth",
      { liquidGlass(CENTER, LENS, 30f, 0.6f, 0.4f, 0f, 1f, 1f, TINT, 20f) },
      {
        liquidGlass(
          lensCenter = CENTER,
          lensSize = LENS,
          cornerRadius = 30f,
          refractionHeight = 0.6f,
          refractionAmount = 0.4f,
          tint = TINT,
          rimWidth = 20f,
        )
      },
    )
  })

private typealias Glass = @Composable Modifier.() -> Modifier

private const val SCENE = 160
private val CENTER = Offset(SCENE / 2f, SCENE / 2f)
private val LENS = Size(120f, 120f)
private val TINT = Color.Red.copy(alpha = 0.2f)

private fun renderPixels(glass: Glass): List<Int> = ImageComposeScene(SCENE, SCENE, Density(1f)) {
  Box(
    Modifier
      .size(SCENE.dp)
      .glass()
      .background(Brush.linearGradient(listOf(Color.Blue, Color.Black, Color.Green))),
  )
}.use { scene ->
  Bitmap.makeFromImage(scene.render()).use { bitmap ->
    List(SCENE * SCENE) { bitmap.getColor(it % SCENE, it / SCENE) }
  }
}
