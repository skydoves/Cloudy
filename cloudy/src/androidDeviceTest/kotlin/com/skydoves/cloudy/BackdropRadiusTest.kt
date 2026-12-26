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

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A larger backdrop radius must blur more, also where the CPU blurs a 1/4 scale capture. */
@SdkSuppress(minSdkVersion = 26) // captureToImage needs PixelCopy
internal class BackdropRadiusTest {

  @get:Rule
  val rule = createComposeRule()

  @Test
  fun largerRadius_blursMore() {
    var radius by mutableStateOf(RADII.first())
    var blurredRadius by mutableStateOf(0)
    rule.setContent {
      val sky = rememberSky()
      Box(Modifier.testTag("sky").size(200.dp).sky(sky)) {
        Canvas(Modifier.fillMaxSize()) {
          drawRect(Color.Black)
          drawRect(Color.White, topLeft = Offset(size.width / 2, 0f))
        }
        val current = radius
        Box(
          Modifier.fillMaxSize().cloudy(
            sky = sky,
            radius = current.pxToDp(),
            fallback = BlurFallback.CpuBlur,
            onStateChanged = { if (it is CloudyState.Success) blurredRadius = current },
          ),
        )
      }
    }

    val spreads = RADII.map { next ->
      rule.runOnIdle { radius = next }
      // The GPU blur reports the same state for every radius, so only the CPU blur can be awaited.
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        rule.waitUntil(10_000) { blurredRadius == next }
      }
      rule.waitForIdle()
      spread(rule.onNodeWithTag("sky").captureToImage().asAndroidBitmap())
    }

    for ((smaller, larger) in spreads.zipWithNext()) {
      assertTrue("radii $RADII spread the edge over $spreads px", larger > smaller * 1.3f)
    }
  }

  /** Width of the grey band around the black to white edge. */
  private fun spread(image: Bitmap): Int {
    val pixels = image.copy(Bitmap.Config.ARGB_8888, false)
    return (0 until pixels.width).count { x ->
      pixels.getPixel(x, pixels.height / 2) and 0xFF in 26..229
    }
  }

  private companion object {
    val RADII = listOf(10, 25, 60, 100)
  }
}
