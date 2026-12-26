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

import android.app.Activity
import android.app.UiAutomation
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A half-turn must reach [RealDisplayRotationSource] although the activity never sees it. */
@RunWith(AndroidJUnit4::class)
internal class DisplayRotationDeviceTest {

  private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation

  @After
  fun unfreeze() {
    automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
  }

  @Test
  fun portraitHalfTurnIsReported() =
    assertHalfTurnIsReported(Surface.ROTATION_0, Surface.ROTATION_180)

  @Test
  fun landscapeHalfTurnIsReported() =
    assertHalfTurnIsReported(Surface.ROTATION_90, Surface.ROTATION_270)

  private fun assertHalfTurnIsReported(from: Int, to: Int) {
    automation.setRotation(from)
    Thread.sleep(SETTLE_MS)
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      Thread.sleep(SETTLE_MS)
      lateinit var before: Activity
      lateinit var source: RealDisplayRotationSource
      val reached = CountDownLatch(1)
      scenario.onActivity { activity ->
        before = activity
        source = RealDisplayRotationSource(activity, Handler(Looper.getMainLooper()))
        assertEquals(from, source.current)
        source.start { if (source.current == to) reached.countDown() }
      }

      automation.setRotation(to)

      assertTrue("no change to $to reported", reached.await(10, TimeUnit.SECONDS))
      scenario.onActivity { activity ->
        assertSame("the activity must survive the half-turn", before, activity)
        source.stop()
      }
    }
  }

  private companion object {
    const val SETTLE_MS = 2_000L
  }
}
