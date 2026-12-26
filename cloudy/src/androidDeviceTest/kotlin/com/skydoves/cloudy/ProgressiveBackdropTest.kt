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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import com.skydoves.cloudy.internal.fadeMask
import com.skydoves.cloudy.internal.skyRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

internal class ProgressiveBackdropTest {

  @get:Rule
  val rule = createComposeRule()

  /** The upper half of the overlay hangs out of the sky, so its region starts halfway into the fade. */
  @Test
  fun fade_spansTheOverlay_notTheVisibleRegion() {
    val size = Size(80f, 200f)
    val region = skyRegion(IntSize(100, 100), IntSize(400, 400), Offset(0f, -100f), size)
    assertEquals(IntSize(20, 25), region.srcSize)

    val bitmap = ImageBitmap(region.srcSize.width, region.srcSize.height)
    val canvas = Canvas(bitmap)
    canvas.drawRect(0f, 0f, 20f, 25f, Paint().apply { color = Color.Black })
    val paint = Paint().apply { blendMode = BlendMode.DstIn }
    val fade = CloudyProgressive.TopToBottom(start = 0f, end = 1f, easing = LinearEasing)
    checkNotNull(fade.fadeMask(region, size))
      .applyTo(Size(20f, 25f), paint, 1f)
    canvas.drawRect(0f, 0f, 20f, 25f, paint)

    fun alpha(y: Int) = bitmap.asAndroidBitmap().getPixel(10, y) ushr 24
    assertEquals(127f, alpha(0).toFloat(), 6f)
    assertEquals(0f, alpha(24).toFloat(), 6f)
  }

  @SdkSuppress(minSdkVersion = 26) // captureToImage needs PixelCopy
  @Test
  fun edges_blurAllFourSides_ofAWideOverlay() = assertEdges(DpSize(240.dp, 90.dp))

  @SdkSuppress(minSdkVersion = 26)
  @Test
  fun edges_blurAllFourSides_ofATallOverlay() = assertEdges(DpSize(90.dp, 240.dp))

  /** The cut at the border of the sky is not an edge of the overlay. */
  @SdkSuppress(minSdkVersion = 26)
  @Test
  fun edges_spanTheOverlay_notTheVisiblePart() {
    val image = renderEdges(DpSize(240.dp, 90.dp), offsetX = (-100).dp)
    val right = with(rule.density) { 140.dp.roundToPx() }
    val height = with(rule.density) { 90.dp.roundToPx() }
    assertTrue("cut", contrast(image, INSET, height / 2) > SHARP)
    assertTrue("right", contrast(image, right - INSET, height / 2) < BLURRED)
  }

  private fun assertEdges(size: DpSize) {
    val image = renderEdges(size)
    val (width, height) = with(rule.density) { size.width.roundToPx() to size.height.roundToPx() }
    for (x in listOf(INSET, width / 2, width - INSET)) {
      for (y in listOf(INSET, height / 2, height - INSET)) {
        val contrast = contrast(image, x, y)
        if (x == width / 2 && y == height / 2) {
          assertTrue("center: $contrast", contrast > SHARP)
        } else {
          assertTrue("$x,$y of $width x $height: $contrast", contrast < BLURRED)
        }
      }
    }
  }

  private fun renderEdges(size: DpSize, offsetX: Dp = 0.dp): Bitmap {
    var state by mutableStateOf<CloudyState>(CloudyState.Nothing)
    rule.setContent {
      val sky = rememberSky()
      Box(Modifier.testTag("sky").size(260.dp).clipToBounds().sky(sky)) {
        Canvas(Modifier.fillMaxSize()) {
          drawRect(Color.White)
          for (x in 0..(this.size.width / CELL).toInt()) {
            for (y in 0..(this.size.height / CELL).toInt()) {
              if ((x + y) % 2 == 0) {
                drawRect(Color.Black, Offset(x * CELL, y * CELL), Size(CELL, CELL))
              }
            }
          }
        }
        Box(
          Modifier.offset(x = offsetX).requiredSize(size).cloudy(
            sky = sky,
            radius = 25.pxToDp(),
            // Keeps the blur opaque until the end of the fade.
            progressive = CloudyProgressive.Edges(easing = { if (it < 1f) 0f else 1f }),
            fallback = BlurFallback.CpuBlur,
            onStateChanged = { state = it },
          ),
        )
      }
    }
    rule.waitUntil(5_000) { state is CloudyState.Success }
    rule.waitForIdle()
    return rule.onNodeWithTag("sky").captureToImage().asAndroidBitmap()
      .copy(Bitmap.Config.ARGB_8888, false)
  }

  /** Difference between the lightest and the darkest pixel around ([x], [y]). */
  private fun contrast(image: Bitmap, x: Int, y: Int): Int {
    val values = (-CELL.toInt()..CELL.toInt()).flatMap { dx ->
      (-CELL.toInt()..CELL.toInt()).map { dy -> image.getPixel(x + dx, y + dy) and 0xFF }
    }
    return values.max() - values.min()
  }

  /** Fades that meet in the middle are valid input. */
  @Test
  fun edges_meetingInTheMiddle_blur() {
    var state by mutableStateOf<CloudyState>(CloudyState.Nothing)
    rule.setContent {
      val sky = rememberSky()
      Box(Modifier.size(200.dp).sky(sky)) {
        Box(Modifier.fillMaxSize().background(Color.Red))
        Box(
          Modifier.size(100.dp).cloudy(
            sky = sky,
            radius = 20.pxToDp(),
            progressive = CloudyProgressive.Edges(fadeDistance = 0.5f),
            fallback = BlurFallback.CpuBlur,
            onStateChanged = { state = it },
          ),
        )
      }
    }
    rule.waitUntil(5_000) { state is CloudyState.Success || state is CloudyState.Error }
    assertTrue("$state", state is CloudyState.Success)
  }

  private companion object {
    const val CELL = 6f
    const val INSET = 14
    const val SHARP = 200
    const val BLURRED = 60
  }
}
