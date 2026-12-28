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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import platform.UIKit.UIInterfaceOrientationLandscapeLeft
import platform.UIKit.UIInterfaceOrientationLandscapeRight
import platform.UIKit.UIInterfaceOrientationPortrait
import platform.UIKit.UIInterfaceOrientationPortraitUpsideDown
import platform.UIKit.UIInterfaceOrientationUnknown
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** Drives [TiltLightEffect] with a fake gravity source and a manually drained main queue. */
@OptIn(ExperimentalLiquidGlassMotion::class)
internal class TiltLightEffectTest {

  private class FakeGravitySource(override val available: Boolean = true) : GravitySource {
    val active = mutableMapOf<Any, (Float, Float) -> Unit>()

    /** Every callback ever acquired, so a test can deliver to one that was already released. */
    val callbacks = mutableListOf<(Float, Float) -> Unit>()

    override fun acquire(intervalSec: Double, onGravity: (gx: Float, gy: Float) -> Unit): Any {
      val token = Any()
      active[token] = onGravity
      callbacks += onGravity
      return token
    }

    override fun release(token: Any) {
      active.remove(token)
    }
  }

  private val mainQueue = mutableListOf<() -> Unit>()

  private fun drainMain() {
    while (mainQueue.isNotEmpty()) mainQueue.removeAt(0).invoke()
  }

  private var hz by mutableStateOf(UNTHROTTLED_HZ)
  private var orientation = UIInterfaceOrientationPortrait
  private var active by mutableStateOf(true)
  private var base by mutableStateOf(Offset(-1f, -1f))
  private var tiltGain by mutableStateOf(1.2f)
  private val out = mutableStateOf(base)

  private fun runTiltTest(source: FakeGravitySource, block: EffectComposition.() -> Unit) =
    runEffectTest(
      content = {
        TiltLightEffect(
          active = active,
          hz = hz,
          base = base,
          tiltGain = tiltGain,
          out = out,
          source = source,
          interfaceOrientation = { orientation },
          postToMain = { mainQueue += it },
        )
      },
      block = block,
    )

  @Test
  fun emitsPinnedLightValues() {
    val source = FakeGravitySource()
    runTiltTest(source) {
      val gravity = listOf(
        0f to 0f,
        0.8f to 0.1f,
        0.8f to 0.1f,
        -0.3f to 0.6f,
        0f to -1f,
        0f to -1f,
      )
      val emitted = gravity.map { (gx, gy) ->
        source.active.values.single()(gx, gy)
        drainMain()
        out.value
      }
      val expected = listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.7962536f, -0.6049629f),
        Offset(-0.8500091f, -0.5267679f),
        Offset(-0.872925f, -0.48785448f),
        Offset(-0.73631334f, -0.6766407f),
        Offset(-0.6206896f, -0.7840564f),
      )
      assertEquals(expected, emitted)
    }
  }

  @Test
  fun lightMovesTowardTheWorldsUp() {
    TiltPose.entries.forEach { pose ->
      out.value = base
      val source = FakeGravitySource()
      runTiltTest(source) {
        source.callbacks.single()(pose.ios.x, pose.ios.y)
        drainMain()
        assertLightEquals(pose.firstEmission(base, 1.2f), out.value, pose.name)
      }
    }
  }

  /** CoreMotion's in-plane gravity when the content drawn in each orientation is upright. */
  private val uprightContent = mapOf(
    UIInterfaceOrientationPortrait to Offset(0f, -1f),
    // The device's top edge is at the screen's left, so its right edge points up.
    UIInterfaceOrientationLandscapeRight to Offset(-1f, 0f),
    UIInterfaceOrientationPortraitUpsideDown to Offset(0f, 1f),
    // The device's top edge is at the screen's right, so its left edge points up.
    UIInterfaceOrientationLandscapeLeft to Offset(1f, 0f),
  )

  /** The same poses as `Surface.ROTATION_*` and the raw reading Android reports for them. */
  private val uprightContentOnAndroid = mapOf(
    UIInterfaceOrientationPortrait to (0 to Offset(0f, 9.81f)),
    UIInterfaceOrientationLandscapeRight to (1 to Offset(9.81f, 0f)),
    UIInterfaceOrientationPortraitUpsideDown to (2 to Offset(0f, -9.81f)),
    UIInterfaceOrientationLandscapeLeft to (3 to Offset(-9.81f, 0f)),
  )

  private fun FakeGravitySource.settle(gravity: Offset) {
    repeat(200) {
      callbacks.last()(gravity.x, gravity.y)
      drainMain()
    }
  }

  private fun assertSettled(pose: TiltPose, message: String) {
    val expected = normalizeOr(pose.light(base, 1.2f), base)
    assertEquals(expected.x, out.value.x, 0.02f, "$message x")
    assertEquals(expected.y, out.value.y, 0.02f, "$message y")
  }

  @Test
  fun uprightContentIsLitFromTheTopInEveryOrientation() {
    uprightContent.forEach { (value, gravity) ->
      orientation = value
      out.value = base
      val source = FakeGravitySource()
      runTiltTest(source) {
        source.callbacks.single()(gravity.x, gravity.y)
        drainMain()
        assertLightEquals(TiltPose.Upright.firstEmission(base, 1.2f), out.value, "$value")
      }
    }
  }

  @Test
  fun everyOrientationMatchesAndroid() {
    uprightContent.forEach { (value, gravity) ->
      orientation = value
      out.value = base
      val (quarterTurns, reading) = uprightContentOnAndroid.getValue(value)
      val (gx, gy) = deviceToScreen(reading.x, reading.y, quarterTurns)
      val android =
        TiltLightSmoother(base, hz).next(gravityToLight(gx, gy, base, 1.2f), 1_000_000_000L)
      val source = FakeGravitySource()
      runTiltTest(source) {
        source.callbacks.single()(gravity.x, gravity.y)
        drainMain()
        assertLightEquals(android!!, out.value, "$value")
      }
    }
  }

  @Test
  fun orientationChangeWhileStillConvergesToTheNewDirection() {
    val source = FakeGravitySource()
    runTiltTest(source) {
      // The device stays still, held with its right edge up, while only the content rotates.
      val gravity = uprightContent.getValue(UIInterfaceOrientationLandscapeRight)
      source.settle(gravity)
      assertSettled(TiltPose.LeftEdgeDown, "portrait")

      orientation = UIInterfaceOrientationLandscapeRight
      source.settle(gravity)
      assertSettled(TiltPose.Upright, "landscape right")

      orientation = UIInterfaceOrientationLandscapeLeft
      source.settle(gravity)
      assertSettled(TiltPose.UpsideDown, "landscape left, half a turn away")
      assertEquals(1, source.callbacks.size)
    }
  }

  @Test
  fun changedTiltGainKeepsTheLightAndAppliesToTheNextReadings() {
    val source = FakeGravitySource()
    runTiltTest(source) {
      val gravity = uprightContent.getValue(UIInterfaceOrientationLandscapeRight)
      source.settle(gravity)
      val before = out.value

      tiltGain = 6f
      recompose()
      assertEquals(before, out.value)

      source.settle(gravity)
      val expected = normalizeOr(projectGravity(gravity.x, gravity.y, base, 6f), base)
      assertEquals(expected.x, out.value.x, 0.02f, "x")
      assertEquals(expected.y, out.value.y, 0.02f, "y")
      assertEquals(1, source.callbacks.size)
    }
  }

  @Test
  fun unknownOrientationKeepsTheLastKnownOne() {
    val source = FakeGravitySource()
    runTiltTest(source) {
      orientation = UIInterfaceOrientationUnknown
      source.settle(uprightContent.getValue(UIInterfaceOrientationPortrait))
      assertSettled(TiltPose.Upright, "never known")

      val landscape = uprightContent.getValue(UIInterfaceOrientationLandscapeLeft)
      orientation = UIInterfaceOrientationLandscapeLeft
      source.settle(landscape)
      orientation = UIInterfaceOrientationUnknown
      source.settle(landscape)
      assertSettled(TiltPose.Upright, "known before")
    }
  }

  @Test
  fun lightSourceComposesWithoutAHostView() {
    lateinit var light: LiquidGlassLight
    runEffectTest(content = { light = rememberGyroLightSource(base = base) }) {
      assertEquals(base, light.direction.value)
    }
  }

  @Test
  fun changedBaseReplacesTheRestingLight() {
    val source = FakeGravitySource()
    runTiltTest(source) {
      base = Offset(1f, 0f)
      recompose()
      assertEquals(Offset(1f, 0f), out.value)

      source.active.values.single()(0f, 0f)
      drainMain()
      assertEquals(Offset(1f, 0f), out.value)
    }
  }

  @Test
  fun writeQueuedBeforeDisposeIsDropped() {
    val source = FakeGravitySource()
    runTiltTest(source) {
      source.callbacks.single()(0.8f, 0.1f)
      dispose()
      drainMain()
      assertEquals(base, out.value)
    }
  }

  @Test
  fun callbackArrivingAfterReleaseIsDropped() {
    val source = FakeGravitySource()
    runTiltTest(source) {
      active = false
      recompose()
      assertEquals(0, source.active.size)

      source.callbacks.single()(0.8f, 0.1f)
      drainMain()
      assertEquals(base, out.value)
    }
  }

  @Test
  fun callbackWhileActiveWritesATiltedLight() {
    val source = FakeGravitySource()
    runTiltTest(source) {
      source.callbacks.single()(0.8f, 0.1f)
      drainMain()
      assertNotEquals(base, out.value)
    }
  }

  @Test
  fun nonPositiveRateIsTreatedAsOnePerSecond() {
    hz = 0
    val source = FakeGravitySource()
    runTiltTest(source) {
      source.callbacks.single()(0.8f, 0.1f)
      drainMain()
      assertNotEquals(base, out.value)
    }
  }

  @Test
  fun unavailableSourceIsNeverAcquired() {
    val source = FakeGravitySource(available = false)
    runTiltTest(source) {
      assertEquals(0, source.callbacks.size)
      base = Offset(1f, 0f)
      recompose()
      assertEquals(base, out.value)
    }
  }

  private companion object {
    // A 1 ns emit interval, so consecutive callbacks never hit the throttle.
    const val UNTHROTTLED_HZ = 1_000_000_000
  }
}
