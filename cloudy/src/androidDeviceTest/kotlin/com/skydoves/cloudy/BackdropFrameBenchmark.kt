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

import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Whole-frame cost of backdrop overlays over continuously moving content, from [FrameMetrics].
 *
 * [SkyCaptureBenchmark] times one capture in isolation; this drives real frames, so it also sees how
 * the cost scales with the number of overlays sharing a sky and what the blur pass itself costs.
 * It hosts the scene in a plain activity: a compose test rule would replace the frame clock with a
 * virtual one and stop the animation. Results go to logcat under [TAG]. Emulator numbers are only valid as a same-host comparison.
 */
internal class BackdropFrameBenchmark {

  private companion object {
    const val TAG = "BackdropFrameBench"
    const val WARMUP_FRAMES = 30
    const val MEASURED_FRAMES = 180
  }

  private var phase by mutableFloatStateOf(0f)

  @Composable
  private fun Scene(
    overlays: Int,
    progressive: CloudyProgressive,
    radius: Int = 20,
    onState: (CloudyState) -> Unit = {},
  ) {
    val sky = rememberSky()
    Box(Modifier.fillMaxSize().sky(sky)) {
      Canvas(Modifier.fillMaxSize()) {
        drawRect(Color(0xFF1B2A4A))
        val band = size.height / 24
        for (i in -1..24) {
          drawRect(
            color = if (i % 2 == 0) Color(0xFFE8A13A) else Color(0xFF3A7BE8),
            topLeft = Offset(0f, i * band + phase % (2 * band)),
            size = Size(size.width, band * 0.6f),
          )
          drawCircle(
            Color.White.copy(alpha = 0.4f),
            band,
            Offset(size.width * (i % 5) / 4, i * band),
          )
        }
      }
      repeat(overlays) { i ->
        Box(
          Modifier.offset(x = 16.dp, y = (24 + i * 150).dp).size(320.dp, 130.dp)
            .cloudy(
              sky = sky,
              radius = radius.pxToDp(),
              progressive = progressive,
              fallback = BlurFallback.CpuBlur,
              onStateChanged = onState,
            ),
        )
      }
    }
    if (animate) {
      LaunchedEffect(sky) {
        sky.invalidate(durationMillis = 60_000)
        while (true) withFrameNanos { phase += 7f }
      }
    }
  }

  private var animate by mutableStateOf(true)

  private fun measure(label: String, overlays: Int, progressive: CloudyProgressive) {
    val frames = Collections.synchronizedList(mutableListOf<FrameMetrics>())
    val done = CountDownLatch(WARMUP_FRAMES + MEASURED_FRAMES)
    val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
      frames += FrameMetrics(metrics)
      done.countDown()
    }
    val thread = HandlerThread("frame-metrics").apply { start() }
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        activity.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
        activity.setContentView(
          ComposeView(activity).apply { setContent { Scene(overlays, progressive) } },
        )
      }
      check(done.await(30, TimeUnit.SECONDS)) { "only ${frames.size} frames arrived" }
      scenario.onActivity { it.window.removeOnFrameMetricsAvailableListener(listener) }
    }
    thread.quitSafely()

    val measured = frames.toList().subList(WARMUP_FRAMES, WARMUP_FRAMES + MEASURED_FRAMES)
    fun stats(metric: Int): String {
      val ms = measured.map { it.getMetric(metric) / 1e6 }.sorted()
      return "p50=%.2f p90=%.2f".format(ms[ms.size / 2], ms[ms.size * 9 / 10])
    }
    Log.i(
      TAG,
      "RESULT $label total[${stats(FrameMetrics.TOTAL_DURATION)}] " +
        "draw[${stats(FrameMetrics.DRAW_DURATION)}] " +
        "render[${stats(FrameMetrics.COMMAND_ISSUE_DURATION)}]",
    )
  }

  @Test
  @SdkSuppress(minSdkVersion = 24)
  fun oneOverlay() = measure("overlays=1", 1, CloudyProgressive.None)

  @Test
  @SdkSuppress(minSdkVersion = 24)
  fun fourOverlays() = measure("overlays=4", 4, CloudyProgressive.None)

  @Test
  @SdkSuppress(minSdkVersion = 24)
  fun fourProgressiveOverlays() =
    measure("overlays=4,progressive", 4, CloudyProgressive.TopToBottom())

  /** Time from first composition to the first blurred frame: the pop-in seen on API < 31. */
  @Test
  fun firstBlurLatency() {
    animate = false
    val blurred = CountDownLatch(1)
    var start = 0L
    var first = 0L
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        start = SystemClock.uptimeMillis()
        activity.setContentView(
          ComposeView(activity).apply {
            setContent {
              Scene(1, CloudyProgressive.None) {
                if (it is CloudyState.Success && first == 0L) {
                  first = SystemClock.uptimeMillis()
                  blurred.countDown()
                }
              }
            }
          },
        )
      }
      check(blurred.await(10, TimeUnit.SECONDS)) { "no blur within 10 s" }
    }
    Log.i(TAG, "RESULT firstBlur ${first - start} ms")
  }
}
