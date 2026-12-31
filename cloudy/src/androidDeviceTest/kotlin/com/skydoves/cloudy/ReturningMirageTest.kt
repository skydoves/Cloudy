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

import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.internal.GlEnv
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

@SdkSuppress(minSdkVersion = 30)
internal class ReturningMirageTest {
  @SdkSuppress(maxSdkVersion = 30)
  @Test
  fun blockedLoop(): Unit = observeResult(true, true)

  @SdkSuppress(maxSdkVersion = 30)
  @Test
  fun blockedChain(): Unit = observeResult(false, true)

  @Test
  fun controlLoop(): Unit = observeResult(true, false)

  @Test
  fun controlChain(): Unit = observeResult(false, false)

  private fun observeResult(loop: Boolean, blocked: Boolean) {
    val a = Sky()
    val b = Sky()
    val zero = Sky()
    val value = mutableStateOf(Color.Blue)
    val draws = AtomicInteger()
    val box = Modifier.size(56.dp)
    val greenRead = CountDownLatch(1)
    val redRead = CountDownLatch(1)
    val reads = AtomicInteger()
    val selected: () -> Color = {
      val current = value.value
      reads.incrementAndGet()
      if (current == Color.Green) greenRead.countDown()
      if (current == Color.Red) redRead.countDown()
      current
    }
    val inst = InstrumentationRegistry.getInstrumentation()
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        activity.setContentView(
          ComposeView(activity).apply {
            setContent {
              Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(box) {
                  Box(box.sky(zero).background(Color.White))
                  Box(box.sky(b).background(Color.White)) {
                    Box(
                      box.graphicsLayer().mirage(if (loop) a else zero) {
                        imageFilter {
                          val paint = uniform(selected)
                          half4(paint.r, paint.g, paint.b, content(xy).a)
                        }
                      },
                    )
                  }
                  Box(box.sky(a).background(Color.White)) {
                    Box(box.graphicsLayer().mirage(b) { imageFilter { content(xy) } })
                  }
                  Box(
                    box.graphicsLayer().drawBehind { draws.incrementAndGet() }.mirage(a) {
                      imageFilter { content(xy) }
                    },
                  )
                }
              }
            }
          },
        )
      }
      val id = "loop=$loop blocked=$blocked"
      val automation = inst.uiAutomation
      fun sample(): Int {
        val shot = checkNotNull(automation.takeScreenshot())
        return try {
          shot.getPixel(shot.width / 2, shot.height / 2)
        } finally {
          shot.recycle()
        }
      }
      fun now() = SystemClock.elapsedRealtime()
      SystemClock.sleep(1500)
      val cold = sample()
      inst.runOnMainSync {
        b.invalidate(250)
        a.invalidate(250)
      }
      SystemClock.sleep(1250)
      val first = sample()
      Log.i(
        "TracePair",
        "$id beforePrime=${cold.toUInt().toString(16)} afterPrime=${first.toUInt().toString(16)}",
      )
      val waiting = CountDownLatch(1)
      val start = AtomicLong(-1)
      val stop = AtomicLong(-1)
      val worker = if (!blocked) {
        null
      } else {
        thread {
          runBlocking {
            GlEnv.render(8, 8) {
              start.set(now())
              waiting.countDown()
              SystemClock.sleep(350)
              stop.set(now())
            }
          }
        }
      }
      if (blocked) check(waiting.await(3, TimeUnit.SECONDS))
      inst.runOnMainSync { value.value = Color.Green }
      val trigger = greenRead.await(500, TimeUnit.MILLISECONDS)
      val readAt = now()
      SystemClock.sleep(90)
      var redAt = 0L
      inst.runOnMainSync {
        redAt = now()
        value.value = Color.Red
      }
      Log.i(
        "TracePair",
        "$id initial=${first.toUInt().toString(16)} green=$trigger readAt=$readAt redAt=$redAt",
      )
      var last = 0
      var shownRed = false
      var stableDraws = -1
      for (ms in listOf(100L, 320L, 500L, 850L, 1400L, 2300L, 4800L, 5350L)) {
        SystemClock.sleep(maxOf(0L, redAt + ms - now()))
        val begin = now()
        last = sample()
        if (shownRed) assertEquals(android.graphics.Color.RED, last)
        if (last == android.graphics.Color.RED) shownRed = true
        if (ms == 4800L) stableDraws = draws.get()
        val pixel = last.toUInt().toString(16)
        Log.i(
          "TracePair",
          "$id sample=${begin - redAt}..${now() - redAt} rgb=$pixel draws=$draws reads=$reads",
        )
      }
      worker?.join(3000)
      val settledDraws = draws.get()
      val pending = start.get() <= readAt && readAt < redAt && redAt < stop.get()
      val readRed = redRead.count == 0L
      Log.i(
        "TracePair",
        "$id start=${start.get()} stop=${stop.get()} redRead=$readRed pending=$pending",
      )
      inst.runOnMainSync {
        b.invalidate(250)
        a.invalidate(250)
      }
      SystemClock.sleep(1250)
      val forced = sample()
      Log.i("TracePair", "$id forced=${forced.toUInt().toString(16)}")
      assertEquals(android.graphics.Color.BLUE, first)
      assertTrue(trigger)
      if (blocked) {
        assertTrue(pending)
        assertTrue(stop.get() - start.get() >= 350)
      }
      assertTrue(readRed)
      assertEquals(android.graphics.Color.RED, forced)
      assertEquals(android.graphics.Color.RED, last)
      assertEquals(android.graphics.Color.BLUE, cold)
      assertEquals(stableDraws, settledDraws)
    }
    inst.runOnMainSync {
      for (sky in listOf(a, b, zero)) {
        assertTrue(sky.backgroundLayer == null && sky.sources.isEmpty())
        assertTrue(!sky.frameDriver.hasOverlays && sky.snapshots.picture == null)
      }
    }
  }
}
