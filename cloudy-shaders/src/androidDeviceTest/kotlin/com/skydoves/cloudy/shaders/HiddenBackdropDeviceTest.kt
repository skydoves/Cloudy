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

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A mosaic must not show the backdrop on any Android version, in any frame. */
internal class HiddenBackdropDeviceTest {

  @get:Rule
  val rule = createEmptyComposeRule()

  private var scenario: ActivityScenario<SceneActivity>? = null

  @After
  fun close() {
    scenario?.close()
  }

  private var panelSize by mutableStateOf(DpSize(60.dp, 40.dp))

  // What the first frames show depends on timing, so these start several times.

  @Test
  fun aMosaicHidesTheBackdropInEveryFrame() {
    rule.mainClock.autoAdvance = false
    repeat(STARTS) {
      panelSize = DpSize(60.dp, 40.dp)
      setScene(panel = hidingPanel)
      watch(120, 80)
      panelSize = DpSize(50.dp, 30.dp)
      watch(100, 60)
    }
  }

  @Test
  fun aMosaicHidesABackdropWhoseBackgroundIsNotInTheSky() {
    rule.mainClock.autoAdvance = false
    repeat(STARTS) {
      setScene(opaqueSky = false, panel = hidingPanel)
      watch(120, 80)
    }
  }

  /** The scene that the tests above look at would fail them without a mosaic. */
  @Test
  fun theCheckNoticesAPlainBackdrop() {
    rule.mainClock.autoAdvance = false
    setScene { Modifier }
    assertNotNull(detailIn(capture(), 120, 80))
  }

  @Test
  fun aMosaicHidesTheBackdropWithoutUsableParameters() {
    if (Build.VERSION.SDK_INT < 29) return
    var uniforms by mutableStateOf<MosaicUniforms.() -> Unit>({ cellSize(10.dp) })
    rule.mainClock.autoAdvance = false
    setScene { sky -> Modifier.cloudy(sky, CloudyTextures.Mosaic { uniforms() }) }
    watch(120, 80)
    for (amount in listOf(Float.NaN, 1.5f)) {
      uniforms = {
        cellSize(10.dp)
        amount(amount)
      }
      watch(120, 80)
    }
    // One cell covers the whole panel.
    uniforms = {
      cellSize(Float.POSITIVE_INFINITY)
      amount(1f)
    }
    val deadline = System.currentTimeMillis() + TIMEOUT_MS
    do {
      val pixels = capture()
      assertNull(detailIn(pixels, 120, 80))
      assertTrue("still more than one cell", System.currentTimeMillis() < deadline)
      rule.mainClock.advanceTimeByFrame()
    } while (!isOneColor(pixels, 120, 80))
  }

  /** No scroll and no `Sky.invalidate()` tells the panel that the backdrop changed. */
  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun aMosaicFollowsTheBackdrop() {
    var color by mutableStateOf(Color.Red)
    show {
      val sky = rememberSky()
      Box(Modifier.testTag("scene").size(80.dp).sky(sky)) {
        Canvas(Modifier.fillMaxSize()) { drawRect(color) }
        Box(Modifier.size(40.dp).cloudy(sky, CloudyTextures.Mosaic { cellSize(10.dp) }))
      }
    }
    for (next in listOf(Color.Red, Color.Green, Color.Blue)) {
      color = next
      val deadline = System.currentTimeMillis() + TIMEOUT_MS
      var shown: Int
      do {
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()
        val image = rule.onNodeWithTag("scene").captureFrame().asAndroidBitmap()
          .copy(android.graphics.Bitmap.Config.ARGB_8888, false)
        shown = image.getPixel(image.width / 4, image.height / 4)
      } while (shown != next.toArgb() && System.currentTimeMillis() < deadline)
      assertEquals(Integer.toHexString(next.toArgb()), Integer.toHexString(shown))
    }
  }

  @Test
  fun anOpaqueTintTakesThePlaceOfATextureThatCannotDraw() {
    if (Build.VERSION.SDK_INT >= 29) return
    setScene { sky ->
      Modifier.cloudy(sky, CloudyTextures.Reeded, tint = Color.Blue.copy(alpha = 0.3f))
    }
    assertEquals(Color.Blue.toArgb(), capture()[SCENE_HEIGHT / 2 * SCENE_WIDTH + SCENE_WIDTH / 2])
  }

  /**
   * Shows the scene in a new activity. It has to be set before: with the clock standing still, an activity
   * that is there already keeps showing what it had.
   */
  private fun setScene(opaqueSky: Boolean = true, panel: (Sky) -> Modifier) = show {
    CompositionLocalProvider(LocalDensity provides SCENE_DENSITY) {
      Box(Modifier.testTag("scene")) {
        MaterialScene(panelSize, opaqueSky = opaqueSky, panel = panel)
      }
    }
  }

  private fun show(scene: @Composable () -> Unit) {
    scenario?.close()
    SceneActivity.scene = scene
    scenario = ActivityScenario.launch(SceneActivity::class.java)
  }

  /** Looks at every frame until the mosaic shows, and at a few after it. */
  private fun watch(width: Int, height: Int) {
    val deadline = System.currentTimeMillis() + TIMEOUT_MS
    var shown = 0
    var frame = 0
    while (shown < FRAMES_AFTER) {
      val pixels = capture()
      assertNull("frame $frame", detailIn(pixels, width, height))
      if (Build.VERSION.SDK_INT < 29 || hasCells(pixels)) shown++
      assertTrue("the mosaic never showed", System.currentTimeMillis() < deadline)
      rule.mainClock.advanceTimeByFrame()
      frame++
    }
  }

  private fun capture(): IntArray {
    rule.waitForIdle()
    val image = rule.onNodeWithTag("scene").captureFrame().asAndroidBitmap()
    return image.copy(android.graphics.Bitmap.Config.ARGB_8888, false).pixels()
  }

  private companion object {
    const val TIMEOUT_MS = 20_000L
    const val FRAMES_AFTER = 5
    const val STARTS = 5
  }
}
