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

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import android.view.PixelCopy
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.Joining
import org.junit.After
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private class ModeUniforms : ShaderUniforms() {
  val by by uniform(0f)
}

private fun shader(name: String, body: String) =
  MirageShader.imageFilter(name, ::ModeUniforms, agsl = "half4 main(float2 p) { $body }")

private val Plain = shader("plain", "return content.eval(clamp(p, float2(0.5), mirageResolution - 0.5));")

/** From opaque at the left to transparent at the right. */
private val Fade = shader(
  "fade",
  "half a = half(1.0 - p.x / mirageResolution.x); return half4(0.2 * a, 0.4 * a, 0.9 * a, a);",
)

private val Wave = shader(
  "wave",
  "return content.eval(clamp(p + float2(sin(p.y * 0.05 + by) * 8.0, 0.0), float2(0.5), mirageResolution - 0.5));",
)

private val Matrix = MirageShader.colorFilter(
  "same",
  ::ModeUniforms,
  agsl = "half4 kernel(float2 p, half4 src) { return src; }",
  colorMatrix = { androidx.compose.ui.graphics.ColorMatrix() },
)

/** Compares the ways in which a texture and its fallback come together. Only logs, under `Modes`. */
@SdkSuppress(minSdkVersion = 26)
internal class ModesTest {

  @After
  fun reset() {
    Joining.mode = Joining.ONE_DRAW
  }

  private fun onMain(block: () -> Unit) =
    InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  /** The top left 110 dp of a window with [panel] on white, after its texture is there. */
  private fun picture(mode: Int, panel: (Sky) -> Modifier): IntArray {
    onMain { Joining.mode = mode }
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var activity: ComponentActivity
      scenario.onActivity {
        activity = it
        it.setContentView(
          ComposeView(it).apply {
            setContent {
              val sky = rememberSky()
              Box(Modifier.fillMaxSize().sky(sky)) {
                Box(Modifier.fillMaxSize().background(Color.White))
                Box(Modifier.size(100.dp).then(panel(sky)))
              }
            }
          },
        )
      }
      Thread.sleep(2500)
      val side = (110 * activity.resources.displayMetrics.density).toInt()
      val top = IntArray(2).also { onMain { activity.findViewById<android.view.View>(android.R.id.content).getLocationInWindow(it) } }[1]
      val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
      val copied = CountDownLatch(1)
      PixelCopy.request(activity.window, Rect(0, top, side, top + side), bitmap, { copied.countDown() }, Handler(Looper.getMainLooper()))
      copied.await(10, TimeUnit.SECONDS)
      return IntArray(side * side).also { bitmap.getPixels(it, 0, side, 0, 0, side, side) }
    }
  }

  private fun red(color: Int) = android.graphics.Color.red(color)

  @Test
  fun edges() {
    val round = RoundedCornerShape(24.dp)
    val panels = mapOf<String, (Sky) -> Modifier>(
      "clip" to { Modifier.clip(round).cloudy(it, Plain) },
      "shape" to { Modifier.cloudy(it, Plain, shape = round) },
      "clip matrix" to { Modifier.clip(round).cloudy(it, Matrix) },
      "shape matrix" to { Modifier.cloudy(it, Matrix, shape = round) },
    )
    for ((name, panel) in panels) {
      val darkest = (0..2).map { mode -> picture(mode, panel).minOf(::red) }
      Log.i("Modes", "api${Build.VERSION.SDK_INT} edge $name darkest main/layer/one=$darkest")
    }
  }

  @Test
  fun colors() {
    val half = Color.Green.copy(alpha = 0.5f)
    val tint = Color.Red.copy(alpha = 0.3f)
    val panels = mapOf<String, (Sky) -> Modifier>(
      "opaque" to { Modifier.cloudy(it, Fade, fallback = Color.Green) },
      "half" to { Modifier.cloudy(it, Fade, fallback = half) },
      "half tint" to { Modifier.cloudy(it, Fade, tint, fallback = half) },
      "transparent tint" to { Modifier.cloudy(it, Fade, tint, fallback = Color.Transparent) },
      "matrix half tint" to { Modifier.cloudy(it, Matrix, tint, fallback = half) },
    )
    for ((name, panel) in panels) {
      val (main, layer, one) = (0..2).map { picture(it, panel) }
      fun difference(a: IntArray, b: IntArray) = a.indices.maxOf { i ->
        maxOf(
          abs(red(a[i]) - red(b[i])),
          abs(android.graphics.Color.green(a[i]) - android.graphics.Color.green(b[i])),
          abs(android.graphics.Color.blue(a[i]) - android.graphics.Color.blue(b[i])),
        )
      }
      Log.i("Modes", "api${Build.VERSION.SDK_INT} color $name max difference from main: layer=${difference(main, layer)} one=${difference(main, one)}")
    }
  }

  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun costFull() = cost("full", shaped = false)

  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun costSmall() = cost("small", shaped = false)

  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun costSmallShaped() = cost("small", shaped = true)

  private fun cost(place: String, shaped: Boolean) {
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
                val texture = Wave { by(by.floatValue) }
                val moving = if (shaped) Modifier.cloudy(sky, texture, shape = RoundedCornerShape(12.dp)) else Modifier.cloudy(sky, texture)
                if (place == "full") {
                  Box(Modifier.fillMaxSize().then(moving))
                } else {
                  Column { repeat(8) { Row { repeat(3) { Box(Modifier.size(100.dp, 60.dp).then(moving)) } } } }
                }
              }
            }
          },
        )
      }
      Thread.sleep(2000)
      val all = List(3) { mutableListOf<Long>() }
      val gpu = List(3) { mutableListOf<Long>() }
      val rounds = List(3) { mutableListOf<Double>() }
      repeat(10) { round ->
        val order = listOf(0, 1, 2).let { if (round % 2 == 0) it + it.reversed() else it.reversed() + it }
        val medians = List(3) { mutableListOf<Long>() }
        for (mode in order) {
          val times = Collections.synchronizedList(mutableListOf<Long>())
          val gpuTimes = Collections.synchronizedList(mutableListOf<Long>())
          onMain { Joining.mode = mode }
          move(by, 200)
          val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            times += metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            if (Build.VERSION.SDK_INT >= 31) gpuTimes += metrics.getMetric(FrameMetrics.GPU_DURATION)
          }
          onMain { window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper)) }
          move(by, 900)
          onMain { window.removeOnFrameMetricsAvailableListener(listener) }
          Thread.sleep(50)
          val copy = times.toList()
          all[mode] += copy
          gpu[mode] += gpuTimes.toList()
          if (copy.isNotEmpty()) medians[mode] += copy.sorted()[copy.size / 2]
        }
        for (mode in 0..2) rounds[mode] += (medians[mode].average() - medians[0].average()) / 1e6
      }
      fun List<Long>.at(q: Double) = if (isEmpty()) -1.0 else sorted()[(size * q).toInt()] / 1e6
      for (mode in 0..2) {
        Log.i(
          "Modes",
          "api${Build.VERSION.SDK_INT} cost $place shaped=$shaped ${listOf("main", "layer", "one")[mode]} frames=${all[mode].size} " +
            "p50=%.1f p90=%.1f gpu50=%.1f gpu90=%.1f ms, against main per round: %s".format(
              all[mode].at(0.5), all[mode].at(0.9), gpu[mode].at(0.5), gpu[mode].at(0.9),
              rounds[mode].sorted().joinToString(" ") { "%.1f".format(it) },
            ),
        )
      }
    }
    thread.quitSafely()
  }

  private fun move(by: androidx.compose.runtime.MutableFloatState, millis: Long) {
    val end = SystemClock.uptimeMillis() + millis
    while (SystemClock.uptimeMillis() < end) {
      onMain { by.floatValue += 0.05f }
      Thread.sleep(8)
    }
  }
}
