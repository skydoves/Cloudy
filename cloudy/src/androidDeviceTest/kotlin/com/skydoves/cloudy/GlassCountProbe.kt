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
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.PixelCopy
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.CaptureProbe
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Temporary, for a measurement in CI. */
internal class GlassCountProbe {
  private val tick = mutableIntStateOf(0)
  private var shown by mutableStateOf(true)
  private var backdropRuns = 0
  private var withView by mutableStateOf(false)
  private val frames = java.util.concurrent.atomic.AtomicInteger()
  private val copier = Handler(HandlerThread("copier").apply { start() }.looper)

  private fun onMain(block: () -> Unit) =
    InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  @Composable
  private fun TwoLayers() {
    val sky = remember { Sky() }
    if (!shown) return
    Box(Modifier.fillMaxSize().background(Color.Black).sky(sky)) {
      Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        backdropRuns++
        drawRect(if (tick.intValue % 2 == 0) Color.Black else Color.White)
      }
      if (withView) AndroidView(::View, Modifier.size(20.dp))
      Box(Modifier.align(Alignment.Center).graphicsLayer()) {
        Box(
          Modifier.graphicsLayer().size(120.dp)
            .cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur),
        ) { Canvas(Modifier.fillMaxSize()) { drawRect(Color.Red) } }
      }
    }
  }

  private fun copy(activity: ComponentActivity): Pair<Int, Int> {
    val picture = Bitmap.createBitmap(108, 240, Bitmap.Config.ARGB_8888)
    val done = CountDownLatch(1)
    var code = -1
    PixelCopy.request(activity.window, picture, {
      code = it
      done.countDown()
    }, copier)
    done.await(5, TimeUnit.SECONDS)
    return code to picture.getPixel(54, 120)
  }

  @Test
  fun count() {
    val version = InstrumentationRegistry.getArguments().getString("version") ?: "?"
    val names = listOf(version)
    val end = SystemClock.uptimeMillis() + 150_000
    val wrong = IntArray(4)
    val badRounds = IntArray(4)
    val rounds = IntArray(4)
    val captures = IntArray(4)
    val runs = IntArray(4)
    val nanos = LongArray(4)
    var compared = 0L
    var cpu = 0L
    val drawn = IntArray(4)
    for (launch in 0 until 6) {
      for (way in names.indices) {
        if (SystemClock.uptimeMillis() > end) break
        CaptureProbe.mode = if (version == "hiding") 0 else 1
        CaptureProbe.compareNanos = 0
        CaptureProbe.captures = 0
        CaptureProbe.nanos = 0
        backdropRuns = 0
        frames.set(0)
        tick.intValue = 0
        shown = true
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
          lateinit var activity: ComponentActivity
          scenario.onActivity {
            activity = it
            it.window.addOnFrameMetricsAvailableListener({ _, _, _ -> frames.incrementAndGet() }, copier)
            it.setContentView(ComposeView(it).apply { setContent { TwoLayers() } })
          }
          Thread.sleep(800)
          onMain { cpu -= android.os.Debug.threadCpuTimeNanos() }
          repeat(6) { round ->
            repeat(1 + round) {
              onMain { tick.intValue++ }
              Thread.sleep(17)
            }
            rounds[way]++
            var bad = 0
            repeat(6) {
              val (code, color) = copy(activity)
              if (code == PixelCopy.SUCCESS && color != android.graphics.Color.RED) bad++
              Thread.sleep(40)
            }
            wrong[way] += bad
            if (bad > 0) {
              badRounds[way]++
              Log.i("GLASS", "WRONG ${names[way]} launch=$launch round=$round copies=$bad")
            }
          }
          onMain { cpu += android.os.Debug.threadCpuTimeNanos() }
          // A screen that keeps drawing does not close.
          onMain { shown = false }
          Thread.sleep(100)
        }
        captures[way] += CaptureProbe.captures
        drawn[way] += frames.get()
        nanos[way] += CaptureProbe.nanos
        compared += CaptureProbe.compareNanos
        runs[way] += backdropRuns
      }
    }
    for (way in names.indices) {
      Log.i(
        "GLASS",
        "SUM ${names[way]} missing in ${badRounds[way]} of ${rounds[way]} rounds, copies=${wrong[way]}, " +
          "captures=${captures[way]}, frames=${drawn[way]}, backdrop runs=${runs[way]}, " +
          "capture ms=${nanos[way] / 1_000_000}, compare ms=${compared / 1_000_000}, cpu ms=${cpu / 1_000_000}",
      )
    }
  }
}
