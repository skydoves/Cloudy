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
import androidx.compose.runtime.Composable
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
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** A radius must blur as much where the CPU blurs a reduced capture as it does on the GPU. */
@SdkSuppress(minSdkVersion = 26) // captureToImage needs PixelCopy
internal class BackdropRadiusTest {

  @get:Rule
  val rule = createComposeRule()

  private var radius by mutableStateOf(0)
  private var blurredRadius by mutableStateOf(0)

  @Test
  fun radius_blursLikeRenderEffect() {
    assertBlursLikeRenderEffect(listOf(10, 25, 39, 40, 60, 100, 127, 128, 200)) {
      val sky = rememberSky()
      Box(Modifier.testTag("blurred").size(SCENE.pxToDp()).sky(sky)) {
        Edge()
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
  }

  @Test
  fun contentRadius_blursLikeRenderEffect() {
    assertBlursLikeRenderEffect(listOf(5, 6, 7, 12, 13, 25, 39, 40, 60, 100, 127, 128, 200)) {
      val current = radius
      Box(
        Modifier.testTag("blurred").size(SCENE.pxToDp()).cloudy(
          radius = current.pxToDp(),
          onStateChanged = { if (it is CloudyState.Success) blurredRadius = current },
        ),
      ) {
        Edge()
      }
    }
  }

  private fun assertBlursLikeRenderEffect(radii: List<Int>, content: @Composable () -> Unit) {
    radius = radii.first()
    rule.setContent(content)
    val images = radii.map { next ->
      rule.runOnIdle { radius = next }
      // The GPU blur reports the same state for every radius, so only the CPU blur can be awaited.
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        rule.waitUntil(10_000) { blurredRadius == next }
      }
      rule.waitForIdle()
      rule.onNodeWithTag("blurred").captureToImage().asAndroidBitmap()
        .copy(Bitmap.Config.ARGB_8888, false)
    }

    val middle = images.first().width / 2f
    val edges = images.map { it.countInMiddleRow(0..127).toFloat() }
    for (edge in edges) {
      assertEquals("radii $radii moved the edge from $middle to $edges", middle, edge, 2f)
    }

    // Width of the grey band around the black to white edge.
    val spreads = images.map { it.countInMiddleRow(26..229) }

    val expected = radii.map { 2 * TENTH_QUANTILE * (0.57735f * it + 0.5f) }
    for ((actual, gaussian) in spreads.zip(expected)) {
      assertEquals(
        "radii $radii spread the edge over $spreads px, not $expected",
        gaussian,
        actual.toFloat(),
        2f + gaussian * 0.06f,
      )
    }
  }

  @Composable
  private fun Edge() = Canvas(Modifier.fillMaxSize()) {
    drawRect(Color.Black)
    drawRect(Color.White, topLeft = Offset(size.width / 2, 0f))
  }

  private fun Bitmap.countInMiddleRow(levels: IntRange): Int =
    (0 until width).count { x -> getPixel(x, height / 2) and 0xFF in levels }

  private companion object {
    /**
     * Pixels, so that the widest blur fits on a screen of any density. Not a multiple of 16, the
     * largest block one blurred pixel stands for.
     */
    const val SCENE = 410

    /** Sigmas between the middle of a blurred edge and where it reaches 10%. */
    const val TENTH_QUANTILE = 1.2816f
  }
}
