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
package com.skydoves.cloudy.internal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class SkyRegionTest {

  private val sky = IntSize(1083, 2402)
  private val quarter = IntSize(271, 601)

  /** The placed region must cover the whole overlay, or a sharp strip shows at its edge. */
  @Test
  fun regionCoversTheOverlay_atEveryAlignment() {
    val size = Size(341f, 203f)
    for (x in 0..(1083 - 341) step 7) {
      for (y in 0..(2402 - 203) step 31) {
        val region = skyRegion(quarter, sky, Offset(x.toFloat(), y.toFloat()), size)
        val right = region.topLeft.x + region.srcSize.width * region.upscaleX
        val bottom = region.topLeft.y + region.srcSize.height * region.upscaleY
        assertTrue(region.topLeft.x <= EPS && region.topLeft.y <= EPS, "gap at start: $x,$y")
        assertTrue(right >= size.width - EPS && bottom >= size.height - EPS, "gap at end: $x,$y")
        assertTrue(region.srcOffset.x + region.srcSize.width <= quarter.width)
        assertTrue(region.srcOffset.y + region.srcSize.height <= quarter.height)
      }
    }
  }

  /** Placing the region back must land every snapshot pixel on the sky pixel it was captured from. */
  @Test
  fun regionKeepsSubPixelAlignment() {
    val offset = Offset(30f, 41f)
    val region = skyRegion(quarter, sky, offset, Size(100f, 100f))
    assertEquals(region.srcOffset.x * region.upscaleX, offset.x + region.topLeft.x, EPS)
    assertEquals(region.srcOffset.y * region.upscaleY, offset.y + region.topLeft.y, EPS)
  }

  @Test
  fun fullResolutionIsIdentity() {
    val region = skyRegion(sky, sky, Offset(12f, 34f), Size(100f, 50f))
    assertEquals(IntOffset(12, 34), region.srcOffset)
    assertEquals(IntSize(100, 50), region.srcSize)
    assertEquals(Offset.Zero, region.topLeft)
  }

  /** A 1 px overhang (dp rounding makes these common) must not slide the backdrop by 1 px. */
  @Test
  fun overhangingOverlay_keepsTheBackdropInPlace() {
    val region = skyRegion(sky, sky, Offset(984f, -1f), Size(100f, 100f))
    assertEquals(IntOffset(984, 0), region.srcOffset)
    assertEquals(IntSize(99, 99), region.srcSize)
    assertEquals(Offset(0f, 1f), region.topLeft)
  }

  @Test
  fun overlayFullyOutsideTheSky_staysInsideTheBitmap() {
    val region = skyRegion(quarter, sky, Offset(5000f, -800f), Size(100f, 100f))
    assertEquals(271, region.srcOffset.x + region.srcSize.width)
    assertEquals(0, region.srcOffset.y)
  }

  private companion object {
    const val EPS = 1e-2f
  }
}
