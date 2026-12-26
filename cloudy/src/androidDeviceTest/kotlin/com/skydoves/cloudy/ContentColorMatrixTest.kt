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
@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import com.skydoves.cloudy.internal.duotoneMatrix
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs
import android.graphics.Color as AndroidColor

/**
 * A color filter on the node's own content. API 33 runs its shader and older versions its color matrix, so
 * every version is held to the same expected colors.
 */
@SdkSuppress(minSdkVersion = 26) // captureToImage needs PixelCopy
internal class ContentColorMatrixTest {

  @get:Rule
  val rule = createComposeRule()

  @Test
  fun duotoneDrawsTheContentInItsColors() {
    var highlight by mutableStateOf(Color.Green)
    setBars(
      Modifier.mirage {
        filter(MirageShaders.Duotone) {
          shadow(Color.Blue)
          highlight(highlight)
          amount(0.8f)
        }
      },
    )
    assertBars("top") { duotoneMatrix(Color.Blue, Color.Green, 0.8f) }

    // Reading the state in the uniforms block has to redraw without a recomposition.
    highlight = Color.Red
    rule.waitForIdle()
    assertBars("top") { duotoneMatrix(Color.Blue, Color.Red, 0.8f) }
  }

  /** Both share one compiled program, which must not make them share a matrix. */
  @Test
  fun shadersWithOneKernelKeepTheirOwnMatrix() {
    // From API 33 the kernel draws, and the two matrices below differ from it on purpose.
    assumeTrue(Build.VERSION.SDK_INT < 33)
    val red = FloatArray(20).also {
      it[0] = 1f
      it[18] = 1f
    }
    val blue = FloatArray(20).also {
      it[12] = 1f
      it[18] = 1f
    }
    val top = matrixFilter("channel", red)
    val bottom = matrixFilter("channel", blue)

    setBars(Modifier.mirage { filter(top) }, Modifier.mirage { filter(bottom) })

    assertBars("top") { red }
    assertBars("bottom") { blue }
  }

  /** The filters without a matrix are left out, and the others draw in their order. */
  @Test
  fun matricesDrawInOrderAroundASkippedFilter() {
    assumeTrue(Build.VERSION.SDK_INT < 33)
    setBars(
      Modifier.mirage {
        filter(matrixFilter("invert", INVERT))
        filter(MirageShaders.ThinFilm)
        filter(matrixFilter("dim", DIM))
      },
    )
    // The other order would halve first and end up at 255 - c / 2.
    assertBars("top") { floatArrayOf(-0.5f, 0f, 0f, 0f, 127.5f) + greenAndBlue(-0.5f, 127.5f) }
  }

  @Test
  fun aMatrixDrawsOverASkyWhereTheShaderCannotRun() {
    assumeTrue(Build.VERSION.SDK_INT < 33)
    // Android 10 to 12L cannot run a shader that reads mirageTime.
    val timed = MirageShader.colorFilter(
      "timed",
      ::DuotoneUniforms,
      "half4 kernel(float2 p, half4 src) { return src * half(fract(mirageTime)); }",
      colorMatrix = { ColorMatrix(INVERT) },
    )
    rule.setContent {
      val sky = rememberSky()
      Box(Modifier.testTag("top").size(100.dp).sky(sky)) {
        Bars(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().mirage(sky = sky) { filter(timed) })
      }
    }
    assertBars("top") { INVERT }
  }

  private fun matrixFilter(name: String, matrix: FloatArray) =
    MirageShader.colorFilter(name, ::DuotoneUniforms, { ColorMatrix(matrix) }) { it }

  private fun setBars(top: Modifier, bottom: Modifier = Modifier) = rule.setContent {
    Column {
      Bars(Modifier.testTag("top").size(100.dp).then(top))
      Bars(Modifier.testTag("bottom").size(100.dp).then(bottom))
    }
  }

  @Composable
  private fun Bars(modifier: Modifier) = Box(modifier) {
    Canvas(Modifier.fillMaxSize()) {
      val width = size.width / COLORS.size
      COLORS.forEachIndexed { i, color ->
        drawRect(color, Offset(i * width, 0f), Size(width, size.height))
      }
    }
  }

  /** Compares the middle of every bar with its color put through [matrix]. */
  private fun assertBars(tag: String, matrix: () -> FloatArray) {
    val image = rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
      .copy(Bitmap.Config.ARGB_8888, false)
    COLORS.forEachIndexed { i, color ->
      val actual = image.getPixel((2 * i + 1) * image.width / (2 * COLORS.size), image.height / 2)
      val expected = matrix().applyTo(color.toArgb())
      assertTrue(
        "bar $i of $tag: expected #${Integer.toHexString(
          expected,
        )}, was #${Integer.toHexString(actual)}",
        near(actual, expected),
      )
    }
  }

  private fun FloatArray.applyTo(color: Int): Int {
    fun channel(row: Int) = (
      this[row] * AndroidColor.red(color) + this[row + 1] * AndroidColor.green(color) +
        this[row + 2] * AndroidColor.blue(color) + this[row + 3] * 255f + this[row + 4]
      ).toInt().coerceIn(0, 255)
    return AndroidColor.rgb(channel(0), channel(5), channel(10))
  }

  private fun near(a: Int, b: Int): Boolean = abs(AndroidColor.red(a) - AndroidColor.red(b)) <= 3 &&
    abs(AndroidColor.green(a) - AndroidColor.green(b)) <= 3 &&
    abs(AndroidColor.blue(a) - AndroidColor.blue(b)) <= 3

  private companion object {
    /** The green, blue and alpha rows of a matrix that scales and shifts every color channel alike. */
    fun greenAndBlue(scale: Float, offset: Float) = floatArrayOf(
      0f, scale, 0f, 0f, offset,
      0f, 0f, scale, 0f, offset,
      0f, 0f, 0f, 1f, 0f,
    )

    val INVERT = floatArrayOf(-1f, 0f, 0f, 0f, 255f) + greenAndBlue(-1f, 255f)
    val DIM = floatArrayOf(0.5f, 0f, 0f, 0f, 0f) + greenAndBlue(0.5f, 0f)
    val COLORS =
      listOf(Color.White, Color.Black, Color.Red, Color.Green, Color.Blue, Color(0xFF808080))
  }
}
