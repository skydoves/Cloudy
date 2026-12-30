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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
internal class SkyFrameDriverTest {

  private val clock = BroadcastFrameClock()
  private val time = TestTimeSource()
  private val driver = SkyFrameDriver(time)
  private var captures = 0
  private var nowMs = 0L

  @Test
  fun refreshRequestedWhileTheLoopIsEnding_isNotLost() = runDriverTest {
    driver.requestRefresh()
    runCurrent()
    frame()
    runCurrent()
    // The window has elapsed: this frame decides to end the loop, whose coroutine has yet to resume.
    pass(1_000)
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
    pass(1_000)
    frame()
    runCurrent()

    assertFalse(clock.hasAwaiters)
  }

  /** Such as `if (a) GlassA() else GlassB()`: the old glass leaves before the new one joins. */
  @Test
  fun replacingTheOnlyGlass_keepsTheWindow() = runDriverTest {
    driver.requestRefresh(LONG_MS)
    runCurrent()
    frame()
    runCurrent()
    replaceGlass()

    assertRefreshes()
  }

  @Test
  fun replacingTheOnlyGlassBeforeTheFirstFrame_keepsTheWindow() = runDriverTest {
    driver.requestRefresh(LONG_MS)
    replaceGlass()

    assertRefreshes()
  }

  @Test
  fun replacingTheRecorder_keepsTheWindow() = runDriverTest {
    driver.requestRefresh(LONG_MS)
    runCurrent()
    frame()
    runCurrent()
    val scope = checkNotNull(recorderScope)
    driver.detachRecorder(scope)
    driver.attachRecorder(scope) { captures++ }

    assertRefreshes()
  }

  @Test
  fun aRequestBeforeTheFirstGlass_reachesIt() = runDriverTest(glass = null) {
    driver.requestRefresh(LONG_MS)
    driver.addOverlay(first)

    assertRefreshes()
  }

  /** Compose attaches the glass inside a sky before the sky itself. */
  @Test
  fun aRequestBeforeTheRecorder_reachesIt() = runDriverTest(recorder = false) {
    driver.requestRefresh(LONG_MS)
    driver.attachRecorder(checkNotNull(recorderScope)) { captures++ }

    assertRefreshes()
  }

  /** Such as two screens with one sky while one fades into the other. */
  @Test
  fun aRecorderThatJoinsBeforeTheOldOneLeaves_keepsTheWindow() = runDriverTest {
    driver.requestRefresh(LONG_MS)
    runCurrent()
    frame()
    runCurrent()
    val old = checkNotNull(recorderScope)
    val new = launch(clock) {
      driver.attachRecorder(this) { captures++ }
      driver.detachRecorder(old)
      awaitCancellation()
    }
    runCurrent()
    checkNotNull(recorderJob).cancel()

    assertRefreshes()
    new.cancel()
  }

  @Test
  fun aWindowThatEndedMeanwhile_doesNotStartAgain() = runDriverTest(glass = null) {
    driver.requestRefresh(LONG_MS)
    pass(LONG_MS + 1)
    driver.addOverlay(first)
    runCurrent()

    assertFalse(clock.hasAwaiters)
  }

  @Test
  fun theWindowEndsAfterAReplacement() = runDriverTest {
    driver.requestRefresh()
    replaceGlass()
    assertRefreshes()
    runCurrent()
    pass(1_000)
    frame()
    runCurrent()

    assertFalse(clock.hasAwaiters)
  }

  /** An app in the background draws no frames, so the loop does not see its window end. */
  @Test
  fun aWindowThatEndedWithoutFrames_doesNotMoveToTheNextGlass() = runDriverTest {
    driver.requestRefresh(LONG_MS)
    runCurrent()
    frame()
    runCurrent()
    pass(3_600_000)
    replaceGlass()
    runCurrent()

    assertFalse(clock.hasAwaiters)
  }

  @Test
  fun replacingTheGlassInEachFrame_doesNotExtendTheWindow() = runDriverTest {
    driver.requestRefresh()
    var glass = first
    repeat(20) {
      val next = object : () -> Unit {
        override fun invoke() = Unit
      }
      driver.removeOverlay(glass)
      driver.addOverlay(next)
      glass = next
      runCurrent()
      frame()
      runCurrent()
    }
    pass(1_000)
    frame()
    runCurrent()

    assertTrue(captures in 1..6, "$captures refreshes in a window of 80 ms")
    assertFalse(clock.hasAwaiters)
  }

  @Test
  fun aSilentChangeAtTheEndOfAWindowSurvivesADroppedFrame() = runDriverTest {
    var source = 1
    var shown = 0
    driver.addOverlay { shown = source }
    driver.requestRefresh(17)
    runCurrent()
    frame()
    runCurrent()
    assertEquals(1, shown)
    pass(1)
    source = 2
    pass(15)
    frame()
    runCurrent()
    assertFalse(clock.hasAwaiters)
    assertEquals(2, shown)
    assertEquals(2, captures)
  }

  @Test
  fun aWindowShorterThanAFrameCapturesItsEndOnce() = runDriverTest {
    driver.requestRefresh(1)
    runCurrent()
    frame()
    runCurrent()
    pass(1)
    frame()
    runCurrent()
    assertEquals(2, captures)
    assertFalse(clock.hasAwaiters)
  }

  @Test
  fun aLongRefreshWindowDoesNotOverflowOnItsFirstFrame() = runDriverTest {
    driver.requestRefresh(Long.MAX_VALUE / 1_000_000L + 1)
    assertRefreshes()
  }

  private val first = {}
  private var recorderScope: CoroutineScope? = null
  private var recorderJob: Job? = null

  private fun replaceGlass() {
    driver.removeOverlay(first)
    driver.addOverlay {}
  }

  private fun TestScope.assertRefreshes() {
    runCurrent()
    val before = captures
    frame()
    assertEquals(before + 1, captures)
  }

  private fun runDriverTest(
    glass: (() -> Unit)? = first,
    recorder: Boolean = true,
    body: TestScope.() -> Unit,
  ) = runTest {
    val job = launch(clock) {
      recorderJob = coroutineContext.job
      recorderScope = this
      if (recorder) driver.attachRecorder(this) { captures++ }
      glass?.let(driver::addOverlay)
      awaitCancellation()
    }
    runCurrent()
    body()
    job.cancel()
  }

  private fun pass(ms: Long) {
    nowMs += ms
    time += ms.milliseconds
  }

  private fun frame() {
    pass(16)
    clock.sendFrame(nowMs * 1_000_000)
  }

  private companion object {
    const val LONG_MS = 10_000L
  }
}
