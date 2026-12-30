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

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import kotlin.math.roundToInt

/**
 * iOS implementation of [PlatformBitmap] that wraps iOS UIImage.
 */
@Immutable
public actual class PlatformBitmap(
  /**
   * The underlying iOS UIImage.
   */
  public val image: UIImage,
) {

  public actual val width: Int
    get() = (image.size.useContents { width } * image.scale).roundToInt()

  public actual val height: Int
    get() = (image.size.useContents { height } * image.scale).roundToInt()

  public actual val isRecyclable: Boolean
    get() = true // UIImage doesn't have a direct recyclable concept
}

/**
 * Creates a new `PlatformBitmap` with the same dimensions and scale as the original image.
 *
 * If image creation fails, returns a `PlatformBitmap` wrapping the original image.
 *
 * @return A new `PlatformBitmap` instance compatible in size and scale with the original.
 */
public actual fun PlatformBitmap.createCompatible(): PlatformBitmap {
  UIGraphicsBeginImageContextWithOptions(image.size, false, image.scale)
  return try {
    PlatformBitmap(UIGraphicsGetImageFromCurrentImageContext() ?: image)
  } finally {
    UIGraphicsEndImageContext()
  }
}

/**
 * Releases resources associated with this bitmap if necessary.
 *
 * On iOS, this function performs no action since memory management is handled automatically by ARC. Present for cross-platform API consistency.
 */
public actual fun PlatformBitmap.dispose() {
  // iOS uses ARC for memory management, so we don't need to manually dispose
  // This method is kept for API consistency across platforms
}

/****
 * Wraps this `UIImage` in a `PlatformBitmap`.
 *
 * @return A `PlatformBitmap` containing the current `UIImage`.
 */
public fun UIImage.toPlatformBitmap(): PlatformBitmap = PlatformBitmap(this)

/**
 * Returns the underlying UIImage associated with this PlatformBitmap.
 *
 * @return The native UIImage instance wrapped by this PlatformBitmap.
 */
public fun PlatformBitmap.toUIImage(): UIImage = image

/**
 * Converts a Compose [ImageBitmap] to an iOS [UIImage].
 *
 * This function performs a pixel-perfect conversion by extracting pixel data from the [ImageBitmap]
 * and creating a corresponding UIImage with the same dimensions and content.
 *
 * @return A [UIImage] with the same content as the [ImageBitmap], or null if conversion fails.
 */
public fun ImageBitmap.toUIImage(): UIImage? = try {
  withCGImage { UIImage.imageWithCGImage(it) }
} catch (_: Exception) {
  null
}

/**
 * Converts a `UIImage` to a Compose `ImageBitmap` by extracting pixel data from the underlying CGImage.
 *
 * This function performs a pixel-perfect conversion by extracting the raw pixel data from the UIImage's
 * CGImage representation and creating a corresponding Compose ImageBitmap.
 *
 * @return An `ImageBitmap` with the same content as the `UIImage`, or `null` if conversion fails.
 */
public fun UIImage.asImageBitmap(): ImageBitmap? {
  return try {
    val cgImage = upright().CGImage ?: return null

    val width = CGImageGetWidth(cgImage).toInt()
    val height = CGImageGetHeight(cgImage).toInt()

    cgImage.toComposeBitmap(width, height)
  } catch (_: Exception) {
    null
  }
}
