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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

/** Overlays inside the sky with a layer (`clip`, `graphicsLayer`) in between. */
@SdkSuppress(minSdkVersion = 26) // captureToImage needs PixelCopy for windows
internal class LayeredOverlayTest {

  @get:Rule
  val rule = createComposeRule()

  private lateinit var sky: Sky
  private var base by mutableStateOf(Color.Red)

  @Composable
  private fun Backdrop() {
    Canvas(Modifier.fillMaxSize()) {
      drawRect(base)
      drawRect(Color.Black, Offset(0f, 0f), Size(size.width, size.height / 2))
    }
  }

  @Composable
  private fun Inside(card: Modifier) {
    sky = rememberSky()
    Box(Modifier.testTag("root").size(240.dp).sky(sky), Alignment.Center) {
      Backdrop()
      Box(
        card.size(
          120.dp,
          80.dp,
        ).cloudy(sky = sky, radius = 20.pxToDp(), fallback = BlurFallback.CpuBlur),
      )
    }
  }

  private fun redAt(yFraction: Float): Int {
    val image = rule.onNodeWithTag("root").captureToImage().asAndroidBitmap()
    return android.graphics.Color.red(
      image.getPixel(image.width / 2, (image.height * yFraction).toInt()),
    )
  }

  /** The overlay's own output must reach the screen, yet stay out of the capture it blurs. */
  @Test
  fun layerInBetween_blursAndFollowsContent() {
    rule.setContent { Inside(Modifier.clip(RoundedCornerShape(16.dp))) }
    rule.waitForIdle()
    assertBlurFollowsContent()
  }

  @Test
  fun twoLayersInBetween_blurAndFollowContent() {
    rule.setContent {
      sky = rememberSky()
      Box(Modifier.testTag("root").size(240.dp).sky(sky), Alignment.Center) {
        Backdrop()
        Box(Modifier.graphicsLayer { alpha = 0.999f }) {
          Box(
            Modifier.clip(RoundedCornerShape(16.dp)).size(120.dp, 80.dp)
              .cloudy(sky = sky, radius = 20.pxToDp(), fallback = BlurFallback.CpuBlur),
          )
        }
      }
    }
    rule.waitForIdle()
    assertBlurFollowsContent()
  }

  /** A translucent tint piles up frame after frame if the overlay samples itself. */
  @Test
  fun layerInBetween_doesNotSampleItself() {
    rule.setContent {
      sky = rememberSky()
      Box(Modifier.testTag("root").size(240.dp).sky(sky), Alignment.Center) {
        Backdrop()
        Box(
          Modifier.clip(RoundedCornerShape(16.dp)).size(120.dp, 80.dp)
            .cloudy(
              sky = sky,
              radius = 20.pxToDp(),
              tint = Color.White.copy(alpha = 0.3f),
              fallback = BlurFallback.CpuBlur,
            ),
        )
      }
    }
    rule.waitForIdle()
    val first = redAt(0.45f)
    repeat(10) {
      rule.runOnIdle { sky.invalidate() }
      rule.waitForIdle()
    }
    assertTrue("$first then ${redAt(0.45f)}", abs(redAt(0.45f) - first) <= 2)
  }

  /** A dp corner makes the shape read the density while the overlay's layer records. */
  @Test
  fun layerInBetween_supportsShapesInDp() {
    rule.setContent {
      sky = rememberSky()
      Box(Modifier.testTag("root").size(240.dp).sky(sky), Alignment.Center) {
        Backdrop()
        Box(
          Modifier.graphicsLayer { alpha = 0.999f }.size(120.dp, 80.dp)
            .cloudy(
              sky = sky,
              radius = 20.pxToDp(),
              shape = RoundedCornerShape(32.dp),
              fallback = BlurFallback.CpuBlur,
            ),
        )
      }
    }
    rule.waitForIdle()
    assertBlurFollowsContent()
  }

  private fun assertBlurFollowsContent() {
    val edge = redAt(0.5f)
    assertTrue("the edge is blurred: $edge", abs(edge - 128) < 40)
    assertTrue("red shows below the edge: ${redAt(0.65f)}", redAt(0.65f) > 200)
    base = Color.Blue
    rule.runOnIdle { sky.invalidate() }
    rule.waitForIdle()
    assertTrue("the overlay follows the content: ${redAt(0.65f)}", redAt(0.65f) < 40)
  }
}
