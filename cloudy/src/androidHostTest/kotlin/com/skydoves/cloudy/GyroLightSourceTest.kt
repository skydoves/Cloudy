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

import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
@OptIn(ExperimentalLiquidGlassMotion::class)
internal class GyroLightSourceTest {

  private class ResumedOwner : LifecycleOwner {
    override val lifecycle = LifecycleRegistry(this).apply {
      currentState = Lifecycle.State.RESUMED
    }
  }

  private val owner = ResumedOwner()
  private var base by mutableStateOf(Offset(-1f, -1f))
  private var tiltGain by mutableStateOf(1.2f)
  private lateinit var light: LiquidGlassLight

  private fun runGyroTest(hz: Int = 30, block: EffectComposition.() -> Unit) = runEffectTest(
    content = {
      CompositionLocalProvider(
        LocalContext provides RuntimeEnvironment.getApplication(),
        LocalLifecycleOwner provides owner,
      ) {
        light = rememberGyroLightSource(hz = hz, base = base, tiltGain = tiltGain)
      }
    },
    block = block,
  )

  @Test
  fun `a changed base replaces the resting light`() = runGyroTest {
    assertEquals(Offset(-1f, -1f), light.direction.value)
    base = Offset(1f, 0f)
    recompose()
    assertEquals(Offset(1f, 0f), light.direction.value)
  }

  @Test
  fun `a changed tilt gain keeps the current light`() = runGyroTest {
    val tilted = Offset(0f, 1f)
    (light.direction as MutableState<Offset>).value = tilted
    tiltGain = 3f
    recompose()
    assertEquals(tilted, light.direction.value)
  }

  @Test
  fun `a changed tilt gain applies to the next sensor readings`() {
    val sensor = ShadowSensor.newInstance(Sensor.TYPE_GRAVITY)
    val sensors =
      shadowOf(RuntimeEnvironment.getApplication().getSystemService(SensorManager::class.java))
    sensors.addSensor(sensor)
    val rightEdgeUp = SensorEventBuilder.newBuilder()
      .setSensor(sensor)
      .setValues(floatArrayOf(9.81f, 0f, 0f))
      .build()

    runGyroTest(hz = 1_000_000_000) {
      fun assertSettled(gain: Float) {
        repeat(200) {
          sensors.sendSensorEventToListeners(rightEdgeUp)
          shadowOf(Looper.getMainLooper()).idle()
        }
        val expected = normalizeOr(gravityToLight(9.81f, 0f, base, gain), base)
        assertEquals("gain $gain x", expected.x, light.direction.value.x, 0.02f)
        assertEquals("gain $gain y", expected.y, light.direction.value.y, 0.02f)
      }

      assertSettled(1.2f)
      tiltGain = 6f
      recompose()
      assertSettled(6f)
    }
  }

  @Test
  fun `a non-positive rate does not crash`() {
    listOf(0, -5).forEach { hz ->
      runGyroTest(hz) { assertEquals(base, light.direction.value) }
    }
  }
}
