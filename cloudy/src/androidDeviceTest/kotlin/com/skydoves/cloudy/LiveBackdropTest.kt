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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.window.Popup
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

/**
 * Which overlays sample the live sky layer, and that every arrangement survives the full-tree walk of
 * `captureToImage` (issue #112). A cycle kills the instrumentation process.
 */
@SdkSuppress(minSdkVersion = 31)
internal class LiveBackdropTest {

  @get:Rule
  val rule = createComposeRule()

  private lateinit var sky: Sky
  private var base by mutableStateOf(Color.Red)

  private fun sampledLive() = sky.snapshots.sampledLive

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
      Box(card.size(120.dp, 80.dp).cloudy(sky = sky, radius = 20.pxToDp()))
    }
  }

  private fun capture() {
    rule.waitForIdle()
    repeat(2) {
      rule.onNodeWithTag("root").captureToImage()
      rule.runOnIdle { sky.invalidate() }
      rule.waitForIdle()
    }
  }

  /** Red level at the bottom of the card, which must follow the backdrop. */
  private fun redAt(yFraction: Float): Int {
    val image = rule.onNodeWithTag("root").captureToImage().asAndroidBitmap()
    return android.graphics.Color.red(
      image.getPixel(image.width / 2, (image.height * yFraction).toInt()),
    )
  }

  @Test
  fun inline_isLive_blursAndFollowsContent() {
    rule.setContent { Inside(Modifier) }
    capture()
    assertTrue(sampledLive())
    val edge = redAt(0.5f)
    assertTrue("the edge is blurred: $edge", abs(edge - 128) < 40)
    assertTrue("the overlay's far end is still red", redAt(0.65f) > 200)
    base = Color.Blue
    rule.runOnIdle { sky.invalidate() }
    rule.waitForIdle()
    assertTrue("the overlay follows the content", redAt(0.65f) < 40)
  }

  /** The order that avoids the capture: the clip sits below the overlay, not above it. */
  @Test
  fun clipAfterCloudy_isLiveAndBlurred() {
    val shape = RoundedCornerShape(16.dp)
    rule.setContent {
      sky = rememberSky()
      Box(Modifier.testTag("root").size(240.dp).sky(sky), Alignment.Center) {
        Backdrop()
        Box(
          Modifier.size(
            120.dp,
            80.dp,
          ).cloudy(sky = sky, radius = 20.pxToDp(), shape = shape).clip(shape),
        )
      }
    }
    capture()
    assertTrue(sampledLive())
    val edge = redAt(0.5f)
    assertTrue("the edge is blurred: $edge", abs(edge - 128) < 40)
  }

  @Test
  fun layerInBetween_isNotLive() {
    rule.setContent { Inside(Modifier.clip(RoundedCornerShape(16.dp))) }
    capture()
    assertFalse(sampledLive())
  }

  @Test
  fun siblingOfSky_isLive_evenWhenClipped() {
    rule.setContent {
      sky = rememberSky()
      Box(Modifier.testTag("root").size(240.dp), Alignment.Center) {
        Box(Modifier.fillMaxSize().sky(sky)) { Backdrop() }
        Box(
          Modifier.clip(
            RoundedCornerShape(16.dp),
          ).size(120.dp, 80.dp).cloudy(sky = sky, radius = 20.pxToDp()),
        )
      }
    }
    capture()
    assertTrue(sampledLive())
  }

  @Test
  fun layerAddedAndRemovedAtRuntime() {
    var layered by mutableStateOf(false)
    rule.setContent { Inside(if (layered) Modifier.graphicsLayer { alpha = 0.9f } else Modifier) }
    repeat(3) {
      capture()
      layered = !layered
    }
    capture()
  }

  /** The recorder moves from beside the overlay to around it while the overlay still holds the live layer. */
  @Test
  fun recorderMovesAroundOverlay() {
    var outer by mutableStateOf(false)
    rule.setContent {
      sky = rememberSky()
      Box(
        Modifier.testTag("root").size(240.dp).then(if (outer) Modifier.sky(sky) else Modifier),
        Alignment.Center,
      ) {
        Box(Modifier.fillMaxSize().then(if (outer) Modifier else Modifier.sky(sky))) { Backdrop() }
        Box(
          Modifier.clip(
            RoundedCornerShape(16.dp),
          ).size(120.dp, 80.dp).cloudy(sky = sky, radius = 20.pxToDp()),
        )
      }
    }
    repeat(4) {
      capture()
      outer = !outer
    }
    capture()
  }

  /** Two skies whose overlays sit inside each other's content. */
  @Test
  fun nestedSkies() {
    lateinit var inner: Sky

    @Composable
    fun BoxScope.card(target: Sky, align: Alignment) =
      Box(Modifier.align(align).size(100.dp, 60.dp).cloudy(sky = target, radius = 20.pxToDp()))
    rule.setContent {
      sky = rememberSky()
      inner = rememberSky()
      Box(Modifier.testTag("root").size(240.dp).sky(sky)) {
        Box(Modifier.size(200.dp).sky(inner)) {
          Backdrop()
          card(sky, Alignment.TopStart)
          card(inner, Alignment.CenterStart)
        }
        card(inner, Alignment.TopEnd)
        card(sky, Alignment.BottomEnd)
      }
    }
    repeat(3) {
      capture()
      rule.runOnIdle { inner.invalidate() }
    }
    capture()
  }

  @Test
  fun overlayInAnotherWindow_isNotLive() {
    var shown by mutableIntStateOf(1)
    rule.setContent {
      sky = rememberSky()
      Box(Modifier.testTag("root").size(240.dp).background(Color.White)) {
        Box(Modifier.fillMaxSize().sky(sky)) { Backdrop() }
        if (shown > 0) {
          Popup { Box(Modifier.size(120.dp, 80.dp).cloudy(sky = sky, radius = 20.pxToDp())) }
        }
      }
    }
    capture()
    assertFalse(sampledLive())
    shown = 0
    capture()
  }
}
