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

import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** A refresh of a sky reaches its glasses, wherever they are. */
@SdkSuppress(minSdkVersion = 28)
internal class RedrawInEveryPlaceTest {

  private enum class Place {
    Beside,
    Inside,
    OneLayer,
    TwoLayers,
    ThreeLayers,
    LazyItem,
    OtherSky,
    Popup,
    Dialog,
  }

  private enum class Glass { Overlay, Blur, Mirage }

  private val instrumentation = InstrumentationRegistry.getInstrumentation()

  /** Not a state, so only the refresh itself can redraw the glass. */
  @Volatile
  private var plain = Color.Black
  private var state by mutableStateOf(Color.Black)
  private var at = Offset.Unspecified
  private lateinit var sky: Sky
  private var lastPixel = 0

  private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

  @Before
  fun hideDialogs() {
    instrumentation.uiAutomation.executeShellCommand(
      "settings put global hide_error_dialogs 1",
    ).close()
  }

  @Composable
  private fun Card(glass: Glass, modifier: Modifier = Modifier) = Box(
    modifier.size(100.dp)
      .onGloballyPositioned {
        at =
          it.positionOnScreen() + Offset(it.size.width / 2f, it.size.height / 2f)
      }
      .then(
        when (glass) {
          // A thin color, so that the backdrop shows and the glass can still be told from it.
          Glass.Overlay -> Modifier.cloudy(
            sky = sky,
            radius = 12.dp,
            fallback = BlurFallback.ColorOverlay(Color.Black.copy(alpha = 0.1f)),
          )

          Glass.Blur -> Modifier.cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur)

          Glass.Mirage -> Modifier.mirage(sky = sky) {
            filter(TestShaders.Duotone) {
              shadow(Color.Black)
              highlight(Color.White)
              amount(1f)
            }
          }
        },
      ),
  )

  @Composable
  private fun Screen(place: Place, glass: Glass) {
    sky = remember { Sky() }
    val layer = Modifier.graphicsLayer()
    Box(Modifier.fillMaxSize().background(Color.Gray)) {
      Box(Modifier.fillMaxSize().sky(sky)) {
        Canvas(Modifier.fillMaxSize()) { drawRect(if (state == Color.White) state else plain) }
        when (place) {
          Place.Inside -> Card(glass, Modifier.align(Alignment.Center))

          Place.OneLayer -> Card(glass, Modifier.align(Alignment.Center).then(layer))

          Place.TwoLayers -> Box(Modifier.align(Alignment.Center).then(layer)) {
            Card(glass, layer)
          }

          Place.ThreeLayers -> Box(Modifier.align(Alignment.Center).then(layer)) {
            Box(layer) { Card(glass, layer) }
          }

          Place.LazyItem -> LazyColumn(Modifier.align(Alignment.Center)) {
            items(2) {
              if (it ==
                0
              ) {
                Card(glass)
              }
            }
          }

          else -> Unit
        }
      }
      when (place) {
        Place.Beside -> Card(glass, Modifier.align(Alignment.Center))

        Place.OtherSky -> Box(
          Modifier.align(Alignment.Center).sky(
            remember {
              Sky()
            },
          ),
        ) { Card(glass) }

        Place.Popup -> Popup(Alignment.Center) { Card(glass) }

        Place.Dialog -> Dialog({}) { Card(glass) }

        else -> Unit
      }
    }
  }

  private fun brightness(): Int {
    val picture = instrumentation.uiAutomation.takeScreenshot() ?: return -1
    return android.graphics.Color.green(picture.getPixel(at.x.toInt(), at.y.toInt()))
  }

  /** Whether the glass gets to this brightness. The last look starts after the time is over. */
  private fun shows(white: Boolean): Boolean {
    val end = System.nanoTime() + 5_000_000_000
    while (true) {
      val last = System.nanoTime() > end
      Thread.sleep(150)
      val now = brightness()
      lastPixel = now
      if (if (white) now > 200 else now in 0..55) return true
      if (last) return false
    }
  }

  private fun check(place: Place, glass: Glass): String? {
    var problem: String? = null
    plain = Color.Black
    onMain { state = Color.Black }
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var activity: ComponentActivity
      val frames = AtomicInteger()
      val listener = Window.OnFrameMetricsAvailableListener { _, _: FrameMetrics, _ ->
        frames.incrementAndGet()
      }
      scenario.onActivity {
        activity = it
        it.setContentView(ComposeView(it).apply { setContent { Screen(place, glass) } })
      }
      Thread.sleep(1000)
      if (!shows(white = false)) problem = "not black at first"
      for (white in listOf(true, false, true)) {
        plain = if (white) Color.White else Color.Black
        onMain { sky.invalidate() }
        if (problem == null &&
          !shows(white)
        ) {
          problem = "invalidate() did not show white=$white but $lastPixel"
        }
      }
      plain = Color.Black
      onMain { sky.invalidate() }
      shows(white = false)
      onMain { state = Color.White }
      if (problem == null && !shows(white = true)) problem = "a changed state did not show"
      Thread.sleep(1500)
      scenario.onActivity {
        it.window.addOnFrameMetricsAvailableListener(listener, android.os.Handler(it.mainLooper))
      }
      Thread.sleep(1500)
      if (problem == null && frames.get() > 0) problem = "${frames.get()} frames of a still screen"
    }
    return problem
  }

  private fun checkAll(glass: Glass) {
    val problems = Place.entries.mapNotNull { place -> check(place, glass)?.let { "$place: $it" } }
    Log.i("PROBE", "PLACES $glass of ${Place.entries.size}: ${problems.ifEmpty { "all fine" }}")
    assertEquals(glass.name, emptyList<String>(), problems)
  }

  @Test(timeout = 600_000)
  fun overlay() = checkAll(Glass.Overlay)

  @Test(timeout = 600_000)
  fun blur() = checkAll(Glass.Blur)

  @Test(timeout = 600_000)
  fun mirage() = checkAll(Glass.Mirage)
}
