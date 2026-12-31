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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * End-to-end skiko proof of the backdrop render path — the first test to actually drive
 * `Modifier.sky` + backdrop sampling (`Modifier.cloudy(sky = …)` / `Modifier.mirage(sky = …)`) through
 * a real Compose scene, not raw SKSL rasterization like [MirageThinFilmRasterTest].
 *
 * It renders a fixed-size hierarchy into an `ImageComposeScene` (raster N32 surface, so no GPU) and
 * reads back the composed pixels. The sky recorder records the striped backdrop into
 * [Sky.backgroundLayer] during its draw and the descendant overlay samples it in the same draw pass,
 * so a single `ImageComposeScene.render` captures and samples — but `onGloballyPositioned` (which sets
 * [Sky.sourceBounds]) lands in the layout pass, and the overlay needs those bounds to offset into the
 * backdrop, so this pumps two frames before reading to keep the two-pass capture robust.
 *
 * The contracts asserted (all against the CURRENT skiko behavior, a safety net before the M2 blur
 * refactor):
 *  - radius-20 backdrop blur differs from radius-0 (the blur executed),
 *  - radius-0 equals the raw backdrop (passthrough),
 *  - a mirage color filter (`filter(Duotone)`) over the backdrop differs from the same node with the pipeline
 *    disabled, and the disabled render equals the raw backdrop (passthrough).
 */
internal class SkyBackdropRasterTest :
  FunSpec({

    test(
      "radius-20 backdrop blur differs from radius-0, and radius-0 is the raw backdrop passthrough",
    ) {
      val raw = renderScene { StripedBackdrop() }
      val radius0 = renderScene { CloudyCard(radius = 0.dp) }
      val radius20 = renderScene { CloudyCard(radius = 20.dp) }

      // radius-0 draws the backdrop region unblurred: the card region must match the raw backdrop.
      cardMeanAbsDiff(radius0, raw).shouldBe(0.0)
      // radius-20 blurs the striped backdrop inside the card: the stripes soften, so the card pixels
      // must move measurably away from the sharp radius-0 render.
      cardMeanAbsDiff(radius20, radius0).shouldBeGreaterThan(1.0)
    }

    test("a layer between the sky and the overlay does not change the blur") {
      val raw = renderScene { StripedBackdrop() }
      val inline = renderScene { CloudyCard(radius = 20.dp) }
      for (layers in 1..2) {
        val layered = renderScene(frames = 6) { LayeredCard(layers) }
        cardMeanAbsDiff(layered, raw).shouldBeGreaterThan(20.0)
        // The layered card blurs a downscaled capture, so it is close to the inline one, not equal.
        cardMeanAbsDiff(layered, inline).shouldBeLessThan(6.0)
      }
    }

    test("a layer between the sky and the overlay supports shapes in dp") {
      // A dp corner makes the shape read the density while the overlay's layer records.
      val shape = RoundedCornerShape(32.dp)
      val inline = renderScene { CloudyCard(radius = 20.dp, shape = shape) }
      val layered = renderScene(frames = 6) { LayeredCard(layers = 1, shape = shape) }
      val rectangle = renderScene(frames = 6) { LayeredCard(layers = 1) }
      cardMeanAbsDiff(layered, inline).shouldBeLessThan(6.0)
      // The corners show the sharp backdrop, so the shape did clip.
      cardMeanAbsDiff(layered, rectangle).shouldBeGreaterThan(1.0)
    }

    test("an overlay inside a layer does not sample its own tint") {
      val early =
        renderScene(frames = 6) { LayeredCard(layers = 1, tint = Color.Red.copy(alpha = 0.3f)) }
      val late = renderScene(frames = 30) {
        LayeredCard(layers = 1, tint = Color.Red.copy(alpha = 0.3f), refresh = true)
      }
      cardMeanAbsDiff(late, early).shouldBeLessThan(1.0)
    }

    test("a tint over the radius-0 backdrop changes the card pixels") {
      // The Android instrumented path can't screenshot a tinted backdrop (captureToImage of the
      // compositing tint over the sky layer SIGSEGVs the RenderThread — see SkyBackdropScreenshotTest),
      // so the tint pixel contract is asserted here on skiko where the capture is safe.
      val untinted = renderScene { CloudyCard(radius = 0.dp) }
      val tinted = renderScene { CloudyCard(radius = 0.dp, tint = Color.White.copy(alpha = 0.4f)) }
      cardMeanAbsDiff(tinted, untinted).shouldBeGreaterThan(1.0)
    }

    test(
      "mirage backdrop color filter grades the backdrop, and disabled is the raw backdrop passthrough",
    ) {
      val raw = renderScene { StripedBackdrop() }
      val disabled = renderScene { MirageCard(enabled = false) }
      val graded = renderScene { MirageCard(enabled = true) }

      // A bypassed pipeline draws the node content over the raw backdrop unchanged in the card region.
      cardMeanAbsDiff(disabled, raw).shouldBe(0.0)
      // The Duotone color filter remaps the backdrop luminance, so the graded card must differ from both
      // the disabled render and the raw backdrop.
      cardMeanAbsDiff(graded, disabled).shouldBeGreaterThan(1.0)
    }

    test("a tint blends source-over on top of the blurred backdrop") {
      val tint = Color.Red.copy(alpha = 0.4f)
      val untinted = renderScene { CloudyCard(radius = 20.dp) }
      val tinted = renderScene { CloudyCard(radius = 20.dp, tint = tint) }

      val expected = untinted.copyOf()
      for (y in 0 until CARD_H) {
        for (x in 0 until CARD_W) {
          val i = cardByteIndex(x, y)
          listOf(tint.red, tint.green, tint.blue).forEachIndexed { c, channel ->
            val under = untinted[i + c].toInt() and 0xFF
            expected[i + c] =
              (channel * 255f * tint.alpha + under * (1f - tint.alpha)).roundToInt().toByte()
          }
        }
      }
      cardMeanAbsDiff(tinted, expected).shouldBeLessThan(1.0)
      cardMeanAbsDiff(tinted, untinted).shouldBeGreaterThan(10.0)
    }

    test("a rounded shape clips the blur and its tint at the corners only") {
      val tint = Color.Red.copy(alpha = 0.4f)
      val raw = renderScene { StripedBackdrop() }
      val square = renderScene { CloudyCard(radius = 20.dp, tint = tint) }
      val rounded =
        renderScene { CloudyCard(radius = 20.dp, tint = tint, shape = RoundedCornerShape(40.dp)) }

      // A 40 dp corner leaves the outer 8 px square of the card outside the shape.
      val corner = 0 until 8
      cardMeanAbsDiff(rounded, raw, columns = corner, rows = corner).shouldBe(0.0)
      cardMeanAbsDiff(square, raw, columns = corner, rows = corner).shouldBeGreaterThan(10.0)
      cardMeanAbsDiff(rounded, square, columns = 42 until CARD_W - 42).shouldBe(0.0)
    }

    test("removing and restoring the sky recorder drops and restores the blur") {
      val raw = renderScene { StripedBackdrop() }
      var recording by mutableStateOf(true)
      val states = mutableListOf<CloudyState>()
      val sky = Sky()
      withScene(
        {
          BackdropScene(sky, recording) {
            Box(
              Modifier.size(CARD_W.dp, CARD_H.dp).cloudy(it, radius = 20.dp) { state ->
                states += state
              },
            )
          }
        },
      ) {
        val blurred = pump(2)
        cardMeanAbsDiff(blurred, raw).shouldBeGreaterThan(20.0)

        recording = false
        cardMeanAbsDiff(pump(2), raw).shouldBe(0.0)
        sky.backgroundLayer.shouldBeNull()

        recording = true
        cardMeanAbsDiff(pump(2), blurred).shouldBe(0.0)
      }
      states.shouldContainExactly(CloudyState.Success.Applied)
    }

    test("a state that nothing shows draws no frame") {
      for (layer in listOf(Modifier, Modifier.graphicsLayer())) {
        var unseen by mutableIntStateOf(0)
        withScene(
          content = {
            BackdropScene { sky -> Box(layer.size(80.dp).cloudy(sky = sky, radius = 10.dp)) }
          },
        ) {
          pump(5)
          wantsFrame shouldBe false
          val frames = (1..20).count {
            unseen++
            Snapshot.sendApplyNotifications()
            wantsFrame.also { pump(3) }
          }
          frames shouldBe 0
        }
      }
    }

    test("an overlay below a layer follows content that goes back by itself after a scroll") {
      var stretch by mutableIntStateOf(0)
      withScene(
        content = {
          val sky = rememberSky()
          Box(Modifier.fillMaxSize().sky(sky)) {
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
              Canvas(Modifier.size(SURFACE.dp, 1000.dp)) {
                val level = (100 + stretch) / 255f
                drawRect(Color(level, level, level))
              }
            }
            Box(Modifier.align(Alignment.Center).graphicsLayer()) {
              Box(Modifier.size(CARD_W.dp, CARD_H.dp).cloudy(sky = sky, radius = 4.dp))
            }
          }
        },
      ) {
        fun lag(pixels: ByteArray) =
          abs(pixels[cardByteIndex(CARD_W / 2, CARD_H / 2)] - pixels[cardByteIndex(-20, 0)])
        pump(5)
        touch(PointerEventType.Press, Offset(20f, 200f))
        for (y in 1..5) {
          stretch = 4 * y
          touch(PointerEventType.Move, Offset(20f, 200f - 20 * y))
          pump(1)
        }
        // The finger rests, so that no fling follows and the scroll reports nothing any more.
        repeat(20) {
          touch(PointerEventType.Move, Offset(20f, 100f))
          pump(1)
        }
        touch(PointerEventType.Release, Offset(20f, 100f))
        pump(20)
        for (left in 16 downTo 0 step 4) {
          stretch = left
          pump(1)
        }
        lag(pump(5)) shouldBe 0
        wantsFrame shouldBe false
      }
    }

    test("a missing sky stays silent and the first backdrop reports Applied exactly once") {
      var recording by mutableStateOf(false)
      val states = mutableListOf<CloudyState>()
      val sky = Sky()
      withScene(
        {
          BackdropScene(sky, recording) {
            Box(
              Modifier.size(CARD_W.dp, CARD_H.dp).cloudy(it, radius = 20.dp) { state ->
                states += state
              },
            )
          }
        },
      ) {
        pump(2)
        states shouldBe emptyList<CloudyState>()
        recording = true
        pump(2)
        sky.invalidate()
        pump(10)
      }
      states.shouldContainExactly(CloudyState.Success.Applied)
    }
  })

@Composable
private fun CloudyCard(
  radius: Dp,
  tint: Color = Color.Transparent,
  shape: Shape = RectangleShape,
) = BackdropScene { sky ->
  Box(
    modifier = Modifier
      .size(CARD_W.dp, CARD_H.dp)
      .cloudy(sky = sky, radius = radius, tint = tint, shape = shape),
  )
}

/** The blurred card below [layers] layers. [refresh] keeps re-capturing the sky. */
@Composable
private fun LayeredCard(
  layers: Int,
  tint: Color = Color.Transparent,
  shape: Shape = RectangleShape,
  refresh: Boolean = false,
) = BackdropScene { sky ->
  if (refresh) LaunchedEffect(sky) { sky.invalidate(durationMillis = 10_000) }
  Box(if (layers > 1) Modifier.graphicsLayer { alpha = 0.999f } else Modifier) {
    Box(
      modifier = Modifier
        .clip(RectangleShape)
        .size(CARD_W.dp, CARD_H.dp)
        .cloudy(sky = sky, radius = 20.dp, tint = tint, shape = shape),
    )
  }
}

@Composable
private fun MirageCard(enabled: Boolean) = BackdropScene { sky ->
  Box(
    modifier = Modifier
      .size(CARD_W.dp, CARD_H.dp)
      .mirage(sky = sky, enabled = enabled) { filter(TestShaders.Duotone) },
  )
}
