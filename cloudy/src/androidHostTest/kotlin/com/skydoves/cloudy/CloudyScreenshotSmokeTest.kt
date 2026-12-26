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

import android.os.Build
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Smoke / gate screenshot test for `Modifier.cloudy`.
 *
 * [blur_changesTheRenderedSquare] proves that this Robolectric + Compose toolchain renders the
 * RenderEffect blur at all: a sharp (`radius = 0`) and a blurred (`radius = 24`) render must differ
 * and neither may be blank. Without that, every blur golden in these suites would be worthless.
 *
 * Determinism:
 * - `@GraphicsMode(NATIVE)` + `robolectric.pixelCopyRenderMode=hardware` (set in build.gradle) so
 *   RenderNode effects (the blur) are actually rasterized rather than skipped.
 * - Fixed-size, fixed-color synthetic shapes. No text, no AsyncImage/network, no animation.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
internal class CloudyScreenshotSmokeTest {

  /** Records the un-blurred reference golden (`radius = 0` short-circuits the blur). */
  @Test
  fun golden_radius0() {
    captureCloudyGolden("smoke_radius0.png") {
      BlurSquareFixture(radius = 0)
    }
  }

  /** Records the blurred golden (`radius = 24` -> RenderEffect blur on API 34). */
  @Test
  fun golden_radius24() {
    captureCloudyGolden("smoke_radius24.png") {
      BlurSquareFixture(radius = 24)
    }
  }

  @Test
  fun blur_changesTheRenderedSquare() {
    val sharp = render { BlurSquareFixture(radius = 0) }
    val blurred = render { BlurSquareFixture(radius = 24) }

    assertTrue("radius 0 render is blank", distinctColors(sharp) >= 2)
    assertTrue("radius 24 render is blank", distinctColors(blurred) >= 2)

    val diffRatio = pixelDiffRatio(sharp, blurred)

    // A 24px blur on an 80dp white square against blue MUST perturb a substantial pixel band.
    // 0.5% is a deliberately conservative floor.
    assertTrue(
      "sharp and blurred renders are effectively identical (diffRatio=$diffRatio): " +
        "RenderEffect blur is a no-op under this Robolectric/Compose toolchain",
      diffRatio > 0.005f,
    )
  }
}
