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
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** A half-turn must turn the light although the activity is never told about it. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33) // the gyro light is static below
@OptIn(ExperimentalLiquidGlassMotion::class)
internal class DisplayRotationDeviceTest {

  private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
  private val base = LiquidGlassDefaults.LIGHT_DIR

  private var animatorScale: String? = null

  @Before
  fun prepareDevice() {
    // A physical device can lie flat or upside down, and then the light has another direction.
    assumeTrue("the pose is only known on an emulator", Build.HARDWARE in EMULATORS)
    // Test setups often turn animations off, which reads as Reduce Motion and stops the light.
    animatorScale = shell("settings get global animator_duration_scale")
    shell("settings put global animator_duration_scale 1")
  }

  @After
  fun restoreDevice() {
    automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
    when (val scale = animatorScale) {
      null -> Unit
      "null" -> shell("settings delete global animator_duration_scale")
      else -> shell("settings put global animator_duration_scale $scale")
    }
  }

  private fun shell(command: String): String =
    ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
      .bufferedReader().use { it.readText().trim() }

  @Test
  fun portraitHalfTurn_turnsTheLight() =
    assertLightFollows(Surface.ROTATION_0, Surface.ROTATION_180)

  @Test
  fun landscapeHalfTurn_turnsTheLight() =
    assertLightFollows(Surface.ROTATION_90, Surface.ROTATION_270)

  private fun assertLightFollows(from: Int, to: Int) {
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      rotate(scenario, from)
      lateinit var light: LiquidGlassLight
      lateinit var before: Activity
      scenario.onActivity { activity ->
        before = activity
        activity.setContentView(
          ComposeView(activity).apply {
            setContent { light = rememberGyroLightSource(base = base, tiltGain = GAIN) }
          },
        )
      }
      awaitLight(from) { light }

      rotate(scenario, to)

      awaitLight(to) { light }
      scenario.onActivity { assertSame("the activity must survive the half-turn", before, it) }
    }
  }

  /**
   * Returns once the activity itself reads [rotation], so that a later failure is the light's. The
   * request is repeated because one made while another activity is closing can get lost.
   */
  private fun rotate(scenario: ActivityScenario<ComponentActivity>, rotation: Int) {
    var current = -1
    repeat(ROTATE_ATTEMPTS) {
      automation.setRotation(rotation)
      val deadline = SystemClock.uptimeMillis() + ROTATE_TIMEOUT_MS
      while (SystemClock.uptimeMillis() < deadline) {
        @Suppress("DEPRECATION")
        scenario.onActivity { current = it.windowManager.defaultDisplay.rotation }
        if (current == rotation) return
        SystemClock.sleep(50)
      }
    }
    fail("the activity stays at rotation $current instead of $rotation")
  }

  /** The emulator's gravity sensor reports a device held upright, whatever the display rotation. */
  private fun awaitLight(rotation: Int, light: () -> LiquidGlassLight) {
    val up = deviceToScreen(0f, 9.81f, quarterTurns = rotation)
    val expected = normalizeOr(gravityToLight(up.x, up.y, base, GAIN), base)
    val deadline = SystemClock.uptimeMillis() + LIGHT_TIMEOUT_MS
    var direction = Offset.Unspecified
    while (SystemClock.uptimeMillis() < deadline) {
      InstrumentationRegistry.getInstrumentation().runOnMainSync {
        direction = light().direction.value
      }
      if ((direction - expected).getDistance() < 0.05f) return
      SystemClock.sleep(50)
    }
    fail("rotation $rotation: expected the light at $expected, but it stays at $direction")
  }

  private companion object {
    val EMULATORS = setOf("ranchu", "goldfish")
    const val GAIN = 1.2f
    const val ROTATE_ATTEMPTS = 3
    const val ROTATE_TIMEOUT_MS = 5_000L
    const val LIGHT_TIMEOUT_MS = 10_000L
  }
}
