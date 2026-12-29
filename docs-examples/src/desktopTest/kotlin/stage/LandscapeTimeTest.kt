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
      assertEquals((i * 0.016666667).toFloat(), time.advance(start))
      assertEquals(((i + 1) * 0.016666667).toFloat(), time.advance(start + 16_666_667))
    }
  }

  @Test
  fun consecutiveFramesStayDistinctAcrossAnHourAndAfterADay() {
    for (seconds in listOf(3600L, 86400L)) {
      val time = LandscapeTime()
      time.resume(0)
      val frame = seconds * 1_000_000_000
      val before = time.advance(frame - 8_333_333)
      assertEquals(seconds.toFloat(), time.advance(frame))
      time.resume(frame + 10_000_000_000)
      val after = time.advance(frame + 10_008_333_333)
      assertTrue(before < seconds.toFloat() && seconds.toFloat() < after)
    }
  }
}
