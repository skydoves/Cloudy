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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Golden set proving `Modifier.cloudy(enabled = ...)` gates the blur.
 *
 * `enabled = false` returns the receiver modifier unchanged (sharp); `enabled = true` applies the
 * RenderEffect blur. The gate renders both and compares them with the same square drawn without
 * `cloudy`.
 *
 * Determinism: `@GraphicsMode(NATIVE)`, fixed size/colors, no text/image/network/animation, no
 * `Thread.sleep`. Same synthetic fixture as the passthrough suite.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
internal class CloudyStateScreenshotTest {

  @Test
  fun golden_disabled() {
    captureCloudyGolden("state_disabled.png") { BlurSquareFixture(radius = 20, enabled = false) }
  }

  @Test
  fun golden_enabled() {
    captureCloudyGolden("state_enabled.png") { BlurSquareFixture(radius = 20, enabled = true) }
  }

  @Test
  fun onlyTheEnabledBlur_changesTheSquare() {
    val plain = render {
      Box(modifier = Modifier.size(80.dp).background(Color.White))
    }
    val disabled = render { BlurSquareFixture(radius = 20, enabled = false) }
    val enabled = render { BlurSquareFixture(radius = 20, enabled = true) }

    assertTrue("plain square is blank", distinctColors(plain) >= 2)
    assertEquals(
      "disabled blur changed the square",
      0f,
      pixelDiffRatio(plain, disabled, channelEps = 0),
      0f,
    )

    val diff = pixelDiffRatio(disabled, enabled)
    assertTrue(
      "enabled (blur) and disabled (sharp) renders are effectively identical (diffRatio=$diff): " +
        "the enabled flag is not gating the blur",
      diff > 0.005f,
    )
    assertTrue(
      "blur should turn the hard edge into a gradient",
      distinctColors(enabled, cap = 8) > distinctColors(disabled, cap = 8),
    )
  }
}
