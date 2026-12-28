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
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test

/** Only the size of the backdrop changes, and with it what it draws. The glasses stay where they are. */
@SdkSuppress(minSdkVersion = 26) // The window is copied.
internal class BackdropResizeTest {

  private var tall by mutableStateOf(true)

  @Composable
  private fun Screen(followsContent: Boolean, layered: Boolean) {
    val sky = rememberSky(followsContent = followsContent)
    Box(Modifier.fillMaxWidth().height(if (tall) 400.dp else 300.dp).sky(sky)) {
      Canvas(Modifier.fillMaxSize()) {
        drawRect(if (size.height > 350.dp.toPx()) Color.Black else Color.White)
      }
      val layer = if (layered) Modifier.graphicsLayer() else Modifier
      Box(
        layer.size(100.dp).cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur),
      )
      Box(
        Modifier.offset(x = 120.dp).then(layer).size(100.dp).mirage(sky = sky) {
          filter(MirageShaders.Duotone) {
            shadow(Color.Black)
            highlight(Color.White)
            amount(1f)
          }
        },
      )
    }
  }

  private fun resizes(followsContent: Boolean, layered: Boolean) {
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var activity: ComponentActivity
      scenario.onActivity {
        activity = it
        it.setContentView(
          ComposeView(it).apply {
            // The outermost layout always fills the window.
            setContent { Box(Modifier.fillMaxSize()) { Screen(followsContent, layered) } }
          },
        )
      }
      val name = "followsContent=$followsContent layered=$layered"
      assertGlassesShow("$name at first", activity)
      repeat(2) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { tall = !tall }
        assertGlassesShow("$name after a resize", activity)
      }
    }
  }

  /** The backdrop between the glasses, and both glasses. */
  private fun assertGlassesShow(name: String, activity: ComponentActivity) {
    val start = SystemClock.uptimeMillis()
    val samples = mutableListOf<String>()
    var shown: Boolean
    var at: Long
    do {
      Thread.sleep(500)
      // Copying the window can take seconds on a busy device, so the last copy has to start late enough.
      at = SystemClock.uptimeMillis() - start
      val colors = listOf(110, 50, 170).map { brightness(activity, it) }
      samples += "$at ms: $colors"
      shown = colors.all { if (tall) it < 55 else it > 200 }
    } while (!shown && at < 4000)
    assertTrue("$name: the backdrop is ${if (tall) "black" else "white"}: $samples", shown)
  }

  /** How bright the window is at [x] dp from the left, in the middle of the glasses. */
  private fun brightness(activity: ComponentActivity, x: Int): Int {
    val density = activity.resources.displayMetrics.density
    val place = IntArray(2)
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      activity.findViewById<android.view.View>(android.R.id.content).getLocationInWindow(place)
    }
    val left = place[0] + (x * density).toInt()
    val top = place[1] + (50 * density).toInt()
    val pixel = activity.window.copyPixels(Rect(left, top, left + 1, top + 1)).getPixel(0, 0)
    return android.graphics.Color.green(pixel)
  }

  @Test
  fun off() = resizes(followsContent = false, layered = false)

  @Test
  fun offInALayer() = resizes(followsContent = false, layered = true)

  @Test
  fun on() = resizes(followsContent = true, layered = false)

  @Test
  fun onInALayer() = resizes(followsContent = true, layered = true)
}
