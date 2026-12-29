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
package stage

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LandscapeTimeTest {
  @Test
  fun repeatedPausesExcludeOnlyStoppedTime() {
    val time = LandscapeTime()
    repeat(10_000) { i ->
      val start = i * 5_000_000_000L
      time.resume(start)
      assertEquals(i * 0.016666667, time.advance(start), 1e-12)
      assertEquals((i + 1) * 0.016666667, time.advance(start + 16_666_667), 1e-12)
    }
  }

  @Test
  fun consecutiveFramesStayDistinctAcrossAnHourAndAfterADay() {
    for (seconds in listOf(3600L, 86400L)) {
      val time = LandscapeTime()
      time.resume(0)
      val frame = seconds * 1_000_000_000
      val before = time.advance(frame - 8_333_333)
      assertEquals(seconds.toDouble(), time.advance(frame))
      time.resume(frame + 10_000_000_000)
      val after = time.advance(frame + 10_008_333_333)
      assertTrue(before < seconds && seconds < after)
    }
  }

  @Test
  fun onlyVisibleRunningIntervalsCount() {
    val time = LandscapeTime()
    time.resume(0)
    time.visibilityChanged(450_000_000, true)
    assertEquals(0.45, time.advance(2_000_000_000))
    time.visibilityChanged(3_450_000_000, false)
    assertEquals(0.50, time.advance(3_500_000_000))
    time.visibilityChanged(3_510_000_000, true)
    time.resume(6_000_000_000, hidden = true)
    time.visibilityChanged(7_000_000_000, false)
    assertEquals(0.52, time.advance(7_010_000_000))
    time.visibilityChanged(7_020_000_000, true)
    time.resume(9_000_000_000)
    assertEquals(0.53, time.advance(9_000_000_000))
  }

  @Test
  fun localPhasesAdvanceAcrossLongSessions() {
    for (hz in listOf(60, 120)) {
      for (edge in listOf(8192, 8193, 100800, 131072, 259200, 262144, 270000)) {
        val time = LandscapeTime()
        time.resume(0)
        var last = time.advance((edge - 1) * 1_000_000_000L)
        for (frame in 1..2 * hz) {
          val now = time.advance((edge - 1) * 1_000_000_000L + frame * 1_000_000_000L / hz)
          for (speed in listOf(0.05, 0.85, 2.4)) {
            val delta = phase(now, speed) - phase(last, speed)
            assertEquals(speed / hz, if (delta < 0) delta + 289.0 else delta.toDouble(), 0.00004)
          }
          val grain = grainOffset(now, 24)
          assertEquals(696, (0..695).map { it + grain }.distinct().size)
          last = now
        }
      }
    }
  }

  @Test
  fun fractionalEarSpeedsKeepTheirPhaseAcrossTurns() {
    val turn = 2 * PI
    for (period in listOf(289.0, 64.0, 4096.0, 262144.0, 1.0 / 1.7)) {
      for (cycle in listOf(1, 2, 148)) {
        val edge = period * turn * cycle
        if (edge > 2_000_000) continue
        for (delta in listOf(0.00001, 0.5 / 120, 0.5 / 60)) {
          for (t in listOf(edge - delta, edge + delta)) {
            for (seed in listOf(0.0f, 0.03571f, 0.37123f, 0.999999f)) {
              var fraction = seed
              var angle = phase(t, 1.7, turn)
              for (divisor in listOf(64.0, 4096.0, 262144.0)) {
                fraction *= 64
                angle += phase(t, 1 / divisor, turn) * floor(fraction)
                fraction -= floor(fraction)
              }
              angle += (t / 262144).toFloat() * fraction
              assertEquals(sin(t * (1.7 + seed)), sin(angle.toDouble()), 0.0002)
            }
          }
        }
      }
    }
  }
}
