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
import android.hardware.SensorEventListener
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor

/** Pins the exact light values [TiltLightProvider] emits for a fixed sensor sequence. */
@RunWith(RobolectricTestRunner::class)
internal class TiltLightProviderTableTest {

  private class ListenerRegistrar : SensorRegistrar {
    override val hasSensor = true
    override fun register(listener: SensorEventListener) = Unit
    override fun unregister(listener: SensorEventListener) = Unit
    override fun quit() = Unit
  }

  private val gravity = listOf(
    floatArrayOf(0f, 0f, 9.81f),
    floatArrayOf(8f, 1f, 5f),
    floatArrayOf(8f, 1f, 5f),
    floatArrayOf(-3f, 6f, 7f),
    floatArrayOf(0f, 9.81f, 0f),
    floatArrayOf(0f, 9.81f, 0f),
  )

  private val rotationVectors = listOf(
    floatArrayOf(0f, 0f, 0f, 1f),
    floatArrayOf(0.3f, 0.1f, 0f, 0.94868326f),
    floatArrayOf(-0.2f, 0.4f, 0.1f, 0.88881946f),
  )

  /** One entry per event: the emitted light, or null when the event emitted nothing. */
  private fun emissions(
    sensorType: Int,
    events: List<FloatArray>,
    rotation: Int = Surface.ROTATION_0,
    hz: Int = UNTHROTTLED_HZ,
  ): List<Offset?> {
    var emitted: Offset? = null
    val provider = TiltLightProvider(
      registrar = ListenerRegistrar(),
      currentRotation = { rotation },
      base = Offset(-1f, -1f),
      tiltGain = 1.2f,
      hz = hz,
      mainHandler = Handler(Looper.getMainLooper()),
      onLight = { emitted = it },
    )
    provider.start()
    val sensor: Sensor = ShadowSensor.newInstance(sensorType)
    val result = events.map { values ->
      emitted = null
      provider.onSensorChanged(
        SensorEventBuilder.newBuilder().setSensor(sensor).setValues(values).build(),
      )
      shadowOf(Looper.getMainLooper()).idle()
      emitted
    }
    return result
  }

  @Test
  fun `gravity sensor at rotation 0`() {
    assertEquals(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.77694476f, -0.6295688f),
        Offset(-0.81985253f, -0.5725748f),
        Offset(-0.69627124f, -0.7177788f),
        Offset(-0.59006214f, -0.8073578f),
        Offset(-0.51270425f, -0.85856533f),
      ),
      emissions(Sensor.TYPE_GRAVITY, gravity),
    )
  }

  @Test
  fun `gravity sensor at rotation 90`() {
    assertEquals(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.6031183f, -0.79765177f),
        Offset(-0.52364767f, -0.8519349f),
        Offset(-0.4830702f, -0.8755817f),
        Offset(-0.32355046f, -0.9462109f),
        Offset(-0.1756153f, -0.9844588f),
      ),
      emissions(Sensor.TYPE_GRAVITY, gravity, Surface.ROTATION_90),
    )
  }

  @Test
  fun `gravity sensor at rotation 180`() {
    assertEquals(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.5995547f, -0.80033374f),
        Offset(-0.48974356f, -0.8718665f),
        Offset(-0.6591203f, -0.7520375f),
        Offset(-0.79913116f, -0.60115665f),
        Offset(-0.89808536f, -0.43982115f),
      ),
      emissions(Sensor.TYPE_GRAVITY, gravity, Surface.ROTATION_180),
    )
  }

  @Test
  fun `gravity sensor at rotation 270`() {
    assertEquals(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.8196065f, -0.5729269f),
        Offset(-0.8973531f, -0.44131324f),
        Offset(-0.87085736f, -0.49153584f),
        Offset(-0.8958861f, -0.44428375f),
        Offset(-0.9110845f, -0.4122196f),
      ),
      emissions(Sensor.TYPE_GRAVITY, gravity, Surface.ROTATION_270),
    )
  }

  @Test
  fun `accelerometer is low-passed before projection`() {
    assertEquals(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.7235154f, -0.6903081f),
        Offset(-0.74757946f, -0.66417235f),
        Offset(-0.7404091f, -0.67215663f),
        Offset(-0.7121156f, -0.7020623f),
        Offset(-0.6721303f, -0.74043286f),
      ),
      emissions(Sensor.TYPE_ACCELEROMETER, gravity),
    )
  }

  @Test
  fun `rotation vector sensor`() {
    assertEquals(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.61704236f, -0.78692997f),
        Offset(-0.5795968f, -0.8149034f),
      ),
      emissions(Sensor.TYPE_GAME_ROTATION_VECTOR, rotationVectors),
    )
  }

  @Test
  fun `events inside the emit interval are dropped`() {
    assertEquals(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        null,
        null,
        null,
        null,
        null,
      ),
      emissions(Sensor.TYPE_GRAVITY, gravity, hz = 1),
    )
  }

  private companion object {
    // A 1 ns emit interval, so consecutive events never hit the throttle.
    const val UNTHROTTLED_HZ = 1_000_000_000
  }
}
