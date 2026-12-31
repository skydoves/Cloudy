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
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.skydoves.cloudy

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toPixelMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

internal class AppleBitmapTest {
  @Test
  fun failedSnapshotReleasesContext() {
    var releases = 0
    val result = ImageBitmap(1, 1).withCGImage(
      snapshot = { null },
      release = {
        releases++
        platform.CoreGraphics.CGContextRelease(it)
      },
    ) { error("Unexpected image") }
    assertNull(result)
    assertEquals(1, releases)
  }

  @Test
  fun translucentComponentsSurviveRoundTrip() {
    val image = ImageBitmap(3, 1)
    val paint = Paint().apply { color = Color(0x80402010) }
    val canvas = Canvas(image)
    canvas.drawRect(0f, 0f, 1f, 1f, paint)
    paint.color = Color.Blue
    canvas.drawRect(1f, 0f, 2f, 1f, paint)
    val copy = assertNotNull(assertNotNull(image.toUIImage()).asImageBitmap())
    val pixels = copy.toPixelMap()
    assertEquals(Color(0x80402010), pixels[0, 0])
    assertEquals(Color.Blue, pixels[1, 0])
    assertEquals(Color.Transparent, pixels[2, 0])
  }
}
