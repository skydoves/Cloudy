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

import com.skydoves.cloudy.internal.captureScaleFor
import com.skydoves.cloudy.internal.downscaledBlurRadius
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

internal class DownscaledBlurTest {

  // HWUI's Blur::convertRadiusToSigma.
  private fun sigma(radius: Float) = 0.57735f * radius + 0.5f

  /** Scaling the low-resolution blur back up must give the sigma the caller asked for. */
  @Test
  fun downscaledRadius_preservesSigma() {
    for (radius in 1..200) {
      val scale = captureScaleFor(radius).toFloat()
      val low = downscaledBlurRadius(radius.toFloat(), scale)
      assertTrue("radius $radius collapsed to no blur", low > 0f)
      assertEquals(sigma(radius.toFloat()), sigma(low) * scale, 1e-3f)
    }
  }
}
