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
@file:OptIn(ExperimentalForeignApi::class)

package com.skydoves.cloudy

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AppKit.NSBitmapImageRep
import platform.AppKit.NSImage
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGContextFillRect
import platform.CoreGraphics.CGContextSetRGBFillColor
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The size of an image counts points, of which an image for a Retina display has half as many as pixels. */
internal class NSImageConversionTest {

  @Test
  fun aRetinaImage_keepsAllItsPixels() {
    val image = NSImage(size = CGSizeMake(4.0, 4.0))
    image.addRepresentation(NSBitmapImageRep(cGImage = redThenBlue()))
    assertRedThenBlue(image)
  }

  @Test
  fun theLargestOfSeveralBitmaps_isConverted() {
    val image = NSImage(size = CGSizeMake(4.0, 4.0))
    for (pixels in listOf(4, 8, 6)) {
      image.addRepresentation(NSBitmapImageRep(cGImage = redThenBlue(pixels)))
    }
    assertRedThenBlue(image)
  }

  @Test
  fun anImageMadeOfACGImage_isConverted() {
    assertRedThenBlue(NSImage(cGImage = redThenBlue(), size = CGSizeMake(4.0, 4.0)))
  }

  private fun assertRedThenBlue(image: NSImage) {
    val pixels = assertNotNull(image.asImageBitmap()).toPixelMap()
    assertEquals(8 to 8, pixels.width to pixels.height)
    assertEquals(Color.Red, pixels[3, 4])
    assertEquals(Color.Blue, pixels[4, 4])
  }

  /** A square of [size] pixels, red on the left half and blue on the right one. */
  private fun redThenBlue(size: Int = 8): CGImageRef {
    val half = size / 2.0
    val context = CGBitmapContextCreate(
      data = null,
      width = size.toULong(),
      height = size.toULong(),
      bitsPerComponent = 8u,
      bytesPerRow = 0u,
      space = CGColorSpaceCreateDeviceRGB(),
      bitmapInfo = CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value,
    )
    CGContextSetRGBFillColor(context, 1.0, 0.0, 0.0, 1.0)
    CGContextFillRect(context, CGRectMake(0.0, 0.0, half, size.toDouble()))
    CGContextSetRGBFillColor(context, 0.0, 0.0, 1.0, 1.0)
    CGContextFillRect(context, CGRectMake(half, 0.0, half, size.toDouble()))
    return assertNotNull(CGBitmapContextCreateImage(context))
  }
}
