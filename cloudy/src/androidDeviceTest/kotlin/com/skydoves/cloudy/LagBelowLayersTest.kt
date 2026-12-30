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
import android.util.Log
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.Rules
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** How many frames a glass is behind a backdrop that changes in every frame, below any number of layers. */
internal class LagBelowLayersTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val main = Handler(Looper.getMainLooper())

  /** Rises by one in each frame. */
  private var level by mutableIntStateOf(0)
  private var running by mutableIntStateOf(0)

  @After
  fun reset() {
    Rules.skipsUnplaced = true
  }

  @Composable
  private fun Below(layers: Int, content: @Composable () -> Unit) {
    if (layers == 0) return content()
    Box(Modifier.graphicsLayer()) { Below(layers - 1, content) }
  }

  @Composable
  private fun Screen(layers: Int) {
    val sky = rememberSky()
    LaunchedEffect(running) {
      if (running > 0) while (level < 130) withFrameNanos { level++ }
    }
    Box(Modifier.fillMaxSize().sky(sky)) {
      Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawRect(Color(level, level, level)) }
      Box(Modifier.align(Alignment.Center)) {
        Below(layers) {
          Box(
            Modifier.size(120.dp).cloudy(
              sky = sky,
              radius = 8.dp,
              // Half as bright, so that a glass that draws nothing does not pass for one that keeps up.
              tint = Color.Black.copy(alpha = 0.5f),
              fallback = BlurFallback.ColorOverlay(Color.Black.copy(alpha = 0.5f)),
            ),
          )
        }
      }
    }
  }

  /** The backdrop beside the glass, and the glass, in one frame. */
  private fun look(activity: ComponentActivity): Pair<Int, Int>? {
    val view = activity.window.decorView
    val row = Bitmap.createBitmap(view.width / 2, 1, Bitmap.Config.ARGB_8888)
    val copied = CountDownLatch(1)
    var result = -1
    val middle = view.height / 2
    PixelCopy.request(activity.window, Rect(0, middle, view.width / 2, middle + 1), row, {
      result = it
      copied.countDown()
    }, main)
    copied.await(5, TimeUnit.SECONDS)
    if (result != PixelCopy.SUCCESS) return null
    return (row.getPixel(20, 0) and 255) to (row.getPixel(row.width - 3, 0) and 255)
  }

  private fun lags(layers: Int): List<Int> {
    level = 0
    running = 0
    val lags = mutableListOf<Int>()
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var activity: ComponentActivity
      scenario.onActivity {
        activity = it
        it.setContentView(ComposeView(it).apply { setContent { Screen(layers) } })
      }
      Thread.sleep(1500)
      instrumentation.runOnMainSync { running = 1 }
      while (level < 125) {
        look(activity)?.let { (behind, shown) -> if (behind in 10..125) lags += behind - 2 * shown }
        Thread.sleep(20)
      }
    }
    return lags
  }

  private fun measure(name: String): List<String> = (0..3).filter { it != 1 }.mapNotNull { layers ->
    val lags = lags(layers)
    val sorted = lags.sorted()
    Log.i(
      "PROBE",
      "LAG $name layers=$layers looks=${lags.size} median=${sorted.getOrNull(
        lags.size / 2,
      )} min=${sorted.firstOrNull()} max=${sorted.lastOrNull()} $lags",
    )
    if (lags.size < 5 || sorted.last() > 3 || sorted.first() < -2) "$layers layers: $lags" else null
  }

  @Test(timeout = 200_000)
  fun atMostTwoFrames() = assertEquals(emptyList<String>(), measure("all rules"))

  /** Only measured. */
  @Test(timeout = 200_000)
  fun withoutSkipping() {
    Rules.skipsUnplaced = false
    measure("without skipping")
  }
}
