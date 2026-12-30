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

import android.util.Log
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs

/** Blurred content shows its last state, whichever part of it changed, and then draws nothing. */
internal class BlurredContentTest {
  private enum class Part { NoLayer, InALayer, AlphaOfALayer, LazyItem, Glass, BlurredContent }

  private enum class Around { NoSky, Sky, SkyThatShowsTheKind, SkyThatShowsTheState }

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private var level by mutableIntStateOf(0)
  private var state by mutableStateOf<CloudyState>(CloudyState.Idle)
  private var frames = 0
  private var draws = 0
  private var captures = 0

  private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

  @Composable
  private fun Shade(modifier: Modifier) = Canvas(modifier) {
    draws++
    drawRect(Color(level, level, level))
  }

  @Composable
  private fun Changing(part: Part) {
    val full = Modifier.fillMaxSize()
    when (part) {
      Part.NoLayer -> Shade(full)

      Part.InALayer -> Box(full.graphicsLayer()) { Shade(full.graphicsLayer()) }

      Part.AlphaOfALayer -> Box(full.background(Color.Black)) {
        Box(full.graphicsLayer { alpha = level / 255f }.background(Color.White))
      }

      Part.LazyItem -> LazyColumn(full) {
        items(3) { Shade(Modifier.fillMaxWidth().height(300.dp)) }
      }

      Part.Glass -> {
        val sky = rememberSky()
        Box(full) {
          Shade(full.graphicsLayer().sky(sky))
          Box(full.cloudy(sky = sky, radius = 8.dp, fallback = BlurFallback.CpuBlur))
        }
      }

      Part.BlurredContent -> Box(full.cloudy(radius = 6.dp)) { Shade(full.graphicsLayer()) }
    }
  }

  @Composable
  private fun Screen(part: Part, around: Around) =
    Box(Modifier.fillMaxSize().background(Color.Blue)) {
      val sky = remember { Sky() }
      val hasSky = around != Around.NoSky
      Box(Modifier.fillMaxSize().then(if (hasSky) Modifier.sky(sky) else Modifier)) {
        Box(
          Modifier.align(Alignment.Center).size(200.dp).cloudy(radius = 8.dp) {
            if (it is CloudyState.Success.Captured) captures++
            state = it
          },
        ) { Changing(part) }
        Canvas(Modifier.size(20.dp)) {
          when (around) {
            Around.SkyThatShowsTheKind -> drawRect(
              if (state is CloudyState.Loading) Color.Red else Color.Green,
            )

            Around.SkyThatShowsTheState -> drawRect(Color(state.hashCode() or (0xFF shl 24)))

            else -> Unit
          }
        }
      }
      if (hasSky) {
        Box(
          Modifier.align(Alignment.Center).offset(y = 160.dp).size(100.dp)
            .cloudy(sky = sky, radius = 8.dp, fallback = BlurFallback.CpuBlur),
        )
      }
    }

  private fun shown(): Int {
    repeat(20) {
      instrumentation.uiAutomation.takeScreenshot()?.let { shot ->
        return (shot.getPixel(shot.width / 2, shot.height / 2) and 255).also { shot.recycle() }
      }
      Thread.sleep(100)
    }
    error("no screenshot")
  }

  /** Waits for the level. The last look starts after the time is over. */
  private fun waitFor(wanted: Int): Int {
    val end = System.nanoTime() + 5_000_000_000
    while (true) {
      val last = System.nanoTime() > end
      val now = shown()
      if (abs(now - wanted) <= 4 || last) return now
      Thread.sleep(100)
    }
  }

  private fun check(around: Around) {
    instrumentation.uiAutomation.executeShellCommand(
      "settings put global hide_error_dialogs 1",
    ).close()
    val problems = mutableListOf<String>()
    for (part in Part.entries) {
      onMain {
        level = 40
        state = CloudyState.Idle
      }
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        scenario.onActivity {
          it.setContentView(ComposeView(it).apply { setContent { Screen(part, around) } })
          it.window.decorView.viewTreeObserver
            .addOnDrawListener(ViewTreeObserver.OnDrawListener { frames++ })
        }
        fun look(step: String) {
          val now = waitFor(level)
          Thread.sleep(1500)
          val before = IntArray(3)
          onMain {
            before[0] = frames
            before[1] = draws
            before[2] = captures
          }
          Thread.sleep(4000)
          var line = ""
          var still = true
          onMain {
            still = frames == before[0]
            line =
              "frames=${frames - before[0]} draws=${draws - before[1]} captures=${captures - before[2]}"
          }
          Log.i("PROBE", "CONTENT $around $part $step wanted=$level shown=$now $line")
          if (abs(now - level) > 4) problems += "$part $step: $now instead of $level"
          if (!still) problems += "$part $step: $line"
        }
        look("first")
        onMain { level = 220 }
        look("one change")
        repeat(8) {
          onMain { level -= 20 }
          Thread.sleep(16)
        }
        look("animation")
      }
    }
    assertEquals(around.name, emptyList<String>(), problems)
  }

  @Test(timeout = 700_000)
  fun withoutASky() = check(Around.NoSky)

  @Test(timeout = 700_000)
  fun inASky() = check(Around.Sky)

  @Test(timeout = 700_000)
  fun inASkyThatShowsTheKindOfState() = check(Around.SkyThatShowsTheKind)

  /** Not promised to rest, see the documentation of the states. Only measured. */
  @Test(timeout = 700_000)
  fun inASkyThatShowsTheState() = check(Around.SkyThatShowsTheState)
}
