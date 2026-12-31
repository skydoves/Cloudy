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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs
import android.graphics.Color as AndroidColor

@SdkSuppress(minSdkVersion = 29)
internal class SkyCaptureChangesTest {

  @get:Rule
  val rule = createComposeRule()

  private var follows by mutableStateOf(true)
  private var second by mutableStateOf(false)
  private var color by mutableStateOf(Color.White)
  private lateinit var sky: Sky

  private var side by mutableStateOf(80.dp)

  private fun show(useDefault: Boolean = false, scrollable: Boolean = false) {
    rule.setContent {
      sky = if (useDefault) rememberSky() else rememberSky(followsContent = follows)
      Box(Modifier.size(side).testTag("root")) {
        val source = Modifier.matchParentSize().sky(sky).background(color)
        if (scrollable) {
          Box(source.verticalScroll(rememberScrollState())) { Box(Modifier.size(240.dp)) }
        } else {
          Box(source)
        }
        if (second) Box(Modifier.matchParentSize().sky(sky).background(Color.Black))
        Box(Modifier.matchParentSize().marked(sky))
      }
    }
    awaitGreen(128)
  }

  @Test
  fun defaultTracksContent() = checkTracking(useDefault = true)

  @Test
  fun explicitTrueTracksContent() = checkTracking(useDefault = false)

  private fun checkTracking(useDefault: Boolean) {
    show(useDefault = useDefault)
    rule.runOnIdle { color = Color(0xFF808080) }
    awaitGreen(64)
    rule.runOnIdle { color = Color.White }
    awaitGreen(128)
  }

  @Test
  fun aScrollGestureRefreshesAFrozenCapture() {
    follows = false
    show(scrollable = true)
    changeWhileFrozen()
    rule.onNodeWithTag("root").performTouchInput { swipeUp() }
    awaitGreen(64)
  }

  @Test
  fun resizingRefreshesAFrozenCapture() {
    follows = false
    show()
    changeWhileFrozen()
    rule.runOnIdle { side = 100.dp }
    awaitGreen(64)
  }

  private fun changeWhileFrozen() {
    rule.runOnIdle { color = Color(0xFF808080) }
    rule.mainClock.advanceTimeBy(1_000)
    assertEquals(128.0, green().toDouble(), 4.0)
  }

  @Test
  fun theEarlierSourceCanTakeOverAgain() {
    show()
    rule.runOnIdle { second = true }
    rule.waitForIdle()
    rule.runOnIdle {
      second = false
      color = Color(0xFF808080)
    }
    awaitGreen(64)
    rule.runOnIdle { color = Color.White }
    awaitGreen(128)
  }

  @Test
  fun togglingKeepsTheSkyAndResumesFromTheCurrentBackdrop() {
    follows = false
    show()
    val original = sky
    changeWhileFrozen()
    rule.runOnIdle { follows = true }
    awaitGreen(64)
    assertSame(original, sky)
    rule.runOnIdle { follows = false }
    rule.waitForIdle()
    rule.runOnIdle { color = Color.White }
    rule.mainClock.advanceTimeBy(1_000)
    assertEquals(64.0, green().toDouble(), 4.0)
    rule.runOnIdle { original.invalidate() }
    awaitGreen(128)
  }

  private fun green(): Int {
    val image = rule.onNodeWithTag("root").captureFrame().asAndroidBitmap()
    return AndroidColor.green(image.getPixel(image.width / 2, image.height / 2))
  }

  private fun awaitGreen(value: Int) {
    rule.waitUntil(5_000) { abs(green() - value) <= 4 }
  }
}
