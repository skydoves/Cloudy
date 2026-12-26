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
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowDisplayManager
import org.robolectric.shadows.ShadowSensor

/** Rotations that do not recreate the activity, driven through the real [DisplayManager] API. */
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalLiquidGlassMotion::class)
internal class DisplayRotationTest {

  private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
  private val displayManager =
    activity.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

  private fun rotate(displayId: Int, rotation: Int) {
    shadowOf(displayManager.getDisplay(displayId)).setRotation(rotation)
    shadowOf(Looper.getMainLooper()).idle()
  }

  @Test
  @Config(sdk = [Build.VERSION_CODES.M, Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
  fun `reports only its own display and only until stopped`() {
    val other = ShadowDisplayManager.addDisplay("w400dp-h800dp")
    val source = RealDisplayRotationSource(activity, Handler(Looper.getMainLooper()))
    var changes = 0
    source.start { changes++ }

    rotate(other, Surface.ROTATION_180)
    assertEquals(0, changes)

    rotate(0, Surface.ROTATION_180)
    assertEquals(1, changes)
    assertEquals(Surface.ROTATION_180, source.current)

    source.stop()
    rotate(0, Surface.ROTATION_0)
    assertEquals(1, changes)
  }

  @Test
  @Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
  fun `the light follows a half-turn of the display`() {
    val sensors = shadowOf(activity.getSystemService(Context.SENSOR_SERVICE) as SensorManager)
    val gravity = ShadowSensor.newInstance(Sensor.TYPE_GRAVITY)
    sensors.addSensor(gravity)
    val owner = object : LifecycleOwner {
      override val lifecycle = LifecycleRegistry(this)
    }
    owner.lifecycle.currentState = Lifecycle.State.RESUMED
    val base = Offset(-1f, -1f)
    lateinit var light: LiquidGlassLight

    // The device stays upright and still, so only the display rotation can move the light.
    fun assertSettles(pose: TiltPose) {
      repeat(200) {
        sensors.sendSensorEventToListeners(
          SensorEventBuilder.newBuilder()
            .setSensor(gravity)
            .setValues(floatArrayOf(0f, 9.81f, 0f))
            .build(),
        )
        shadowOf(Looper.getMainLooper()).idle()
      }
      val expected = normalizeOr(pose.light(base, 1.2f), base)
      assertEquals("$pose x", expected.x, light.direction.value.x, 0.02f)
      assertEquals("$pose y", expected.y, light.direction.value.y, 0.02f)
    }

    runEffectTest(
      content = {
        CompositionLocalProvider(
          LocalContext provides activity,
          LocalLifecycleOwner provides owner,
        ) {
          // A 1 ns emit interval, so consecutive events never hit the throttle.
          light = rememberGyroLightSource(hz = 1_000_000_000, base = base)
        }
      },
    ) {
      assertSettles(TiltPose.Upright)
      rotate(0, Surface.ROTATION_180)
      assertSettles(TiltPose.UpsideDown)
    }
  }
}
