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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
    checkNotNull(CloudyProgressive.TopToBottom(start = 0f, end = 1f).fadeMask(region, size.height))
      .applyTo(Size(20f, 25f), paint, 1f)
    canvas.drawRect(0f, 0f, 20f, 25f, paint)

    fun alpha(y: Int) = bitmap.asAndroidBitmap().getPixel(10, y) ushr 24
    assertEquals(127f, alpha(0).toFloat(), 6f)
    assertEquals(0f, alpha(24).toFloat(), 6f)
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
            radius = 20,
            progressive = CloudyProgressive.Edges(fadeDistance = 0.5f),
            cpuBlurEnabled = true,
            onStateChanged = { state = it },
          ),
        )
      }
    }
    rule.waitUntil(5_000) { state is CloudyState.Success || state is CloudyState.Error }
    assertTrue("$state", state is CloudyState.Success)
  }
}
