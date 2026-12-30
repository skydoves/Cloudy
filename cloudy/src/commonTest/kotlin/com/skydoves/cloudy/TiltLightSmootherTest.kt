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

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class TiltLightSmootherTest {

  private val base = Offset(-1f, 0f)
  private val start = 1_000_000_000L
  private val interval = 1_000_000_000L / 30

  @Test
  fun emitsOnceTheIntervalHasElapsedAndNotBefore() {
    val smoother = TiltLightSmoother(base, hz = 30)
    val raw = Offset(0f, 1f)
    assertNotNull(smoother.next(raw, start))
    assertNull(smoother.next(raw, start + interval - 1))
    assertNotNull(smoother.next(raw, start + interval))
  }

  /** Android delivers samples about as often as asked, some of them slightly early. */
  @Test
  fun samplesAtTheRequestedRateAreNotHalved() {
    val smoother = TiltLightSmoother(base, hz = 30)
    val emitted = (0 until 60).count {
      val early = if (it % 2 == 0) 0 else 300_000
      val raw = if (it / 5 % 2 == 0) Offset(0f, 1f) else Offset(1f, 0f)
      smoother.next(raw, start + it * interval - early) != null
    }
    assertTrue(emitted >= 55, "$emitted of 60")
  }

  @Test
  fun fastSamplesAreThrottledToTheRequestedRate() {
    val smoother = TiltLightSmoother(base, hz = 30)
    val emitted = (0 until 200).count {
      val raw = if (it / 20 % 2 == 0) Offset(0f, 1f) else Offset(1f, 0f)
      smoother.next(raw, start + it * 5_000_000L) != null
    }
    assertTrue(emitted in 28..31, "$emitted in one second")
  }

  @Test
  fun nonPositiveRateIsTreatedAsOnePerSecond() {
    val raw = Offset(0f, 1f)
    listOf(0, -5).forEach { hz ->
      val smoother = TiltLightSmoother(base, hz)
      assertNotNull(smoother.next(raw, start))
      assertNull(smoother.next(raw, start + 999_999_999L))
      assertNotNull(smoother.next(raw, start + 1_000_000_000L))
    }
  }

  @Test
  fun throttledSamplesStillAdvanceTheSmoothing() {
    val raw = Offset(0f, 1f)
    val dense = TiltLightSmoother(base, hz = 30)
    dense.next(raw, start)
    dense.next(raw, start + 1)
    val sparse = TiltLightSmoother(base, hz = 30)
    sparse.next(raw, start)

    val afterDense = assertNotNull(dense.next(raw, start + interval))
    val afterSparse = assertNotNull(sparse.next(raw, start + interval))
    assertEquals(true, afterDense.y > afterSparse.y)
  }

  @Test
  fun changeBelowTheNoiseFloorIsNotEmitted() {
    val smoother = TiltLightSmoother(base, hz = 30)
    assertNull(smoother.next(Offset(-1f, 0.014f), start))
    assertNotNull(TiltLightSmoother(base, hz = 30).next(Offset(-1f, 0.016f), start))
  }

  @Test
  fun aStillDeviceStopsEmitting() {
    val smoother = TiltLightSmoother(base, hz = 30)
    val emitted = (0 until 100).map { smoother.next(Offset(-0.6f, 0.8f), start + it * interval) }
    assertNotNull(emitted.first())
    assertEquals(List(20) { null }, emitted.takeLast(20))
  }
}
