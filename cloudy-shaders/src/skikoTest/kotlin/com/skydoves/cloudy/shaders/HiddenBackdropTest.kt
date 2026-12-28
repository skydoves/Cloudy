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
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.cloudy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A mosaic must not show the backdrop, from the first frame on. */
internal class HiddenBackdropTest {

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

  /** With a layer in between, the first frames come from a recording of the sky. */
  @Test
  fun aMosaicBelowLayersHidesTheBackdropFromTheFirstFrame() {
    for (layers in 1..3) {
      for (frames in 1..4) {
        val drawn = render(frames = frames) { MaterialScene(layers = layers, panel = hidingPanel) }
        assertNull(detailIn(drawn.pixels(), 120, 80), "$layers layers, frame $frames")
      }
    }
  }

  /** Otherwise the cells flicker while thin strokes scroll below them. Without the blur they are off by over 100. */
  @Test
  fun theCellsOfAMosaicShowTheMeanWhereverTheStrokesAre() {
    val off = (0..5).map { scroll ->
      fun drawn(panel: (Sky) -> Modifier) =
        render { MaterialScene(opaqueSky = false, scroll = scroll, panel = panel) }.pixels()
      offTheMean(drawn(hidingPanel), drawn { Modifier }, 120, 80)
    }
    assertTrue(off.all { it <= 24 }, "off the mean by $off")
  }

  @Test
  fun aMosaicHidesTheBackdropWhateverItsParametersAre() {
    fun drawn(uniforms: MosaicUniforms.() -> Unit) = render {
      MaterialScene { sky -> Modifier.cloudy(sky, CloudyTextures.Mosaic(uniforms)) }
    }.pixels()

    val plain = render { MaterialScene { Modifier } }.pixels()
    val fallback = render {
      MaterialScene(recording = false) { sky -> Modifier.cloudy(sky, CloudyTextures.Mosaic) }
    }.pixels()
    val usual = drawn {}
    assertFalse(isOneColor(usual, 120, 80), "the mosaic does not show")
    for (size in listOf(Float.NaN, 0f, -8f, Float.NEGATIVE_INFINITY)) {
      assertNull(mismatch(drawn { cellSize(size) }, usual), "cellSize $size")
    }
    assertNull(mismatch(drawn { cellSize(Dp.Unspecified) }, usual))
    for (amount in listOf(Float.NaN, 1.5f, Float.POSITIVE_INFINITY)) {
      assertNull(mismatch(drawn { amount(amount) }, usual), "amount $amount")
    }
    val onePlainColor = drawn { cellSize(Float.POSITIVE_INFINITY) }
    assertTrue(isOneColor(onePlainColor, 120, 80), "more than one cell")
    assertNotNull(mismatch(onePlainColor, fallback), "the mosaic of one cell does not show")
    val none = drawn { amount(0f) }
    assertNull(mismatch(none, plain), "amount 0")
    assertNull(mismatch(drawn { amount(-0.5f) }, none))
  }

  @Test
  fun frostedGlassLimitsItsAmount() {
    fun drawn(amount: Float) = render {
      MaterialScene { sky -> Modifier.cloudy(sky, CloudyTextures.Frosted { amount(amount) }) }
    }.pixels()

    val plain = render { MaterialScene { Modifier } }.pixels()
    assertNull(mismatch(drawn(0f), plain), "amount 0")
    assertNotNull(mismatch(drawn(1f), plain), "the glass does not show")
    assertNull(mismatch(drawn(-0.5f), drawn(0f)))
    for (amount in listOf(
      1.5f,
      Float.NaN,
    )) {
      assertNull(mismatch(drawn(amount), drawn(1f)), "$amount")
    }
  }

  @Test
  fun theCheckNoticesAPlainBackdrop() {
    val plain = render { MaterialScene { Modifier } }
    assertNotNull(detailIn(plain.pixels(), 120, 80))
  }
}
