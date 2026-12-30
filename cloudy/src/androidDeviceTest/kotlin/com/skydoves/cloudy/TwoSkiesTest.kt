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

import android.graphics.Rect
import android.graphics.RuntimeShader
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Nobody can tell whether a backdrop with a [RuntimeShader] changed, so a sky refreshes its captures a few more
 * times after a motion. Two skies must not take those refreshes of each other for new motions.
 */
@SdkSuppress(minSdkVersion = 33) // RuntimeShader
@RequiresApi(33)
internal class TwoSkiesTest {

  private var white by mutableStateOf(false)
  private val skies = mutableListOf<Sky>()

  @Volatile
  private var drawRuns = 0

  @Composable
  private fun Shaded() {
    val shader = remember {
      RuntimeShader("uniform float r; half4 main(float2 p) { return half4(r, r, r, 1); }")
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
      drawRuns++
      shader.setFloatUniform("r", if (white) 1f else 0f)
      drawRect(ShaderBrush(shader))
    }
  }

  @Composable
  private fun Glass(sky: Sky, modifier: Modifier) = Box(
    modifier.size(80.dp).mirage(sky = sky) {
      filter(TestShaders.Duotone) {
        shadow(Color.Black)
        highlight(Color.White)
        amount(1f)
      }
    },
  )

  @Composable
  private fun sky() = rememberSky().also { if (it !in skies) skies += it }

  @Composable
  private fun SideBySide() = Column(Modifier.fillMaxSize()) {
    repeat(2) {
      val sky = sky()
      Box(Modifier.weight(1f).fillMaxWidth().sky(sky)) {
        Shaded()
        Glass(sky, Modifier.align(Alignment.Center))
      }
    }
  }

  /** The outer glass also shows the inner one. */
  @Composable
  private fun Nested() {
    val outer = sky()
    val inner = sky()
    Box(Modifier.fillMaxSize().sky(outer)) {
      Box(Modifier.fillMaxSize().sky(inner)) {
        Shaded()
        Glass(inner, Modifier.align(Alignment.Center))
      }
      Glass(outer, Modifier.align(Alignment.Center))
    }
  }

  /** Each sky with a glass that does not lie in it. */
  @Composable
  private fun BothAroundOneBackdrop() {
    val outer = sky()
    val inner = sky()
    Box(Modifier.fillMaxSize()) {
      Box(Modifier.fillMaxSize().sky(outer).sky(inner)) { Shaded() }
      Glass(outer, Modifier.align(Alignment.TopCenter))
      Glass(inner, Modifier.align(Alignment.BottomCenter))
    }
  }

  private fun standsStill(name: String, glasses: List<Float>, content: @Composable () -> Unit) =
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var activity: ComponentActivity
      scenario.onActivity {
        activity = it
        it.setContentView(ComposeView(it).apply { setContent { Box { content() } } })
      }
      Thread.sleep(1000)
      repeat(3) { round ->
        InstrumentationRegistry.getInstrumentation().runOnMainSync { white = !white }
        assertGlassesShow("$name round $round", activity, glasses)
        var refreshes: List<Long> = emptyList()
        var runs = 0
        // The last refreshes may take a while on a busy device. A loop never ends.
        for (attempt in 1..5) {
          val before = skies.map { it.contentVersion }
          val runsBefore = drawRuns
          Thread.sleep(2000)
          refreshes = skies.map { it.contentVersion }.zip(before) { now, then -> now - then }
          runs = drawRuns - runsBefore
          println("TWO $name round $round attempt $attempt refreshes=$refreshes runs=$runs")
          if (runs == 0 && refreshes.all { it == 0L }) break
        }
        assertEquals("$name: refreshes of a still screen", skies.map { 0L }, refreshes)
        assertEquals("$name: draw runs of a still screen", 0, runs)
      }
    }

  private fun assertGlassesShow(name: String, activity: ComponentActivity, places: List<Float>) {
    val start = SystemClock.uptimeMillis()
    val samples = mutableListOf<String>()
    var shown: Boolean
    var at: Long
    do {
      Thread.sleep(500)
      // Copying the window can take seconds on a busy device, so the last copy has to start late enough.
      at = SystemClock.uptimeMillis() - start
      val colors = places.map { brightness(activity, it) }
      samples += "$at ms: $colors"
      shown = colors.all { if (white) it > 200 else it < 55 }
    } while (!shown && at < 4000)
    assertTrue("$name: the backdrop is ${if (white) "white" else "black"}: $samples", shown)
  }

  /** How bright the middle of the window is at [y], a part of the height of the content. */
  private fun brightness(activity: ComponentActivity, y: Float): Int {
    val content = activity.findViewById<android.view.View>(android.R.id.content)
    val place = IntArray(2)
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      content.getLocationInWindow(place)
    }
    val left = place[0] + content.width / 2
    val top = place[1] + (content.height * y).toInt()
    val pixel = activity.window.copyPixels(Rect(left, top, left + 1, top + 1)).getPixel(0, 0)
    return android.graphics.Color.green(pixel)
  }

  private fun android.view.Window.copyPixels(part: Rect): android.graphics.Bitmap {
    val picture = android.graphics.Bitmap.createBitmap(
      part.width(),
      part.height(),
      android.graphics.Bitmap.Config.ARGB_8888,
    )
    repeat(20) {
      val done = java.util.concurrent.CountDownLatch(1)
      var code = -1
      android.view.PixelCopy.request(this, part, picture, {
        code = it
        done.countDown()
      }, android.os.Handler(android.os.Looper.getMainLooper()))
      done.await(10, java.util.concurrent.TimeUnit.SECONDS)
      if (code == android.view.PixelCopy.SUCCESS) return picture
      Thread.sleep(200)
    }
    error("no copy of the window")
  }

  @Test
  fun sideBySide() = standsStill("side by side", listOf(0.25f, 0.75f)) { SideBySide() }

  @Test
  fun nested() = standsStill("nested", listOf(0.5f)) { Nested() }

  @Test
  fun aroundOneBackdrop() =
    standsStill("around one backdrop", listOf(0.03f, 0.97f)) { BothAroundOneBackdrop() }
}
