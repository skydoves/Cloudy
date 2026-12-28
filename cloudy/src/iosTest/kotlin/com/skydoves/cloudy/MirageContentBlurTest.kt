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
@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.impl.use
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The blur that a shader gets its backdrop through: black on the left, white on the right. */
internal class MirageContentBlurTest {

  private class NoUniforms : ShaderUniforms()

  private var radius by mutableStateOf(12.dp)

  @Test
  fun blursTheBackdropAndFollowsTheRadius() = check { radius ->
    MirageShader.imageFilter("soft", ::NoUniforms, contentBlur = { radius }) { content, xy ->
      content.eval(xy)
    }
  }

  @Test
  fun blursForAShaderFromSourceText() = check { radius ->
    MirageShader.imageFilter(
      name = "text",
      uniformsFactory = ::NoUniforms,
      agsl = "half4 main(float2 xy) { return content.eval(xy); }",
      contentBlur = { radius },
    )
  }

  private fun check(shader: (Dp) -> ImageFilterShader<*>) {
    ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
      val sky = rememberSky()
      Box(Modifier.fillMaxSize().sky(sky)) {
        Canvas(Modifier.fillMaxSize()) {
          drawRect(Color.Black)
          drawRect(Color.White, Offset(size.width / 2, 0f))
        }
        val current = shader(radius)
        Box(Modifier.fillMaxSize().mirage(sky = sky) { filter(current) })
      }
    }.use { scene ->
      var time = 0L
      fun assertLight(vararg expected: Pair<Int, Int>) {
        Snapshot.sendApplyNotifications()
        repeat(2) { scene.render(time++ * 16_000_000).close() }
        val bitmap = Bitmap().apply { allocN32Pixels(WIDTH, HEIGHT) }
        scene.render(time++ * 16_000_000).use { assertTrue(it.readPixels(bitmap)) }
        for (y in listOf(0, HEIGHT / 2, HEIGHT - 1)) {
          for ((x, light) in expected) {
            val pixel = bitmap.getColor(x, y)
            assertEquals(255, pixel ushr 24, "alpha at $x, $y")
            val actual = pixel and 0xFF
            assertTrue(abs(actual - light) <= 12, "$actual instead of $light at $x, $y")
          }
        }
      }
      // One standard deviation, 7 and 14 px, away from the border.
      assertLight(0 to 0, 93 to 42, 107 to 213, WIDTH - 1 to 255)
      radius = 24.dp
      assertLight(0 to 0, 86 to 41, 114 to 214, WIDTH - 1 to 255)
      radius = 0.dp
      assertLight(0 to 0, 98 to 0, 102 to 255, WIDTH - 1 to 255)
    }
  }

  private companion object {
    const val WIDTH = 200
    const val HEIGHT = 80
  }
}
