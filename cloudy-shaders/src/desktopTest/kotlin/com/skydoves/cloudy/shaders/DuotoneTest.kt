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
package com.skydoves.cloudy.shaders

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.unit.Density
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.mirage
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** Android 6 to 9 draws the matrix, every other platform the shader. Both have to give the same colors. */
internal class DuotoneTest {

  private val dark = Color(0xFF203A80)
  private val bright = Color(0xFFFFB070)

  @Test
  fun theMatrixGivesTheColorsOfTheShader() {
    for (amount in listOf(-0.5f, 0f, 0.4f, 1f, 1.5f, Float.NaN)) compare(dark, bright, amount)
  }

  @Test
  fun theMatrixTreatsUnusualColorsAsTheShaderDoes() {
    compare(dark.copy(alpha = 0.5f), bright.copy(alpha = 0.2f), 1f)
    compare(dark.convert(ColorSpaces.LinearSrgb), bright.convert(ColorSpaces.DisplayP3), 1f)
  }

  private fun compare(dark: Color, bright: Color, amount: Float) {
    val shader = render(COLUMNS, ROWS, Density(1f)) {
      Canvas(
        Modifier.fillMaxSize().mirage {
          filter(CloudyTextures.Duotone) {
            amount(amount)
            shadow(dark)
            highlight(bright)
          }
        },
      ) { colors().forEach { (at, color) -> drawRect(color, at, Size(1f, 1f)) } }
    }.pixels()
    val matrix = ColorFilter.colorMatrix(duotoneMatrix(dark, bright, amount))
    val filtered = render(COLUMNS, ROWS, Density(1f)) {
      Canvas(Modifier.fillMaxSize()) {
        colors().forEach { (at, color) ->
          drawRect(color, at, Size(1f, 1f), colorFilter = matrix)
        }
      }
    }.pixels()
    val off = shader.indices.maxOf { i ->
      // The alpha of a pixel limits how exactly it can hold a color.
      listOf(24, 16, 8, 0).maxOf {
        val alpha = (shader[i] ushr 24) / 255f
        val step = abs((shader[i] ushr it and 0xFF) - (filtered[i] ushr it and 0xFF))
        if (it == 24) step.toFloat() else step * alpha
      }
    }
    assertTrue(off <= 2f, "with $dark, $bright and amount $amount the colors are $off apart")
  }

  /** Every mix of a few channel values, in the upper half opaque and in the lower half translucent. */
  private fun colors(): List<Pair<Offset, Color>> = List(COLUMNS * ROWS) { i ->
    val x = i % COLUMNS
    val y = i / COLUMNS
    val alpha = if (y < ROWS / 2) 1f else 0.5f
    val color = Color(x % 5 / 4f, x / 5 / 4f, y % (ROWS / 2) / (ROWS / 2 - 1f), alpha)
    Offset(x.toFloat(), y.toFloat()) to color
  }

  private companion object {
    const val COLUMNS = 25
    const val ROWS = 10
  }
}
