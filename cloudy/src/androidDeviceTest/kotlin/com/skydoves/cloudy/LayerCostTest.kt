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

import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.LayerCost
import org.junit.Test
import java.io.File
import java.util.Collections

/** Prints the frame times of a texture with and without the layer that joins it with its fallback. */
internal class LayerCostTest {

  private fun onMain(block: () -> Unit) =
    InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  @Test
  fun aFullScreen() = measure("full")

  @Test
  fun manySmallOnes() = measure("small")

  private fun measure(place: String) {
    val by = mutableFloatStateOf(0f)
    val thread = HandlerThread("metrics").apply { start() }
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var window: Window
      scenario.onActivity { activity ->
        window = activity.window
        activity.setContentView(
          ComposeView(activity).apply {
            setContent {
              val sky = rememberSky()
              Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().sky(sky).background(Color.Red))
                val moving = Modifier.cloudy(sky, Wave { by(by.floatValue) })
                if (place == "full") {
                  Box(Modifier.fillMaxSize().then(moving))
                } else {
                  Column {
                    repeat(8) { Row { repeat(3) { Box(Modifier.size(100.dp, 60.dp).then(moving)) } } }
                  }
                }
              }
            }
          },
        )
      }
      Thread.sleep(2000)
      val differences = mutableListOf<Double>()
      val all = mapOf(true to mutableListOf<Long>(), false to mutableListOf())
      val allGpu = mapOf(true to mutableListOf<Long>(), false to mutableListOf())
      // ABBA, so that a slow drift of the machine hits both the same.
      repeat(10) { round ->
        val medians = mutableMapOf(true to mutableListOf<Long>(), false to mutableListOf())
        for (layer in if (round % 2 == 0) listOf(false, true, true, false) else listOf(true, false, false, true)) {
          val times = Collections.synchronizedList(mutableListOf<Long>())
          val gpu = Collections.synchronizedList(mutableListOf<Long>())
          onMain { LayerCost.layer = layer }
          run(by, 200)
          val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            times += metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            if (Build.VERSION.SDK_INT >= 31) gpu += metrics.getMetric(FrameMetrics.GPU_DURATION)
          }
          onMain { window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper)) }
          run(by, 1000)
          onMain { window.removeOnFrameMetricsAvailableListener(listener) }
          Thread.sleep(50)
          val copy = times.toList()
          all.getValue(layer) += copy
          allGpu.getValue(layer) += gpu.toList()
          if (copy.isNotEmpty()) medians.getValue(layer) += copy.sorted()[copy.size / 2]
        }
        differences += (medians.getValue(true).average() - medians.getValue(false).average()) / 1e6
      }
      LayerCost.layer = true
      fun List<Long>.at(q: Double) = if (isEmpty()) -1.0 else sorted()[(size * q).toInt()] / 1e6
      val load = File("/proc/loadavg").runCatching { readText().trim() }.getOrDefault("?")
      for (layer in listOf(false, true)) {
        val t = all.getValue(layer)
        val g = allGpu.getValue(layer)
        Log.i(
          "LayerCost",
          "api${Build.VERSION.SDK_INT} $place layer=$layer frames=${t.size} " +
            "total p50=%.2f p90=%.2f gpu p50=%.2f p90=%.2f ms over16=%d load=%s".format(
              t.at(0.5), t.at(0.9), g.at(0.5), g.at(0.9), t.count { it > 16_700_000 }, load,
            ),
        )
      }
      Log.i(
        "LayerCost",
        "api${Build.VERSION.SDK_INT} $place difference of the medians per round, ms: " +
          differences.sorted().joinToString { "%.2f".format(it) },
      )
    }
    thread.quitSafely()
  }

  private fun run(by: androidx.compose.runtime.MutableFloatState, millis: Long) {
    val end = SystemClock.uptimeMillis() + millis
    while (SystemClock.uptimeMillis() < end) {
      onMain { by.floatValue += 0.05f }
      Thread.sleep(8)
    }
  }
}

private class WaveUniforms : ShaderUniforms() {
  val by by uniform(0f)
}

private val Wave = MirageShader.imageFilter(
  "wave",
  ::WaveUniforms,
  agsl = """
    half4 main(float2 p) {
      float2 from = p + float2(sin(p.y * 0.05 + by) * 8.0, 0.0);
      return content.eval(clamp(from, float2(0.5), mirageResolution - 0.5));
    }
  """,
)
