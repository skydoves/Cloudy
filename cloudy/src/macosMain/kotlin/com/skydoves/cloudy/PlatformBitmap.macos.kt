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
import platform.AppKit.NSBitmapImageRep
import platform.AppKit.NSImage
import platform.CoreGraphics.CGSizeMake
import kotlin.math.roundToInt

/**
 * macOS implementation of [PlatformBitmap] that wraps macOS NSImage.
 */
@Immutable
public actual class PlatformBitmap(
  /**
   * The underlying macOS NSImage.
   */
  public val image: NSImage,
) {

  public actual val width: Int
    get() = image.size.useContents { width }.roundToInt()

  public actual val height: Int
    get() = image.size.useContents { height }.roundToInt()

  public actual val isRecyclable: Boolean
    get() = true
}

/**
 * Creates a new [PlatformBitmap] with the same dimensions as the original image.
 *
 * @return A new [PlatformBitmap] instance compatible in size with the original.
 */
public actual fun PlatformBitmap.createCompatible(): PlatformBitmap {
  val size = CGSizeMake(width.toDouble(), height.toDouble())
  val newImage = NSImage(size = size)
  return PlatformBitmap(newImage)
}

/**
 * Releases resources associated with this bitmap.
 *
 * On macOS, this function performs no action since memory management is handled by ARC.
 */
public actual fun PlatformBitmap.dispose() {
  // macOS uses ARC for memory management
}

/**
 * Wraps this [NSImage] in a [PlatformBitmap].
 *
 * @return A [PlatformBitmap] containing the current [NSImage].
 */
public fun NSImage.toPlatformBitmap(): PlatformBitmap = PlatformBitmap(this)

/**
 * Returns the underlying [NSImage] associated with this [PlatformBitmap].
 *
 * @return The native [NSImage] instance wrapped by this [PlatformBitmap].
 */
public fun PlatformBitmap.toNSImage(): NSImage = image

/**
 * Converts a Compose [ImageBitmap] to a macOS [NSImage].
 *
 * @return An [NSImage] with the same content as the [ImageBitmap], or null if conversion fails.
 */
public fun ImageBitmap.toNSImage(): NSImage? = try {
  withCGImage { image ->
    NSImage(size = CGSizeMake(width.toDouble(), height.toDouble())).apply {
      addRepresentation(NSBitmapImageRep(cGImage = image))
    }
  }
} catch (_: Exception) {
  null
}

/**
 * Converts an [NSImage] to a Compose [ImageBitmap].
 *
 * @return An [ImageBitmap] with the same content as the [NSImage], or null if conversion fails.
 */
@Suppress("UNCHECKED_CAST")
public fun NSImage.asImageBitmap(): ImageBitmap? {
  return try {
    // AppKit would choose between several bitmaps by the screens that are connected.
    val largest = representations.filterIsInstance<NSBitmapImageRep>().maxByOrNull { it.pixelsWide }
    val cgImage = largest?.CGImage
      ?: CGImageForProposedRect(null, context = null, hints = null)
      ?: return null

    // Not the size of the image, which counts points.
    val pixels = NSBitmapImageRep(cGImage = cgImage)
    val width = pixels.pixelsWide.toInt()
    val height = pixels.pixelsHigh.toInt()

    cgImage.toComposeBitmap(width, height)
  } catch (_: Exception) {
    null
  }
}
