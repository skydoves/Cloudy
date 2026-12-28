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

import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.util.Collections

/** What following the backdrop costs. Uses the public API only, so that older versions run the same file. */
internal class FollowCostProbe {
  private enum class Scene { Still, OtherState, BackdropMoves, BackdropMovesSometimes, GlassList, ContentStill, ContentMoves }

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private var beside by mutableIntStateOf(0)
  private var moved by mutableIntStateOf(0)
  private var draws = 0
  private var list = LazyListState()

  /** Forty cards with a text and a shape, each in a layer, like the items of a list. */
  @Composable
  private fun Cards() = Row(Modifier.fillMaxSize().background(Color.DarkGray)) {
    repeat(4) { column ->
      Column(Modifier.weight(1f)) {
        repeat(10) { row ->
          Box(Modifier.graphicsLayer {}.padding(4.dp).size(80.dp, 50.dp)) {
            Canvas(Modifier.fillMaxSize()) {
              draws++
              val step = if (row == 5) moved else 0
              drawRect(Color(0xFF3A7BE8))
              drawCircle(Color.White, 12f, Offset((step * 7 % 200).toFloat(), 40f))
            }
            BasicText("Card $column $row")
          }
        }
      }
    }
  }

  @Composable
  private fun Screen(scene: Scene) = Box(Modifier.fillMaxSize().background(Color.White)) {
    if (scene == Scene.ContentStill || scene == Scene.ContentMoves) {
      Box(Modifier.fillMaxSize().cloudy(radius = 12.dp)) { Cards() }
    } else if (scene == Scene.GlassList) {
      val sky = rememberSky()
      Box(Modifier.fillMaxSize().sky(sky)) {
        Canvas(Modifier.fillMaxSize().graphicsLayer {}) {
          draws++
          drawRect(Color.DarkGray)
          drawCircle(Color.White, 60f, Offset((moved * 7 % 600).toFloat(), 400f))
        }
        LazyColumn(Modifier.fillMaxSize(), list) {
          items(200) {
            Box(Modifier.fillMaxWidth().height(60.dp).cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.ColorOverlay(Color.Gray.copy(alpha = 0.5f))))
          }
        }
      }
    } else {
      val sky = rememberSky()
      Box(Modifier.fillMaxSize().sky(sky)) {
        Cards()
        repeat(3) {
          // Below a layer in its own sky, where the glass of every version of Android shows captures.
          Box(
            Modifier.align(Alignment.Center).offset(y = (it * 130 - 130).dp).graphicsLayer {}
              .size(240.dp, 110.dp)
              .cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur),
          )
        }
      }
    }
    Canvas(Modifier.size(12.dp)) { drawRect(if (beside % 2 == 0) Color.Red else Color.Green) }
  }

  @Test(timeout = 180_000)
  fun cost() {
    val version = InstrumentationRegistry.getArguments().getString("version") ?: "?"
    if (version == "noskip") {
      val rules = Class.forName("com.skydoves.cloudy.internal.Rules")
      rules.getMethod("setSkipsUnplaced", Boolean::class.java).invoke(rules.getField("INSTANCE").get(null), false)
    }
    val thread = HandlerThread("frame-metrics").apply { start() }
    for (scene in Scene.entries) {
      list = LazyListState()
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        val frames = Collections.synchronizedList(mutableListOf<FrameMetrics>())
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ -> frames += FrameMetrics(metrics) }
        scenario.onActivity {
          it.setContentView(ComposeView(it).apply { setContent { Screen(scene) } })
          it.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
        }
        val sometimes = scene == Scene.BackdropMovesSometimes
        fun drive(steps: Int) = repeat(steps) {
          instrumentation.runOnMainSync {
            if (scene == Scene.OtherState || scene == Scene.ContentStill) beside++
            if (scene != Scene.Still && scene != Scene.OtherState && scene != Scene.ContentStill) moved++
          }
          Thread.sleep(if (sometimes) 200 else 24)
        }
        Thread.sleep(1500)
        if (scene == Scene.GlassList) {
          // Makes items in advance, which are not placed.
          repeat(12) {
            instrumentation.runOnMainSync { list.dispatchRawDelta(60f) }
            Thread.sleep(33)
          }
        }
        drive(if (sometimes) 3 else 30)
        val steps = if (sometimes) 30 else STEPS
        if (scene == Scene.Still) Thread.sleep(1500)
        frames.clear()
        var cpu = 0L
        var runs = 0
        instrumentation.runOnMainSync {
          cpu = Debug.threadCpuTimeNanos()
          runs = draws
        }
        drive(steps)
        Thread.sleep(100)
        instrumentation.runOnMainSync {
          cpu = Debug.threadCpuTimeNanos() - cpu
          runs = draws - runs
        }
        val seen = frames.toList()
        fun median(metric: Int) =
          seen.map { it.getMetric(metric) / 1e6 }.sorted().getOrElse(seen.size / 2) { 0.0 }
        Log.i(
          "PROBE",
          "COST $version $scene frames=${seen.size} cpuMsPerStep=%.3f draw=%.2f total=%.2f runsPerStep=%.1f".format(
            cpu / 1e6 / steps,
            median(FrameMetrics.DRAW_DURATION),
            median(FrameMetrics.TOTAL_DURATION),
            runs.toDouble() / steps,
          ),
        )
      }
    }
    thread.quitSafely()
  }

  private companion object {
    const val STEPS = 150
  }
}
