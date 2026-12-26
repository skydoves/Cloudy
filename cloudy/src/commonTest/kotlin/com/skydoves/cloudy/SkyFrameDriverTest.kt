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

import androidx.compose.runtime.BroadcastFrameClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalCoroutinesApi::class)
internal class SkyFrameDriverTest {

  private val clock = BroadcastFrameClock()
  private val driver = SkyFrameDriver()
  private var captures = 0
  private var nowMs = 0L

  @Test
  fun refreshRequestedWhileTheLoopIsEnding_isNotLost() = runDriverTest {
    driver.requestRefresh()
    runCurrent()
    frame()
    runCurrent()
    // The window has elapsed: this frame decides to end the loop, whose coroutine has yet to resume.
    nowMs += 1_000
    frame()
    val before = captures

    driver.requestRefresh()
    runCurrent()
    frame()

    assertEquals(before + 1, captures)
  }

  @Test
  fun loop_parksOnceTheWindowElapsed() = runDriverTest {
    driver.requestRefresh()
    runCurrent()
    frame()
    runCurrent()
    nowMs += 1_000
    frame()
    runCurrent()

    assertFalse(clock.hasAwaiters)
  }

  private fun runDriverTest(body: TestScope.() -> Unit) = runTest {
    val recorder = launch(clock) {
      driver.attachRecorder(this) { captures++ }
      driver.addOverlay {}
      awaitCancellation()
    }
    runCurrent()
    body()
    recorder.cancel()
  }

  private fun frame() {
    nowMs += 16
    clock.sendFrame(nowMs * 1_000_000)
  }
}
