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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.shouldBe

/** What `mirage(sky)` shows without a capture. MirageSkyFallbackTest covers the Android versions. */
internal class MirageSkyFallbackRasterTest :
  FunSpec({

    val filled = renderScene { BackdropScene { Card(Modifier.background(Color.Green)) } }

    test("a solid fallback fills the node when nothing records the sky") {
      val card = renderScene { MirageCard(MirageFallback.Solid(Color.Green), recording = false) }
      cardMeanAbsDiff(card, filled).shouldBeLessThan(1.0)
    }

    test("a solid fallback does not show over a captured sky") {
      val card = renderScene { MirageCard(MirageFallback.Solid(Color.Green)) }
      val none = renderScene { MirageCard(MirageFallback.None) }
      cardMeanAbsDiff(card, none).shouldBeLessThan(1.0)
      cardMeanAbsDiff(card, filled).shouldBeGreaterThan(1.0)
    }

    test("a content fallback does not cover a missing capture") {
      val content = MirageFallback.Content(Modifier.background(Color.Green))
      val card = renderScene { MirageCard(content, recording = false) }
      cardMeanAbsDiff(card, renderScene { StripedBackdrop() }).shouldBeLessThan(1.0)
    }

    for (layers in 0..3) {
      test("a solid fallback hides the backdrop in every frame below $layers layers") {
        var height by mutableIntStateOf(CARD_H / 2)
        withScene({
          Box(Modifier.size(SURFACE.dp)) {
            val sky = rememberSky()
            // Both read the height, so the sky and the layers record again when the overlay grows.
            val backdrop = Modifier.drawBehind { if (height > 0) drawRect(Color.Red) }
            val layer = Modifier.graphicsLayer().drawBehind { if (height > 0) drawRect(Color.Red) }
            Box(Modifier.fillMaxSize().sky(sky).then(backdrop), Alignment.Center) {
              Layered(layers, layer) {
                Box(
                  Modifier.size(CARD_W.dp, height.dp)
                    .mirage(sky, fallback = MirageFallback.Solid(Color.Green)) { filter(Hide) },
                )
              }
            }
          }
        }) {
          val first = (1..3).map { redRows(pump(1), height) }
          val grown = (1..3).map {
            height = CARD_H / 2 + CARD_H / 6 * it
            redRows(pump(1), height)
          }
          (first to grown) shouldBe (listOf(0, 0, 0) to listOf(0, 0, 0))
          // Neither the cover nor a capture that contains it stays: the effect turns red into blue.
          val center = (SURFACE * SURFACE / 2 + SURFACE / 2) * 4
          pump(3).slice(center..center + 2).map { it.toInt() and 0xFF } shouldBe listOf(0, 0, 255)
        }
      }
    }

    // Checking whether a pipeline draws must not build the effect of a filter for an overlay.
    for (fallback in listOf(
      MirageFallback.Solid(Color.Green),
      MirageFallback.Content(Modifier.background(Color.Green)),
    )) {
      test("a pipeline of only an overlay draws with $fallback") {
        fun card(fallback: MirageFallback) = renderScene {
          BackdropScene { sky -> Card(Modifier.mirage(sky, fallback = fallback) { overlay(Fill) }) }
        }
        cardMeanAbsDiff(card(fallback), card(MirageFallback.None)).shouldBeLessThan(1.0)
        cardMeanAbsDiff(card(fallback), filled).shouldBeGreaterThan(1.0)
      }

      test("a pipeline of only an overlay draws over content with $fallback") {
        fun card(fallback: MirageFallback) = renderScene {
          BackdropScene { Card(Modifier.mirage(fallback = fallback) { overlay(Fill) }) }
        }
        cardMeanAbsDiff(card(fallback), card(MirageFallback.None)).shouldBeLessThan(1.0)
        cardMeanAbsDiff(card(fallback), filled).shouldBeGreaterThan(1.0)
      }
    }

    test("a disabled effect shows no fallback") {
      val card = renderScene {
        MirageCard(MirageFallback.Solid(Color.Green), recording = false, enabled = false)
      }
      cardMeanAbsDiff(card, renderScene { StripedBackdrop() }).shouldBeLessThan(1.0)
    }
  })

@Composable
private fun Card(modifier: Modifier) = Box(Modifier.size(CARD_W.dp, CARD_H.dp).then(modifier))

@Composable
private fun MirageCard(
  fallback: MirageFallback,
  recording: Boolean = true,
  enabled: Boolean = true,
) = BackdropScene(recording = recording) { sky ->
  Card(
    Modifier.mirage(sky = sky, enabled = enabled, fallback = fallback) {
      filter(MirageShaders.Duotone) {
        shadow(Color.Blue)
        highlight(Color.Red)
      }
    },
  )
}

private const val RED = "half4 main(float2 xy) { return half4(1.0, 0.0, 0.0, 1.0); }"

private class OverlayOnlyUniforms : ShaderUniforms()

private val Fill = MirageShader.generate("fill", ::OverlayOnlyUniforms, agsl = RED, sksl = RED)

private const val BLUE =
  "half4 main(float2 xy) { half4 c = content.eval(xy); return half4(0.0, 0.0, c.r, c.a); }"

private val Hide = MirageShader.imageFilter("hide", ::OverlayOnlyUniforms, agsl = BLUE, sksl = BLUE)

@Composable
private fun Layered(layers: Int, layer: Modifier, content: @Composable () -> Unit) {
  if (layers == 0) content() else Box(layer) { Layered(layers - 1, layer, content) }
}

/** How many rows of the middle column show red in a centered card of [height]. */
private fun redRows(frame: ByteArray, height: Int): Int {
  val top = (SURFACE - height) / 2
  return (top + 1 until top + height - 1).count { y ->
    (frame[(y * SURFACE + SURFACE / 2) * 4].toInt() and 0xFF) > 128
  }
}
