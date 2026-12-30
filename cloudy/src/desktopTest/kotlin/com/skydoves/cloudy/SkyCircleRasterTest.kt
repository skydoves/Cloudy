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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe
import javax.swing.SwingUtilities

private const val PART = 100
private const val TINT = 0.25f

/**
 * Skies whose overlays show each other. Here an overlay draws the layer of its sky, and layers that contain each
 * other end the process.
 */
internal class SkyCircleRasterTest :
  FunSpec({

    /** Each sky shows a gray of its own and an overlay of the next one, over the gray of that. */
    fun circle(count: Int, layered: Boolean) = SwingUtilities.invokeAndWait {
      var gray by mutableIntStateOf(100)
      val layer = if (layered) Modifier.graphicsLayer() else Modifier
      ImageComposeScene(PART, PART * count, Density(1f)) {
        val skies = List(count) { rememberSky() }
        fun Modifier.glassOf(sky: Int, top: Int) =
          offset((PART / 2).dp, (PART * top).dp).size((PART / 2).dp, PART.dp).then(layer)
            .cloudy(sky = skies[sky], radius = 4.dp, tint = Color.Red.copy(alpha = TINT))
        Box(Modifier.fillMaxSize()) {
          for (sky in 0 until count) {
            Box(Modifier.fillMaxSize().sky(skies[sky])) {
              Canvas(Modifier.offset(y = (PART * sky).dp).size(PART.dp).then(layer)) {
                val level = (gray + 40 * sky) / 255f
                drawRect(Color(level, level, level))
              }
              Box(Modifier.glassOf((sky + 1) % count, top = (sky + 1) % count))
            }
          }
          // In no sky. It shows the overlay in the first one, which shows the second one.
          Box(Modifier.glassOf(0, top = 1))
        }
      }.use { scene ->
        var frame = 0L
        fun frame() = scene.render(++frame * 16_000_000L).toComposeImageBitmap().toPixelMap()
        repeat(30) { step ->
          gray = 60 + 3 * step
          val pixels = frame()
          fun at(x: Int, y: Int) = (pixels[x, y].green * 255).toInt()
          withClue("$count skies, layered=$layered, step $step") {
            at(20, PART / 2) shouldBe gray
            // An overlay is at most two frames behind, and so is one in it.
            if (step >= 4) {
              val once = 1 - TINT
              at(75, PART / 2) shouldBeInRange
                ((gray - 6) * once - 1).toInt()..(gray * once + 1).toInt()
              val twice = once * once
              at(75, PART + PART / 2) shouldBeInRange
                ((gray + 40 - 12) * twice - 1).toInt()..((gray + 40) * twice + 1).toInt()
            }
          }
        }
        repeat(20) { frame() }
        val last = frame()
        fun at(x: Int, y: Int) = (last[x, y].green * 255).toInt()
        withClue("$count skies, layered=$layered, at rest") {
          at(75, PART / 2) shouldBeInRange (gray * 0.75f - 1).toInt()..(gray * 0.75f + 1).toInt()
          at(75, PART + PART / 2) shouldBeInRange
            ((gray + 40) * 0.5625f - 1).toInt()..((gray + 40) * 0.5625f + 1).toInt()
          scene.hasInvalidations() shouldBe false
        }
      }
    }

    /** Frames that [changes] changes of something beside the skies take, with the glasses or without. */
    fun framesBeside(count: Int, layered: Boolean, glasses: Boolean, changes: Int): Int {
      var frames = 0
      SwingUtilities.invokeAndWait {
        var beside by mutableIntStateOf(0)
        val layer = if (layered) Modifier.graphicsLayer() else Modifier
        ImageComposeScene(PART, PART * count, Density(1f)) {
          val skies = List(count) { rememberSky() }
          Box(Modifier.fillMaxSize()) {
            for (sky in 0 until count) {
              Box(Modifier.fillMaxSize().sky(skies[sky])) {
                Canvas(Modifier.offset(y = (PART * sky).dp).size(PART.dp).then(layer)) {
                  drawRect(Color.Gray)
                }
                val glass = Modifier.offset(
                  (PART / 2).dp,
                  (PART * ((sky + 1) % count)).dp,
                ).size(PART.dp).then(layer)
                Box(
                  if (glasses) {
                    glass.cloudy(
                      sky = skies[(sky + 1) % count],
                      radius = 4.dp,
                    )
                  } else {
                    glass
                  },
                )
              }
            }
            Canvas(Modifier.size(10.dp)) {
              drawRect(
                if (beside % 2 ==
                  0
                ) {
                  Color.Red
                } else {
                  Color.Green
                },
              )
            }
          }
        }.use { scene ->
          var time = 0L
          fun settle(): Int {
            var drawn = 0
            do {
              scene.render(++time * 16_000_000L)
              drawn++
            } while (scene.hasInvalidations() && drawn < 100)
            return drawn
          }
          settle()
          repeat(3) { settle() }
          repeat(changes) {
            beside++
            frames += settle()
          }
          repeat(5) { scene.hasInvalidations() shouldBe false }
        }
      }
      return frames
    }

    for (layered in listOf(false, true)) {
      for (count in 2..3) {
        test("a change beside $count skies in a circle takes no frame more, layered=$layered") {
          framesBeside(count, layered, glasses = true, changes = 30) shouldBe
            framesBeside(count, layered, glasses = false, changes = 30)
        }
      }
    }

    for (count in 2..4) {
      for (layered in listOf(false, true)) {
        test("$count skies in a circle, layered=$layered") { circle(count, layered) }
      }
    }
  })
