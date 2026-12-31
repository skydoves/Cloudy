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

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ImageInfo
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGBitmapContextGetData
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextClearRect
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRef
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Big
import kotlin.math.roundToInt

private inline fun <T> withBitmapContext(
  width: Int,
  height: Int,
  release: (CGContextRef) -> Unit,
  block: (CGContextRef, CPointer<ByteVar>) -> T?,
): T? {
  if (width <= 0 || height <= 0 || width > Int.MAX_VALUE / 4 / height) return null
  val space = CGColorSpaceCreateDeviceRGB() ?: return null
  val context = try {
    CGBitmapContextCreate(
      data = null,
      width = width.toULong(),
      height = height.toULong(),
      bitsPerComponent = 8u,
      bytesPerRow = (width * 4).toULong(),
      space = space,
      bitmapInfo = CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value or kCGBitmapByteOrder32Big,
    )
  } finally {
    CGColorSpaceRelease(space)
  } ?: return null
  return try {
    val data = CGBitmapContextGetData(context) ?: return null
    block(context, data.reinterpret())
  } finally {
    release(context)
  }
}

internal fun <T> ImageBitmap.withCGImage(
  snapshot: (CGContextRef) -> CGImageRef? = ::CGBitmapContextCreateImage,
  release: (CGContextRef) -> Unit = ::CGContextRelease,
  convert: (CGImageRef) -> T,
): T? = withBitmapContext(width, height, release) { context, pixels ->
  val map = toPixelMap()
  var offset = 0
  for (y in 0 until height) {
    for (x in 0 until width) {
      val color = map[x, y]
      val alpha = color.alpha * 255f
      pixels[offset++] = (color.red * alpha).roundToInt().toByte()
      pixels[offset++] = (color.green * alpha).roundToInt().toByte()
      pixels[offset++] = (color.blue * alpha).roundToInt().toByte()
      pixels[offset++] = alpha.roundToInt().toByte()
    }
  }
  val image = snapshot(context) ?: return@withBitmapContext null
  try {
    convert(image)
  } finally {
    CGImageRelease(image)
  }
}

internal fun CGImageRef.toComposeBitmap(width: Int, height: Int): ImageBitmap? =
  withBitmapContext(width, height, ::CGContextRelease) { context, pixels ->
    val rect = CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble())
    CGContextClearRect(context, rect)
    CGContextDrawImage(context, rect, this)
    val bgra = ByteArray(width * height * 4)
    for (i in bgra.indices step 4) {
      bgra[i] = pixels[i + 2]
      bgra[i + 1] = pixels[i + 1]
      bgra[i + 2] = pixels[i]
      bgra[i + 3] = pixels[i + 3]
    }
    buildComposeBitmap { it.installPixels(ImageInfo.makeN32Premul(width, height), bgra, width * 4) }
  }

internal inline fun buildComposeBitmap(install: (Bitmap) -> Boolean): ImageBitmap? {
  val bitmap = Bitmap()
  var transferred = false
  try {
    if (!install(bitmap)) return null
    return bitmap.asComposeImageBitmap().also { transferred = true }
  } finally {
    if (!transferred) bitmap.close()
  }
}
