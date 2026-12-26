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

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.PixelCopy
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Radius 0 and the CPU blur sample captures of different scales. Below API 28 a capture lands frames
 * later, so a switch must not show what the other scale captured before the content changed.
 *
 * Samples the window on every frame, because the wrong content is gone by the time Compose is idle.
 */
@SdkSuppress(minSdkVersion = 26) // PixelCopy for windows
internal class BackdropRadiusSwitchTest {

  private lateinit var window: Window
  private lateinit var sky: Sky
  private var radius by mutableStateOf(0)
  private var tint by mutableStateOf(Color.Transparent)
  private var backdrop by mutableStateOf(Color.Red)

  @Test
  fun toRadiusZero_neverShowsOlderContent() = assertNoOlderContent(from = 0, via = 20)

  @Test
  fun fromRadiusZero_neverShowsOlderContent() = assertNoOlderContent(from = 20, via = 0)

  /** A new tint replaces the node's blur effect, which must not forget what the overlay showed. */
  @Test
  fun fromRadiusZero_withANewTint_neverShowsOlderContent() =
    assertNoOlderContent(from = 20, via = 0) { tint = Color.Blue.copy(alpha = 0.02f) }

  /** Captures red at [from], turns the backdrop blue at [via], then returns to [from]. */
  private fun assertNoOlderContent(from: Int, via: Int, onReturn: () -> Unit = {}) {
    radius = from
    // Not a Compose test rule: its clock holds recompositions back until the test waits for idle.
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        window = activity.window
        activity.setContentView(ComposeView(activity).apply { setContent { Backdrop() } })
      }
      sampleFrames(until = RED) {}
      sampleFrames(until = RED) { radius = via }
      sampleFrames(until = BLUE) {
        backdrop = Color.Blue
        sky.invalidate()
      }

      val frames = sampleFrames(until = BLUE) {
        radius = from
        onReturn()
      }
      assertEquals("showed older content", emptyList<Int>(), frames.filter { it != BLUE })
    }
  }

  @Composable
  private fun Backdrop() {
    sky = rememberSky()
    Box(Modifier.fillMaxSize().sky(sky), Alignment.Center) {
      Canvas(Modifier.fillMaxSize()) { drawRect(backdrop) }
      Box(
        Modifier.size(200.dp)
          .cloudy(
            sky = sky,
            radius = radius.pxToDp(),
            tint = tint,
            fallback = BlurFallback.CpuBlur,
          ),
      )
    }
  }

  /**
   * Applies [change] and returns the window's center color on each of the next frames, at least
   * [MIN_FRAMES] of them and until the color is [until]. Counts frames, not time, for slow emulators.
   */
  private fun sampleFrames(until: Int, change: () -> Unit): List<Int> {
    val colors = Collections.synchronizedList(mutableListOf<Int>())
    val done = CountDownLatch(1)
    val handler = Handler(Looper.getMainLooper())
    handler.post {
      val x = window.decorView.width / 2
      val y = window.decorView.height / 2
      change()
      Choreographer.getInstance().postFrameCallback(object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
          if (done.count == 0L) return
          val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
          PixelCopy.request(window, Rect(x, y, x + 1, y + 1), pixel, { result ->
            if (result == PixelCopy.SUCCESS) colors += pixel.getPixel(0, 0)
            if (colors.size >= MIN_FRAMES && colors.last() == until) done.countDown()
          }, handler)
          Choreographer.getInstance().postFrameCallback(this)
        }
      })
    }
    val reached = done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
    done.countDown()
    val sampled = synchronized(colors) { colors.toList() }
    assertTrue("sampled ${sampled.size} frames, last ${sampled.lastOrNull()}", reached)
    return sampled
  }

  private companion object {
    const val MIN_FRAMES = 30
    const val TIMEOUT_SECONDS = 30L
    const val RED = android.graphics.Color.RED
    const val BLUE = android.graphics.Color.BLUE
  }
}
