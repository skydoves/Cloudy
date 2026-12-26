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
import android.os.Build
import android.os.Process
import com.skydoves.cloudy.internals.render.RenderScriptToolkit
import com.skydoves.cloudy.internals.render.iterativeBlur
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random

/** Pins the pixels produced by the native CPU blur. */
internal class RenderScriptToolkitTest {

  @Test
  fun blurMatchesReferenceGaussian() {
    for ((width, height) in SIZES) {
      val input = noise(width, height)
      val inputBytes = input.bytes()
      for (radius in RADII) {
        val expected = referenceBlur(inputBytes, width, height, radius)
        val actual = blurred(input, radius).bytes()
        val worst = expected.indices.maxOf { abs(expected[it] - (actual[it].toInt() and 0xFF)) }
        assertTrue("${width}x$height r=$radius differs by $worst", worst <= REFERENCE_TOLERANCE)
      }
    }
  }

  // Exact values depend on which SIMD kernel runs, so they are only recorded for one ABI.
  @Test
  fun blurIsBitExactOnArm64() {
    assumeTrue(Process.is64Bit() && Build.SUPPORTED_ABIS.first() == "arm64-v8a")
    val actual = SIZES.map { (width, height) ->
      val crc = CRC32()
      for (radius in RADII) crc.update(blurred(noise(width, height), radius).bytes())
      "${width}x$height:${crc.value.toString(16)}"
    }
    assertEquals(ARM64_CHECKSUMS, actual)
  }

  @Test
  fun backgroundBlurEqualsBlurOfTheCroppedBitmap() {
    val source = noise(131, 97)
    for (crop in CROPS) {
      val cropped = Bitmap.createBitmap(source, crop.x, crop.y, crop.width, crop.height)
      for (radius in RADII) {
        val output = Bitmap.createBitmap(crop.width, crop.height, Bitmap.Config.ARGB_8888)
        val success = RenderScriptToolkit.backgroundBlur(
          srcBitmap = source,
          dstBitmap = output,
          cropX = crop.x,
          cropY = crop.y,
          radius = radius.toFloat(),
        )
        assertTrue("$crop r=$radius failed", success)
        assertArrayEquals("$crop r=$radius", blurred(cropped, radius).bytes(), output.bytes())
      }
    }
  }

  @Test
  fun reducedBackgroundBlurEqualsBlurOfTheAveragedBitmap() {
    val source = noise(131, 97)
    for (crop in CROPS) {
      val cropped = Bitmap.createBitmap(source, crop.x, crop.y, crop.width, crop.height)
      for (reduce in listOf(2, 4)) {
        val averaged = averaged(cropped, reduce)
        val output = Bitmap.createBitmap(averaged.width, averaged.height, Bitmap.Config.ARGB_8888)
        val success = RenderScriptToolkit.backgroundBlur(
          srcBitmap = source,
          dstBitmap = output,
          cropX = crop.x,
          cropY = crop.y,
          radius = 4f,
          cropWidth = crop.width,
          cropHeight = crop.height,
          reduce = reduce,
        )
        assertTrue("$crop reduce=$reduce failed", success)
        assertArrayEquals("$crop reduce=$reduce", blurred(averaged, 4).bytes(), output.bytes())
      }
    }
  }

  /** Blocks at the right and bottom edge average only the pixels inside the bitmap. */
  private fun averaged(input: Bitmap, reduce: Int): Bitmap {
    val bytes = input.bytes()
    val width = (input.width + reduce - 1) / reduce
    val height = (input.height + reduce - 1) / reduce
    val result = ByteArray(width * height * 4) { index ->
      val left = index / 4 % width * reduce
      val top = index / 4 / width * reduce
      val block = (top until minOf(top + reduce, input.height)).flatMap { y ->
        (left until minOf(left + reduce, input.width)).map { x ->
          bytes[(y * input.width + x) * 4 + index % 4].toInt() and 0xFF
        }
      }
      ((block.sum() + block.size / 2) / block.size).toByte()
    }
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      .apply { copyPixelsFromBuffer(ByteBuffer.wrap(result)) }
  }

  @Test
  fun backgroundBlurRejectsAnOutputThatDoesNotFitTheReducedRegion() {
    val source = noise(64, 48)
    val output = Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)
    for ((width, height, reduce) in listOf(
      Triple(64, 48, 2),
      Triple(65, 48, 4),
      Triple(60, 48, 4),
      Triple(16, 12, 0),
      Triple(0, 0, 4),
      Triple(Int.MAX_VALUE, 48, 4),
    )) {
      assertFalse(
        "${width}x$height / $reduce",
        RenderScriptToolkit.backgroundBlur(source, output, 0, 0, 4f, width, height, reduce),
      )
    }
    assertArrayEquals(ByteArray(output.byteCount), output.bytes())
    assertTrue(RenderScriptToolkit.backgroundBlur(source, output, 0, 0, 4f, 61, 45, 4))
  }

  @Test
  fun iterativeBlurIsRepeatableAndMatchesSeparateBuffers() {
    val input = noise(301, 211)
    // 50 has no remainder pass, 51 and 76 end on opposite buffers.
    for (radius in listOf(50, 51, 76)) {
      var expected = if (radius % 25 == 0) input else blurred(input, radius % 25)
      repeat(radius / 25) { expected = blurred(expected, 25) }
      val expectedBytes = expected.bytes()

      repeat(10) { run ->
        val output = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
        assertTrue(iterativeBlur(input, output, radius))
        val actual = output.bytes()
        val worst = actual.indices.maxOf {
          abs((expectedBytes[it].toInt() and 0xFF) - (actual[it].toInt() and 0xFF))
        }
        assertEquals("largest channel difference, r=$radius run=$run", 0, worst)
      }
    }
  }

  @Test
  fun blurRejectsWritingOverItsInput() {
    val bitmap = noise(64, 48)
    assertThrows(IllegalArgumentException::class.java) {
      RenderScriptToolkit.blur(bitmap, bitmap, 4)
    }
  }

  @Test
  fun blurReportsBitmapsWhosePixelsCannotBeLocked() {
    val input = noise(64, 48)
    val recycled = noise(64, 48).apply { recycle() }
    assertFalse(RenderScriptToolkit.blur(input, recycled, 4))
    assertFalse(iterativeBlur(input, recycled, 50))
  }

  @Test
  fun blurRejectsAnOutputOfAnotherSize() {
    val input = noise(64, 48)
    for ((width, height) in listOf(63 to 48, 64 to 47, 65 to 48, 32 to 96)) {
      val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      assertFalse("${width}x$height", RenderScriptToolkit.blur(input, output, 4))
      assertArrayEquals(ByteArray(output.byteCount), output.bytes())
    }
  }

  @Test
  fun backgroundBlurRejectsRegionsOutsideTheSource() {
    val source = noise(64, 48)
    val output = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
    val regions =
      listOf(
        -1 to 0,
        0 to -1,
        33 to 0,
        0 to 17,
        Int.MAX_VALUE to 0,
        0 to Int.MAX_VALUE,
        Int.MIN_VALUE to 0,
      )
    for ((x, y) in regions) {
      assertFalse("($x, $y)", RenderScriptToolkit.backgroundBlur(source, output, x, y, 4f))
    }
    assertArrayEquals(ByteArray(output.byteCount), output.bytes())
    assertTrue(RenderScriptToolkit.backgroundBlur(source, output, 32, 16, 4f))
  }

  @Test
  fun blurRejectsUnsupportedFormatsAndRadii() {
    val argb = noise(64, 48)
    val output = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
    for (config in listOf(Bitmap.Config.ALPHA_8, Bitmap.Config.RGB_565)) {
      val other = Bitmap.createBitmap(64, 48, config)
      assertThrows(IllegalArgumentException::class.java) {
        RenderScriptToolkit.blur(other, output, 4)
      }
      assertThrows(IllegalArgumentException::class.java) {
        RenderScriptToolkit.blur(argb, other, 4)
      }
    }
    for (radius in listOf(0, 26)) {
      assertThrows(IllegalArgumentException::class.java) {
        RenderScriptToolkit.blur(argb, output, radius)
      }
    }
  }

  private data class Crop(val x: Int, val y: Int, val width: Int, val height: Int)

  private fun blurred(input: Bitmap, radius: Int): Bitmap {
    val output = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
    val success =
      RenderScriptToolkit.blur(inputBitmap = input, outputBitmap = output, radius = radius)
    assertTrue("${input.width}x${input.height} r=$radius failed", success)
    return output
  }

  /** Two clamped passes with the kernel's own weights: sigma = 0.4 * radius + 0.6. */
  private fun referenceBlur(input: ByteArray, width: Int, height: Int, radius: Int): IntArray {
    val sigma = 0.4 * radius + 0.6
    val raw = DoubleArray(2 * radius + 1) {
      val distance = (it - radius).toDouble()
      exp(-distance * distance / (2 * sigma * sigma))
    }
    val weights = raw.map { it / raw.sum() }
    val vertical = DoubleArray(input.size)
    for (y in 0 until height) {
      for (x in 0 until width) {
        for (c in 0..3) {
          vertical[(y * width + x) * 4 + c] = weights.indices.sumOf { i ->
            val row = (y + i - radius).coerceIn(0, height - 1)
            weights[i] * (input[(row * width + x) * 4 + c].toInt() and 0xFF)
          }
        }
      }
    }
    return IntArray(input.size) { index ->
      val y = index / 4 / width
      val x = index / 4 % width
      weights.indices.sumOf { i ->
        val column = (x + i - radius).coerceIn(0, width - 1)
        weights[i] * vertical[(y * width + column) * 4 + index % 4]
      }.toInt()
    }
  }

  private companion object {
    /** Truncation in the scalar path, rounding and 16-bit weights in the SIMD paths. */
    const val REFERENCE_TOLERANCE = 1

    val RADII = listOf(1, 4, 6, 25)

    // Below 4 pixels wide the ARM kernel is skipped; above 4096 a row is split into several tiles.
    val SIZES = listOf(1 to 1, 3 to 17, 2 to 40, 17 to 3, 37 to 29, 64 to 48, 301 to 211, 5001 to 7)

    val CROPS = listOf(
      Crop(0, 0, 131, 97),
      Crop(0, 13, 131, 41),
      Crop(7, 5, 64, 48),
      Crop(30, 11, 53, 37),
      Crop(128, 0, 3, 97),
      Crop(130, 96, 1, 1),
    )

    val ARM64_CHECKSUMS = listOf(
      "1x1:ecd33bbb",
      "3x17:10bf9741",
      "2x40:e7aaeca3",
      "17x3:1ac1ac8f",
      "37x29:159a9bc9",
      "64x48:590f7d36",
      "301x211:ea66636d",
      "5001x7:580a5d37",
    )
  }
}

internal fun noise(width: Int, height: Int): Bitmap {
  val random = Random(width * 31 + height)
  val pixels = IntArray(width * height) { random.nextInt() }
  return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

internal fun Bitmap.bytes(): ByteArray =
  ByteBuffer.allocate(byteCount).also { copyPixelsToBuffer(it) }.array()
