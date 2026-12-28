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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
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

    test("a composable that takes a light is skipped when only its parent recomposes") {
      val light = LiquidGlassLight(Offset(0f, -1f))
      var generation by mutableIntStateOf(0)
      val parent = Count()
      val child = Count()
      val content = @Composable {
        val composed = generation
        SideEffect { if (composed >= 0) parent.compositions++ }
        LightHolder(light, child)
      }
      withScene(content) {
        pump(2)
        repeat(3) {
          generation++
          pump(2)
        }
      }
      parent.compositions shouldBe 4
      child.compositions shouldBe 1
    }

    test("a new direction updates only what reads it") {
      val direction = mutableStateOf(Offset(-1f, 0f))
      val light = LiquidGlassLight(direction)
      val holder = Count()
      val glass = Count()
      val drawer = Count()
      val composer = Count()
      val content = @Composable {
        LightHolder(light, holder)
        Glass(light, glass)
        DirectionDrawer(light, drawer)
        DirectionComposer(light, composer)
      }
      withScene(content) {
        pump(3)
        val drawn = drawer.draws
        repeat(3) {
          direction.value = Offset(it + 1f, 1f)
          pump(2)
        }
        drawer.draws shouldBe drawn + 3
      }
      holder.compositions shouldBe 1
      glass.compositions shouldBe 1
      drawer.compositions shouldBe 1
      composer.compositions shouldBe 4
    }
  })

/** Counts of one composable. Stable, so that it never keeps that composable from being skipped. */
@Stable
private class Count {
  var compositions = 0
  var draws = 0
}

/** Takes a light and hands it on without reading its direction. */
@Composable
private fun LightHolder(light: LiquidGlassLight, count: Count) {
  // The compiler leaves a parameter that the body does not use out of the decision to skip.
  val held = rememberUpdatedState(light)
  SideEffect { if (held.value === light) count.compositions++ }
}

@Composable
private fun Glass(light: LiquidGlassLight, count: Count) {
  SideEffect { count.compositions++ }
  Box(
    Modifier
      .size(40.dp)
      .liquidGlass(lensCenter = Offset(20f, 20f), lensSize = DpSize(30.dp, 30.dp), light = light),
  )
}

@Composable
private fun DirectionDrawer(light: LiquidGlassLight, count: Count) {
  SideEffect { count.compositions++ }
  Canvas(Modifier.size(40.dp)) {
    count.draws++
    drawCircle(Color.White, radius = 2f, center = center + light.direction)
  }
}

@Composable
private fun DirectionComposer(light: LiquidGlassLight, count: Count) {
  val direction = light.direction
  SideEffect { if (direction.isSpecified) count.compositions++ }
}

/** Whether the pixel of the middle row at [x] is white. */
private fun ByteArray.isWhiteAt(x: Int): Boolean =
  this[(SURFACE / 2 * SURFACE + x) * 4] == 0xFF.toByte()
