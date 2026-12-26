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
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.UniformFloat

/**
 * The parameters of [CloudyShaders.Mosaic].
 *
 * @property amount the strength, from `0` for the plain backdrop to `1`. Below `1` the backdrop shows through.
 * @property cellSize the width and height of one cell in dp. Default `24`. Text stays readable when the cells
 *   are smaller than its letters.
 */
@ExperimentalMirage
public class MosaicUniforms : ShaderUniforms() {
  public val amount: UniformFloat by uniform(1f)
  public val cellSize: UniformFloat by uniform(24f)

  /** Sets [cellSize]. */
  public fun cellSize(size: Dp) {
    cellSize(size.value)
  }
}
