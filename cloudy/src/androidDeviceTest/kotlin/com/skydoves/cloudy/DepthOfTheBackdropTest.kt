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
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

/** The glass shows the last step of a backdrop that changes inside any number of layers. */
internal class DepthOfTheBackdropTest {
  private enum class Depth { NoLayer, OneLayer, TwoLayers, ThreeLayers, ScrollItem, LazyItem }

  private enum class Glass { Blur, Mirage }

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private var level by mutableIntStateOf(0)

  @Composable
  private fun Shade(modifier: Modifier) = Canvas(modifier) { drawRect(Color(level, level, level)) }

  @Composable
  private fun Backdrop(depth: Depth) {
    val full = Modifier.fillMaxSize()
    val layer = full.graphicsLayer()
    val item = Modifier.fillMaxWidth().height(2000.dp).graphicsLayer()
    when (depth) {
      Depth.NoLayer -> Shade(full)
      Depth.OneLayer -> Shade(layer)
      Depth.TwoLayers -> Box(layer) { Shade(layer) }
      Depth.ThreeLayers -> Box(layer) { Box(layer) { Shade(layer) } }
      Depth.ScrollItem -> Column(full.verticalScroll(rememberScrollState())) { Shade(item) }
      Depth.LazyItem -> LazyColumn(full) { items(2) { Shade(item) } }
    }
  }

  private fun color(): Int {
    repeat(20) {
      instrumentation.uiAutomation.takeScreenshot()?.let { shot ->
        return shot.getPixel(shot.width / 2, shot.height / 2).also { shot.recycle() }
      }
      Thread.sleep(100)
    }
    error("no screenshot")
  }

  private fun settled(): Int {
    var last = color()
    var same = 0
    repeat(60) {
      Thread.sleep(60)
      val now = color()
      same = if (now == last) same + 1 else 0
      last = now
      if (same >= 4) return last
    }
    error("never settled")
  }

  private fun distance(a: Int, b: Int) =
    listOf(0, 8, 16).maxOf { abs((a shr it and 255) - (b shr it and 255)) }

  private fun check(glass: Glass, fromAnotherThread: Boolean) {
    instrumentation.uiAutomation.executeShellCommand(
      "settings put global hide_error_dialogs 1",
    ).close()
    val missed = mutableListOf<String>()
    for (depth in Depth.entries) {
      val sky = Sky()
      level = 0
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        scenario.onActivity {
          it.setContentView(
            ComposeView(it).apply {
              setContent {
                Box(Modifier.fillMaxSize()) {
                  Box(Modifier.fillMaxSize().sky(sky)) { Backdrop(depth) }
                  val card = Modifier.align(Alignment.Center).size(120.dp)
                  Box(
                    when (glass) {
                      Glass.Blur -> card.cloudy(
                        sky = sky,
                        radius = 12.dp,
                        fallback = BlurFallback.CpuBlur,
                      )

                      Glass.Mirage -> card.marked(sky)
                    },
                  )
                }
              }
            },
          )
        }
        settled()
        var lost = 0
        var worst = 0
        repeat(TIMES) { round ->
          for (step in 1..10) {
            val next = if (round % 2 == 0) 60 + step * 15 else 210 - step * 15
            if (fromAnotherThread) level = next else instrumentation.runOnMainSync { level = next }
            Thread.sleep(16)
          }
          val followed = settled()
          instrumentation.runOnMainSync { sky.invalidate() }
          Thread.sleep(250)
          val off = distance(followed, settled())
          worst = maxOf(worst, off)
          if (off > 3) lost++
        }
        Log.i(
          "PROBE",
          "DEPTH $glass $depth otherThread=$fromAnotherThread lost=$lost of $TIMES worst=$worst",
        )
        if (lost > 0) missed += "$depth: $lost, worst $worst"
      }
    }
    assertEquals("$glass misses the last step", emptyList<String>(), missed)
  }

  @Test(timeout = 900_000)
  fun blur() = check(Glass.Blur, fromAnotherThread = false)

  @Test(timeout = 900_000)
  fun mirage() = check(Glass.Mirage, fromAnotherThread = false)

  @Test(timeout = 900_000)
  fun blurFromAnotherThread() = check(Glass.Blur, fromAnotherThread = true)

  @Test(timeout = 900_000)
  fun mirageFromAnotherThread() = check(Glass.Mirage, fromAnotherThread = true)

  private companion object {
    const val TIMES = 12
  }
}
