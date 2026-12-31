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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.concurrent.thread
import kotlin.math.abs

@SdkSuppress(minSdkVersion = 29, maxSdkVersion = 32)
internal class LateRecordingTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val main = Handler(Looper.getMainLooper())
  private var level by mutableIntStateOf(60)
  private var armed = false

  @Volatile private var fired = 0

  @Volatile private var compared = -1

  @Volatile private var stalled = 0L

  private fun drawn(hardware: Boolean) {
    if (!hardware && compared == -1 && !armed && fired > 0) compared = level
    if (!hardware || !armed) return
    armed = false
    fired++
    thread { level = 220 }.join()
    main.post {
      val start = android.os.SystemClock.elapsedRealtime()
      Thread.sleep(350)
      stalled = android.os.SystemClock.elapsedRealtime() - start
    }
  }

  private fun color(): Int {
    val shot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
    return try {
      shot.getPixel(shot.width / 2, shot.height / 2)
    } finally {
      shot.recycle()
    }
  }

  private fun expected(pixel: Int): Boolean =
    listOf(0, 8, 16).all { abs((pixel shr it and 255) - (0xAE6E6E shr it and 255)) <= 3 }

  @Test(timeout = 60_000)
  fun latestRecordingSurvivesStalledMainQueue() {
    val sky = Sky()
    val lost = mutableListOf<Int>()
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity {
        it.setContentView(
          ComposeView(it).apply {
            setContent {
              Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().sky(sky)) {
                  Canvas(Modifier.fillMaxSize()) {
                    val gray = level
                    drawn(drawContext.canvas.nativeCanvas.isHardwareAccelerated)
                    drawRect(Color(gray, gray, gray))
                  }
                }
                Box(Modifier.align(Alignment.Center).size(120.dp).marked(sky))
              }
            }
          },
        )
      }
      Thread.sleep(1500)
      repeat(5) { round ->
        instrumentation.runOnMainSync { level = 80 + round }
        Thread.sleep(40)
        instrumentation.runOnMainSync {
          level = 120 + round
          compared = -1
          stalled = 0L
          armed = true
        }
        Thread.sleep(900)
        val first = color()
        val observed = compared
        val delay = stalled
        Thread.sleep(4400)
        val late = color()
        instrumentation.runOnMainSync { sky.invalidate() }
        Thread.sleep(700)
        val forced = color()
        Log.i(
          "TraceMoment",
          "round=$round fired=$fired compared=$observed stalled=$delay " +
            "first=${first.toUInt().toString(16)} late=${late.toUInt().toString(16)} " +
            "forced=${forced.toUInt().toString(16)}",
        )
        assertEquals(round + 1, fired)
        assertEquals(220, observed)
        check(delay >= 350)
        check(expected(forced))
        if (!expected(first) || !expected(late)) lost += round
      }
    }
    assertEquals("lost final pixels", emptyList<Int>(), lost)
  }
}
