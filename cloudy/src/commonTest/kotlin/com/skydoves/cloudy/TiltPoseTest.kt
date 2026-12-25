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

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A physical device pose with the raw reading each platform reports for it. Android reports the
 * reaction to gravity (toward the world's up, m/s²); CoreMotion reports gravity itself (G units).
 *
 * @property shift where the light moves from its base, in portrait screen space (y-down).
 */
internal enum class TiltPose(val android: FloatArray, val ios: Offset, val shift: Offset) {
  Flat(floatArrayOf(0f, 0f, 9.81f), ios = Offset(0f, 0f), shift = Offset(0f, 0f)),
  Upright(floatArrayOf(0f, 9.81f, 0f), ios = Offset(0f, -1f), shift = Offset(0f, -1f)),
  UpsideDown(floatArrayOf(0f, -9.81f, 0f), ios = Offset(0f, 1f), shift = Offset(0f, 1f)),
  RightEdgeDown(floatArrayOf(-9.81f, 0f, 0f), ios = Offset(1f, 0f), shift = Offset(-1f, 0f)),
  LeftEdgeDown(floatArrayOf(9.81f, 0f, 0f), ios = Offset(-1f, 0f), shift = Offset(1f, 0f)),
  ;

  /** The projected light before smoothing. */
  fun light(base: Offset, gain: Float): Offset = normalizeOr(base, base) + shift * gain

  /** What a provider starting at [base] emits for its first sample in this pose. */
  fun firstEmission(base: Offset, gain: Float): Offset =
    normalizeOr(emaStep(base, light(base, gain), TILT_SMOOTHING), base)
}

internal fun assertLightEquals(expected: Offset, actual: Offset, message: String) {
  assertEquals(expected.x, actual.x, 1e-5f, "$message x")
  assertEquals(expected.y, actual.y, 1e-5f, "$message y")
}

/** The light sits at the world's up: both platforms must agree on it for the same pose. */
internal class TiltPoseTest {

  private val base = Offset(-1f, -1f)

  @Test
  fun androidGravityMovesTheLightTowardWorldUp() {
    TiltPose.entries.forEach { pose ->
      val light = gravityToLight(pose.android[0], pose.android[1], base, 1.2f)
      assertLightEquals(pose.light(base, 1.2f), light, pose.name)
    }
  }

  @Test
  fun iosGravityMovesTheLightTowardWorldUp() {
    TiltPose.entries.forEach { pose ->
      val light = projectGravityPortrait(pose.ios.x, pose.ios.y, base, 1.2f)
      assertLightEquals(pose.light(base, 1.2f), light, pose.name)
    }
  }
}
