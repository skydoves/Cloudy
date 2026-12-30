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
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.UIKit.UIColor
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageOrientation
import platform.UIKit.UIRectFill
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** A camera stores a portrait photo as a landscape one plus the turn that makes it upright. */
internal class UIImageOrientationTest {

  @Test
  fun aTurnedImage_isConvertedUpright() {
    val stored = assertNotNull(redThenBlue().CGImage)
    val photo = UIImage.imageWithCGImage(stored, 1.0, UIImageOrientation.UIImageOrientationRight)

    val pixels = assertNotNull(photo.asImageBitmap()).toPixelMap()

    assertEquals(30 to 40, pixels.width to pixels.height)
    // A quarter turn clockwise brings the left edge to the top.
    assertEquals(Color.Red, pixels[15, 5])
    assertEquals(Color.Blue, pixels[15, 35])
  }

  @Test
  fun anUprightImage_keepsItsPixels() {
    val pixels = assertNotNull(redThenBlue().asImageBitmap()).toPixelMap()
    assertEquals(40 to 30, pixels.width to pixels.height)
    assertEquals(Color.Red, pixels[5, 15])
    assertEquals(Color.Blue, pixels[35, 15])
  }

  /** 40x30 pixels, red on the left half and blue on the right one. */
  private fun redThenBlue(): UIImage {
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(40.0, 30.0), true, 1.0)
    UIColor.redColor.setFill()
    UIRectFill(CGRectMake(0.0, 0.0, 20.0, 30.0))
    UIColor.blueColor.setFill()
    UIRectFill(CGRectMake(20.0, 0.0, 20.0, 30.0))
    val image = UIGraphicsGetImageFromCurrentImageContext()
    UIGraphicsEndImageContext()
    return assertNotNull(image)
  }
}
