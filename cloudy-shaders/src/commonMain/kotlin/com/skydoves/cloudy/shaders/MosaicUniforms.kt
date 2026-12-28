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

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.UniformFloat

/**
 * The parameters of [CloudyTextures.Mosaic].
 *
 * @property amount the strength, from `0` for the plain backdrop to `1`. Below `1` the backdrop shows through,
 *   and on Android 10 to 12L also for a moment after a rise to `1`. Values outside that range count as its
 *   nearest end.
 * @property cellSize the width and height of one cell in dp. Default `24`. Text stays readable when the cells
 *   are smaller than its letters. A size that is not above `0`, such as [Dp.Unspecified], counts as the
 *   default, and a cell is never larger than the panel. While a text scrolls fast, cells that are smaller than
 *   one of its lines change their color a lot.
 */
@ExperimentalMirage
public class MosaicUniforms : ShaderUniforms() {
  public val amount: UniformFloat by uniform(1f)
  public val cellSize: UniformFloat by uniform(DEFAULT_CELL)

  /** A radius that makes the points of the shader cover the cell. The conditions are those of the shader. */
  internal fun blur(): Dp {
    val cell = if (cellSize.value > 0f) cellSize.value else DEFAULT_CELL
    val strength = if (amount.value < 1f) amount.value.coerceAtLeast(0f) else 1f
    return (cell * strength / 4f).dp
  }

  /** Sets [cellSize]. */
  public fun cellSize(size: Dp) {
    cellSize(size.value)
  }
}
