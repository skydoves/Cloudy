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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor
import kotlin.math.cos
import kotlin.math.sin

/** Feeds [TiltLightProvider] raw sensor values for known poses and checks where the light goes. */
@RunWith(RobolectricTestRunner::class)
internal class TiltLightProviderPoseTest {

  private object NoOpRegistrar : SensorRegistrar {
    override val hasSensor = true
    override fun register(listener: SensorEventListener) = Unit
    override fun unregister(listener: SensorEventListener) = Unit
    override fun quit() = Unit
  }

  private val base = Offset(-1f, -1f)
  private val gain = 1.2f

  private fun firstLight(
    sensorType: Int,
    values: FloatArray,
    rotation: Int = Surface.ROTATION_0,
  ): Offset {
    var light = Offset.Unspecified
    val provider = TiltLightProvider(
      registrar = NoOpRegistrar,
      rotationSource = FakeDisplayRotationSource(rotation),
      base = base,
      tiltGain = gain,
      hz = 30,
      mainHandler = Handler(Looper.getMainLooper()),
      onLight = { light = it },
    )
    provider.start()
    provider.onSensorChanged(
      SensorEventBuilder.newBuilder()
        .setSensor(ShadowSensor.newInstance(sensorType))
        .setValues(values)
        .build(),
    )
    shadowOf(Looper.getMainLooper()).idle()
    return light
  }

  /** Quaternion (x, y, z, w) of a rotation by [degrees] about the axis at index [axis]. */
  private fun rotation(axis: Int, degrees: Float): FloatArray {
    val half = Math.toRadians(degrees / 2.0)
    return FloatArray(4).also {
      it[axis] = sin(half).toFloat()
      it[3] = cos(half).toFloat()
    }
  }

  private operator fun FloatArray.times(o: FloatArray): FloatArray = floatArrayOf(
    this[3] * o[0] + this[0] * o[3] + this[1] * o[2] - this[2] * o[1],
    this[3] * o[1] - this[0] * o[2] + this[1] * o[3] + this[2] * o[0],
    this[3] * o[2] + this[0] * o[1] - this[1] * o[0] + this[2] * o[3],
    this[3] * o[3] - this[0] * o[0] - this[1] * o[1] - this[2] * o[2],
  )

  private fun rotationVector(pose: TiltPose): FloatArray = when (pose) {
    TiltPose.Flat -> rotation(X, 0f)
    TiltPose.Upright -> rotation(X, 90f)
    TiltPose.UpsideDown -> rotation(X, -90f)
    TiltPose.RightEdgeDown -> rotation(Y, 90f)
    TiltPose.LeftEdgeDown -> rotation(Y, -90f)
  }

  @Test
  fun `gravity sensor moves the light toward the world's up`() {
    TiltPose.entries.forEach { pose ->
      val light = firstLight(Sensor.TYPE_GRAVITY, pose.android)
      assertLightEquals(pose.firstEmission(base, gain), light, pose.name)
    }
  }

  @Test
  fun `rotation vector matches the gravity sensor at every heading`() {
    for (pose in TiltPose.entries) {
      for (yaw in HEADINGS) {
        val values = rotation(Z, yaw) * rotationVector(pose)
        val light = firstLight(Sensor.TYPE_GAME_ROTATION_VECTOR, values)
        assertLightEquals(pose.firstEmission(base, gain), light, "${pose.name} yaw $yaw")
      }
    }
  }

  @Test
  fun `rotation vector matches the gravity sensor for a combined tilt`() {
    val pitch = Math.toRadians(40.0)
    val roll = Math.toRadians(25.0)
    // World up in device axes for a pitch about x followed by a roll about the device's own y.
    val gravity = floatArrayOf(
      (-cos(pitch) * sin(roll) * 9.81).toFloat(),
      (sin(pitch) * 9.81).toFloat(),
      (cos(pitch) * cos(roll) * 9.81).toFloat(),
    )
    val expected = firstLight(Sensor.TYPE_GRAVITY, gravity)
    for (yaw in HEADINGS) {
      val values = rotation(Z, yaw) * rotation(X, 40f) * rotation(Y, 25f)
      assertLightEquals(expected, firstLight(Sensor.TYPE_ROTATION_VECTOR, values), "yaw $yaw")
    }
  }

  @Test
  fun `the light follows the world's up at every display rotation`() {
    // The raw reading when the device is held so that the rotated screen content is upright.
    val uprightContent = mapOf(
      Surface.ROTATION_0 to floatArrayOf(0f, 9.81f, 0f),
      Surface.ROTATION_90 to floatArrayOf(9.81f, 0f, 0f),
      Surface.ROTATION_180 to floatArrayOf(0f, -9.81f, 0f),
      Surface.ROTATION_270 to floatArrayOf(-9.81f, 0f, 0f),
    )
    // The raw reading when the right edge of the rotated screen content points down.
    val rightEdgeDown = mapOf(
      Surface.ROTATION_0 to floatArrayOf(-9.81f, 0f, 0f),
      Surface.ROTATION_90 to floatArrayOf(0f, 9.81f, 0f),
      Surface.ROTATION_180 to floatArrayOf(9.81f, 0f, 0f),
      Surface.ROTATION_270 to floatArrayOf(0f, -9.81f, 0f),
    )
    uprightContent.forEach { (rotation, values) ->
      val light = firstLight(Sensor.TYPE_GRAVITY, values, rotation)
      assertLightEquals(TiltPose.Upright.firstEmission(base, gain), light, "upright $rotation")
    }
    rightEdgeDown.forEach { (rotation, values) ->
      val light = firstLight(Sensor.TYPE_GRAVITY, values, rotation)
      assertLightEquals(TiltPose.RightEdgeDown.firstEmission(base, gain), light, "right $rotation")
    }
  }

  private companion object {
    const val X = 0
    const val Y = 1
    const val Z = 2
    val HEADINGS = listOf(0f, 60f, 90f, 180f, 250f)
  }
}
