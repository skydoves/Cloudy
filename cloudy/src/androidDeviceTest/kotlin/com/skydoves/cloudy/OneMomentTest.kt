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
import android.os.Looper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.concurrent.thread
import kotlin.math.abs

/** Another thread writes a state right while the sky is recorded, compared and captured. */
internal class OneMomentTest {
  /** After which run of the draw block the other thread writes. */
  private enum class When { Recorded, Compared }

  /** What it writes: a new value that stays, or one that is taken back once the frame is over. */
  private enum class Write { Stays, IsTakenBack }

  private enum class Glass { Blur, Mirage, BlurredContent }

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val main = Handler(Looper.getMainLooper())
  private var level by mutableIntStateOf(0)
  private var armed: When? = null
  private var write = Write.Stays
  private var fired = 0

  private fun onOtherThread(value: Int) = thread { level = value }.join()

  /** Called by the draw block once it has read [level]. */
  private fun drawn(hardware: Boolean) {
    if (armed != (if (hardware) When.Recorded else When.Compared)) return
    armed = null
    fired++
    val before = level
    onOtherThread(OTHER)
    if (write == Write.IsTakenBack) main.postAtFrontOfQueue { onOtherThread(before) }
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

  private fun lost(layer: Boolean, glass: Glass, at: When): String {
    val sky = Sky()
    level = 60
    fired = 0
    var lost = 0
    var worst = 0
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity {
        it.setContentView(
          ComposeView(it).apply {
            setContent {
              Box(Modifier.fillMaxSize()) {
                val full = Modifier.fillMaxSize()
                val content = glass == Glass.BlurredContent
                Box(
                  full.sky(sky).then(if (content) Modifier.cloudy(radius = 12.dp) else Modifier),
                ) {
                  Canvas(if (layer) full.graphicsLayer() else full) {
                    val gray = level
                    drawn(drawContext.canvas.nativeCanvas.isHardwareAccelerated)
                    drawRect(Color(gray, gray, gray))
                  }
                }
                val card = Modifier.align(Alignment.Center).size(120.dp)
                when (glass) {
                  Glass.Mirage -> Box(card.marked(sky))

                  Glass.Blur -> Box(
                    card.cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur),
                  )

                  Glass.BlurredContent -> Unit
                }
              }
            }
          },
        )
      }
      Thread.sleep(1500)
      repeat(TIMES) { round ->
        // The backdrop already moves, so that the frame of the write captures.
        instrumentation.runOnMainSync { level = 80 + round }
        Thread.sleep(40)
        instrumentation.runOnMainSync {
          level = 120 + round
          armed = at
        }
        Thread.sleep(900)
        val followed = color()
        instrumentation.runOnMainSync {
          armed = null
          sky.invalidate()
        }
        Thread.sleep(700)
        // Blurred content does not follow the sky, and has to show the value itself.
        val right = if (glass ==
          Glass.BlurredContent
        ) {
          Color(level, level, level).toArgb()
        } else {
          color()
        }
        val off = listOf(0, 8, 16).maxOf { abs((followed shr it and 255) - (right shr it and 255)) }
        worst = maxOf(worst, off)
        if (off > 3) lost++
      }
    }
    return "lost=$lost of $TIMES worst=$worst fired=$fired"
  }

  private fun check(write: Write) {
    instrumentation.uiAutomation.executeShellCommand(
      "settings put global hide_error_dialogs 1",
    ).close()
    this.write = write
    val problems = mutableListOf<String>()
    for (at in When.entries) {
      for (layer in listOf(false, true)) {
        for (glass in Glass.entries) {
          val result = lost(layer, glass, at)
          val name = "write=$write after=$at layer=$layer glass=$glass"
          Log.i("PROBE", "MOMENT $name $result")
          val hasComparison = Build.VERSION.SDK_INT < 31 || glass == Glass.Mirage
          val expectWrite = at == When.Recorded || hasComparison
          if ((expectWrite && fired != TIMES) || !result.startsWith("lost=0")) {
            problems += "$name $result"
          }
        }
      }
    }
    assertEquals(emptyList<String>(), problems)
  }

  @Test(timeout = 400_000)
  fun aValueThatStays() = check(Write.Stays)

  @Test(timeout = 400_000)
  fun aValueThatIsTakenBack() = check(Write.IsTakenBack)

  private companion object {
    const val OTHER = 220
    const val TIMES = 5
  }
}
