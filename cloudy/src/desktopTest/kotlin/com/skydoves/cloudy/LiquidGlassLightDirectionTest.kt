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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/** What an app sees when it lights its own drawing with [LiquidGlassLight.direction]. */
@OptIn(ExperimentalLiquidGlassMotion::class)
internal class LiquidGlassLightDirectionTest :
  FunSpec({

    test("a fixed light keeps the direction it was created with, at its own length") {
      LiquidGlassLight(Offset(0f, -3f)).direction shouldBe Offset(0f, -3f)
      LiquidGlassDefaults.Light.direction shouldBe LiquidGlassDefaults.LIGHT_DIR
    }

    test("a light that reads no sensor stays at its base") {
      lateinit var light: LiquidGlassLight
      withScene({ light = rememberGyroLightSource(base = Offset(2f, 0f)) }) { pump(2) }
      light.direction shouldBe Offset(2f, 0f)
    }

    test("a drawing that reads the direction follows the light without a recomposition") {
      val direction = mutableStateOf(Offset(-4f, 0f))
      val light = LiquidGlassLight(direction)
      var compositions = 0
      val content = @Composable {
        SideEffect { compositions++ }
        Canvas(Modifier.size(SURFACE.dp)) {
          val length = light.direction.getDistance()
          if (length > 0f) {
            val toLight = light.direction / length
            drawCircle(Color.White, radius = 8f, center = center + toLight * 80f)
          }
        }
      }
      withScene(content) {
        val before = pump(3)
        before.isWhiteAt(SURFACE / 2 - 80) shouldBe true
        before.isWhiteAt(SURFACE / 2 + 80) shouldBe false
        val composed = compositions

        direction.value = Offset(0.5f, 0f)
        val after = pump(3)

        after.isWhiteAt(SURFACE / 2 - 80) shouldBe false
        after.isWhiteAt(SURFACE / 2 + 80) shouldBe true
        compositions shouldBe composed
      }
    }
  })

/** Whether the pixel of the middle row at [x] is white. */
private fun ByteArray.isWhiteAt(x: Int): Boolean =
  this[(SURFACE / 2 * SURFACE + x) * 4] == 0xFF.toByte()
