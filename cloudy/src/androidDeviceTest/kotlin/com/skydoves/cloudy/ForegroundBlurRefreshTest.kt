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

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The foreground `Modifier.cloudy(radius)` must blur what its content shows now, not what it showed. */
@SdkSuppress(minSdkVersion = 26) // captureToImage needs PixelCopy for windows
internal class ForegroundBlurRefreshTest {

  @get:Rule
  val rule = createComposeRule()

  private var color by mutableStateOf(Color.Red)
  private var blurred by mutableStateOf(false)

  @Test
  fun recomposedContent_isBlurredAgain() {
    rule.setContent {
      val current = color
      Box(
        // Capturing the color makes a new callback per color, so the modifier updates with the content.
        Modifier.testTag("blur").size(100.dp).cloudy(radius = 10.pxToDp()) { onState(it, current) },
      ) {
        Canvas(Modifier.fillMaxSize()) { drawRect(current) }
      }
    }
    assertBlurFollowsColor()
  }

  @Test
  fun redrawnContent_isBlurredAgain() {
    rule.setContent {
      Box(
        Modifier.testTag("blur").size(100.dp).cloudy(radius = 10.pxToDp()) {
          onState(it, Color.Red)
        },
      ) {
        Canvas(Modifier.fillMaxSize()) { drawRect(color) }
      }
    }
    assertBlurFollowsColor()
  }

  /** The modifier is equal on every recomposition here, so only the content itself changes. */
  @Test
  fun recomposedContent_belowAnUnchangedModifier_isBlurredAgain() {
    val onStateChanged: (CloudyState) -> Unit = { onState(it, Color.Red) }
    rule.setContent {
      val current = color
      Box(
        Modifier.testTag(
          "blur",
        ).size(100.dp).cloudy(radius = 10.pxToDp(), onStateChanged = onStateChanged),
      ) {
        Canvas(Modifier.fillMaxSize()) { drawRect(current) }
      }
    }
    assertBlurFollowsColor()
  }

  @Test
  fun unchangedContent_isCapturedOnce() {
    var frame by mutableStateOf(0)
    val captures = mutableSetOf<CloudyState>()
    rule.setContent {
      // No layer in between: every change of the sibling redraws the blur as well.
      Box(Modifier.size(200.dp)) {
        Canvas(Modifier.fillMaxSize()) { drawCircle(Color.Green, radius = frame.toFloat()) }
        Box(
          Modifier.testTag("blur").size(100.dp).cloudy(radius = 10.pxToDp()) {
            if (it is CloudyState.Success.Captured) captures += it
            onState(it, Color.Red)
          },
        ) {
          Canvas(Modifier.fillMaxSize()) { drawRect(color) }
        }
      }
    }
    rule.waitUntil(TIMEOUT_MS) { blurred }
    settle()
    val initial = captures.size

    repeat(30) {
      frame++
      settle(millis = 16)
    }
    settle()
    assertEquals("captures while only a sibling redraws", initial, captures.size)

    color = Color.Blue
    settle()
    val afterChange = captures.size
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
      assertTrue("$initial then $afterChange captures", afterChange - initial in 1..2)
    }
    settle()
    assertEquals("captures of a still screen", afterChange, captures.size)
  }

  /** Lets real time pass, which the debounce and the blur thread run on. */
  private fun settle(millis: Long = 1_000L) {
    rule.waitForIdle()
    Thread.sleep(millis)
    rule.waitForIdle()
  }

  private fun onState(state: CloudyState, content: Color) {
    if (content == Color.Red && state is CloudyState.Success) blurred = true
  }

  private fun assertBlurFollowsColor() {
    rule.waitUntil(TIMEOUT_MS) { blurred }
    assertEquals("the first blur", hex(Color.Red.toArgb()), hex(centerPixel()))

    color = Color.Blue
    val deadline = System.currentTimeMillis() + TIMEOUT_MS
    do {
      rule.waitForIdle()
    } while (centerPixel() != Color.Blue.toArgb() && System.currentTimeMillis() < deadline)
    assertEquals("the blur after the change", hex(Color.Blue.toArgb()), hex(centerPixel()))
  }

  private fun centerPixel(): Int {
    val image = rule.onNodeWithTag("blur").captureToImage().asAndroidBitmap()
    return image.getPixel(image.width / 2, image.height / 2)
  }

  private fun hex(argb: Int): String = "#%08X".format(argb)

  private companion object {
    const val TIMEOUT_MS = 5_000L
  }
}
