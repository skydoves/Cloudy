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
package demo.world

import androidx.compose.ui.geometry.Offset
import demo.shader.CITY_HOME
import demo.stage.desktopReducesMotion
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SunTest {

  @Test
  fun theOpeningStartsAtHomeAndLeavesIt() {
    val sun = Sun(arrives = true)
    assertEquals(CITY_HOME, sun.turn)
    sun.run(seconds = 0.5f)
    assertEquals(CITY_HOME, sun.turn, 0.01f)
    sun.run(seconds = 5f)
    assertEquals(0f, sun.turn, 0.01f)
    assertEquals(0f, sun.home, 0.05f)
  }

  @Test
  fun withReducedMotionTheSunIsAtRestFromTheStart() {
    val sun = Sun(arrives = false)
    sun.run(seconds = 1f)
    assertEquals(0f, sun.turn)
  }

  @Test
  fun turningThePhoneToTheRightBringsTheSunHome() {
    val sun = Sun(arrives = false)
    // Turned clockwise, the world's up is to the left on the screen.
    sun.run(seconds = 2f, up = upWhenTurned(clockwiseDegrees = 20f))
    assertEquals(CITY_HOME, sun.turn, 0.02f)
    assertTrue(sun.home > 0.95f)
  }

  @Test
  fun theHourFollowsTheTiltBothWays() {
    fun hourWhenTurned(clockwiseDegrees: Float, sun: Sun = Sun(arrives = false)): Float {
      sun.run(seconds = 2f, up = upWhenTurned(clockwiseDegrees))
      return sun.night
    }
    val hours = listOf(-30f, 0f, 6f, 12f, 18f, 24f, 60f).map { hourWhenTurned(it) }
    assertEquals(hours.sorted(), hours)
    assertEquals(listOf(0f, 0f), hours.take(2))
    assertEquals(listOf(1f, 1f), hours.takeLast(2))
    assertTrue(hours[3] in 0.3f..0.8f)

    val sun = Sun(arrives = false)
    hourWhenTurned(24f, sun)
    assertEquals(hours[2], hourWhenTurned(6f, sun), 0.01f)
  }

  @Test
  fun aPushLastsWithoutASensorAndFadesWithOne() {
    val still = Sun(arrives = false)
    still.push(0.3f)
    still.run(seconds = 5f)
    assertEquals(0.3f, still.turn, 0.01f)

    val sensed = Sun(arrives = false)
    val up = upWhenTurned(clockwiseDegrees = -10f)
    sensed.run(seconds = 1f, up = up)
    val level = sensed.turn
    sensed.push(0.3f)
    sensed.run(seconds = 0.2f, up = up)
    assertTrue(sensed.turn > level + 0.1f)
    sensed.run(seconds = 5f, up = up)
    assertEquals(level, sensed.turn, 0.01f)
  }

  @Test
  fun theSunStaysWithinItsReach() {
    val sun = Sun(arrives = false)
    sun.push(9f)
    sun.run(seconds = 3f, up = upWhenTurned(clockwiseDegrees = -120f))
    assertTrue(abs(sun.turn) <= Sun.REACH)
  }

  @Test
  fun aPlacedSunStaysUntilTheDeviceClearlyTurns() {
    val sun = Sun(arrives = false)
    sun.run(seconds = 1f, up = upWhenTurned(clockwiseDegrees = -1f))
    sun.moveTo(CITY_HOME)
    sun.run(seconds = 5f, up = upWhenTurned(clockwiseDegrees = 2f))
    assertEquals(CITY_HOME, sun.turn, 0.01f)
    assertTrue(sun.joined)
    sun.run(seconds = 5f, up = upWhenTurned(clockwiseDegrees = -20f))
    assertTrue(sun.turn > 0.2f)
  }

  @Test
  fun aTouchDuringTheOpeningKeepsTheSunWhereItIs() {
    val sun = Sun(arrives = true)
    sun.run(seconds = 3f)
    val touched = sun.turn
    sun.grab()
    sun.run(seconds = 0.5f)
    assertEquals(touched, sun.turn, 0.01f)
  }

  @Test
  fun theSunDoesNotLeapWhenTheLightPassesStraightBelow() {
    val sun = Sun(arrives = false)
    sun.run(seconds = 2f, up = upWhenTurned(clockwiseDegrees = 179f))
    val before = sun.turn
    sun.run(seconds = 1f, up = upWhenTurned(clockwiseDegrees = 181f))
    assertEquals(before, sun.turn, 0.01f)
    sun.run(seconds = 2f, up = upWhenTurned(clockwiseDegrees = 240f))
    assertTrue(sun.turn > 0.5f)
  }

  @Test
  fun aTurnBeyondTheLimitReleasesThePlacement() {
    val sun = Sun(arrives = false)
    sun.run(1f, upWhenTurned(-60f))
    sun.moveTo(0.2f)
    sun.run(3f, upWhenTurned(-71f))
    assertEquals(0.2f, sun.turn, 0.01f)
    sun.run(5f, upWhenTurned(-72f))
    assertEquals(Sun.REACH, sun.turn, 0.01f)
  }

  @Test
  fun crossingStraightBelowCountsOnlyTheShortArc() {
    val sun = Sun(arrives = false)
    sun.run(1f, upWhenTurned(179f))
    sun.moveTo(0.2f)
    sun.run(3f, upWhenTurned(-179f))
    assertEquals(0.2f, sun.turn, 0.01f)
    sun.run(5f, upWhenTurned(-169f))
    assertEquals(-Sun.REACH, sun.turn, 0.01f)
  }

  @Test
  fun theNightPaintingStaysJoinedBeyondTheCity() {
    val sun = Sun(arrives = false)
    sun.moveTo(-Sun.REACH)
    sun.run(3f)
    assertEquals("Night. The shadows join into a city", sun.description(shaders = false))
    assertEquals("Night. The shadows lie apart", sun.description(shaders = true))
    sun.moveTo(-0.15f)
    sun.run(3f)
    assertEquals("Sunset", sun.description(shaders = false))
    sun.moveTo(0f)
    sun.run(3f)
    assertEquals("Day. The shadows lie apart", sun.description(shaders = false))
  }

  @Test
  fun desktopHonorsReducedMotionWhenAvailable() {
    assertTrue(desktopReducesMotion("Mac OS X") { "1" })
    assertTrue(desktopReducesMotion("Linux") { "false" })
    assertTrue(desktopReducesMotion("Windows 11") { "False" })
    assertEquals(false, desktopReducesMotion("Linux") { "true" })
    assertEquals(false, desktopReducesMotion("Mac OS X") { null })
    assertEquals(false, desktopReducesMotion("Unknown") { error("Unexpected query") })
  }

  private fun Sun.run(seconds: Float, up: Offset = Offset(0f, -1f)) =
    repeat((seconds * 60).toInt()) { advance(1f / 60f, up) }

  private fun upWhenTurned(clockwiseDegrees: Float): Offset {
    val angle = Math.toRadians(clockwiseDegrees.toDouble()).toFloat()
    return Offset(-sin(angle), -cos(angle))
  }
}
