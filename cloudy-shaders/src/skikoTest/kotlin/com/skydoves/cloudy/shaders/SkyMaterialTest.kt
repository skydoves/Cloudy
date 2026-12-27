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

package com.skydoves.cloudy.shaders

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import com.skydoves.cloudy.ExperimentalMirage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class SkyMaterialTest {

  @Test
  fun aMosaicHidesTheBackdropFromTheFirstFrame() {
    for (frames in 1..3) {
      val drawn = render(frames = frames) { MaterialScene(panel = hidingPanel) }
      assertNull(detailIn(drawn.pixels(), 120, 80), "frame $frames")
    }
  }

  @Test
  fun aMosaicHidesABackdropWhoseBackgroundIsNotInTheSky() {
    for (frames in 1..3) {
      val drawn = render(frames = frames) { MaterialScene(opaqueSky = false, panel = hidingPanel) }
      assertNull(detailIn(drawn.pixels(), 120, 80), "frame $frames")
      if (frames == 3) assertTrue(hasCells(drawn.pixels()), "the mosaic does not show")
    }
    val plain = render { MaterialScene(opaqueSky = false) { Modifier } }
    assertNotNull(detailIn(plain.pixels(), 120, 80))
  }

  @Test
  fun aMosaicHidesTheBackdropWhateverItsParametersAre() {
    fun drawn(uniforms: MosaicUniforms.() -> Unit) = render {
      MaterialScene { sky -> Modifier.skyMaterial(sky, CloudyShaders.Mosaic, uniforms = uniforms) }
    }.pixels()

    val usual = drawn {}
    for (size in listOf(Float.NaN, 0f, -8f, Float.NEGATIVE_INFINITY)) {
      assertNull(mismatch(drawn { cellSize(size) }, usual), "cellSize $size")
    }
    assertNull(mismatch(drawn { cellSize(Dp.Unspecified) }, usual))
    for (amount in listOf(Float.NaN, 1.5f, Float.POSITIVE_INFINITY)) {
      assertNull(mismatch(drawn { amount(amount) }, usual), "amount $amount")
    }
    val onePlainColor = drawn { cellSize(Float.POSITIVE_INFINITY) }
    assertNull(detailIn(onePlainColor, 120, 80))
    val none = drawn { amount(0f) }
    assertNull(mismatch(drawn { amount(-0.5f) }, none))
  }

  @Test
  fun aTranslucentFallbackIsDrawnOnce() {
    val drawn = render {
      MaterialScene(recording = false, opaqueSky = false) { sky ->
        Modifier.skyMaterial(sky, CloudyShaders.Reeded, fallback = Color.Blue.copy(alpha = 0.5f))
      }
    }.pixels()
    val expected = render {
      MaterialScene(recording = false, opaqueSky = false) {
        Modifier.background(Color.Blue.copy(alpha = 0.5f))
      }
    }.pixels()
    assertNull(mismatch(drawn, expected))
  }

  @Test
  fun theCheckNoticesAPlainBackdrop() {
    val plain = render { MaterialScene { Modifier } }
    assertNotNull(detailIn(plain.pixels(), 120, 80))
  }

  @Test
  fun anOpaqueScrimTakesThePlaceOfAMaterialThatCannotDraw() {
    val drawn = render {
      MaterialScene(recording = false) { sky ->
        Modifier.skyMaterial(sky, CloudyShaders.Reeded, scrim = Color.Blue.copy(alpha = 0.3f))
      }
    }
    assertEquals(
      Color.Blue.toArgb(),
      drawn.pixels()[
        SCENE_HEIGHT / 2 * SCENE_WIDTH +
          SCENE_WIDTH / 2,
      ],
    )
  }

  @Test
  fun theFallbackIsNotSeenOnceTheMaterialDraws() {
    fun panel(fallback: Color) = render {
      MaterialScene { sky ->
        Modifier.skyMaterial(sky, CloudyShaders.Frosted, fallback = fallback)
      }
    }
    assertNull(mismatch(panel(Color.Red).pixels(), panel(Color.Green).pixels()))
  }
}
