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
    nowNs: () -> Long = System::nanoTime,
  ): List<Offset?> {
    var emitted: Offset? = null
    val provider = TiltLightProvider(
      registrar = ListenerRegistrar(),
      currentRotation = { rotation },
      base = Offset(-1f, -1f),
      tiltGain = 1.2f,
      hz = hz,
      mainHandler = Handler(Looper.getMainLooper()),
      nowNs = nowNs,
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
        Offset(-0.5729269f, -0.8196065f),
        Offset(-0.44131324f, -0.8973531f),
        Offset(-0.49153584f, -0.87085736f),
        Offset(-0.44428375f, -0.8958861f),
        Offset(-0.4122196f, -0.9110845f),
      ),
      emissions(Sensor.TYPE_GRAVITY, gravity),
    )
  }

  @Test
  fun `gravity sensor at rotation 90`() {
    assertEquals(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.6295688f, -0.77694476f),
        Offset(-0.5725748f, -0.81985253f),
        Offset(-0.7177788f, -0.69627124f),
        Offset(-0.8073578f, -0.59006214f),
        Offset(-0.85856533f, -0.51270425f),
      ),
      emissions(Sensor.TYPE_GRAVITY, gravity, Surface.ROTATION_90),
    )
  }

  @Test
  fun `gravity sensor at rotation 180`() {
    assertEquals(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.79765177f, -0.6031183f),
        Offset(-0.8519349f, -0.52364767f),
        Offset(-0.8755817f, -0.4830702f),
        Offset(-0.9462109f, -0.32355046f),
        Offset(-0.9844588f, -0.1756153f),
      ),
      emissions(Sensor.TYPE_GRAVITY, gravity, Surface.ROTATION_180),
    )
  }

  @Test
  fun `gravity sensor at rotation 270`() {
    assertEquals(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.80033374f, -0.5995547f),
        Offset(-0.8718665f, -0.48974356f),
        Offset(-0.7520375f, -0.6591203f),
        Offset(-0.60115665f, -0.79913116f),
        Offset(-0.43982115f, -0.89808536f),
      ),
      emissions(Sensor.TYPE_GRAVITY, gravity, Surface.ROTATION_270),
    )
  }

  @Test
  fun `accelerometer is low-passed before projection`() {
    assertEquals(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.6841937f, -0.7293004f),
        Offset(-0.64443517f, -0.7646589f),
        Offset(-0.61467814f, -0.788778f),
        Offset(-0.57675976f, -0.81691384f),
        Offset(-0.537182f, -0.84346634f),
      ),
      emissions(Sensor.TYPE_ACCELEROMETER, gravity),
    )
  }

  @Test
  fun `rotation vector sensor`() {
    assertEquals(
      listOf(
        Offset(-0.70710677f, -0.70710677f),
        Offset(-0.6656834f, -0.74623436f),
        Offset(-0.78582275f, -0.61845165f),
      ),
      emissions(Sensor.TYPE_GAME_ROTATION_VECTOR, rotationVectors),
    )
  }

  @Test
  fun `events inside the emit interval are dropped`() {
    val eventTimesMs = listOf(1_000L, 1_050L, 1_099L, 1_100L, 1_150L, 1_200L).iterator()
    val emitted = emissions(
      Sensor.TYPE_GRAVITY,
      gravity,
      hz = 10,
      nowNs = { eventTimesMs.next() * 1_000_000 },
    ).map { it != null }
    assertEquals(listOf(true, false, false, true, false, true), emitted)
  }

  private companion object {
    // A 1 ns emit interval, so consecutive events never hit the throttle.
    const val UNTHROTTLED_HZ = 1_000_000_000
  }
}
