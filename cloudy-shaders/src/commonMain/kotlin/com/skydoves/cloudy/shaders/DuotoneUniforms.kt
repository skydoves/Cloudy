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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.UniformColor
import com.skydoves.cloudy.UniformFloat

/**
 * The parameters of [CloudyTextures.Duotone].
 *
 * @property amount the strength, from `0` for the plain backdrop to `1`. Values outside that range count as its
 *   nearest end.
 * @property shadow the color that black turns into. Its alpha is ignored. Default a deep indigo.
 * @property highlight the color that white turns into. Its alpha is ignored. Default a warm cream.
 */
@ExperimentalMirage
public class DuotoneUniforms : ShaderUniforms() {
  public val amount: UniformFloat by uniform(1f)
  public val shadow: UniformColor by uniformColor(Color(0xFF1B1B3A))
  public val highlight: UniformColor by uniformColor(Color(0xFFFFE8C7))
}

/** The colors of [CloudyTextures.Duotone] as a matrix. Its last column is in `0..255`. */
internal fun duotoneMatrix(shadow: Color, highlight: Color, amount: Float): ColorMatrix {
  // The shader gets its colors in sRGB too.
  val (fromRed, fromGreen, fromBlue) = shadow.convert(ColorSpaces.Srgb)
  val (toRed, toGreen, toBlue) = highlight.convert(ColorSpaces.Srgb)
  val from = floatArrayOf(fromRed, fromGreen, fromBlue)
  val to = floatArrayOf(toRed, toGreen, toBlue)
  // The same limits as in the shader. Comparing with NaN is false.
  val strength = if (amount < 1f) amount.coerceAtLeast(0f) else 1f
  val matrix = ColorMatrix()
  for (channel in 0..2) {
    val ramp = (to[channel] - from[channel]) * strength
    matrix[channel, 0] = ramp * 0.2126f
    matrix[channel, 1] = ramp * 0.7152f
    matrix[channel, 2] = ramp * 0.0722f
    matrix[channel, channel] += 1f - strength
    matrix[channel, 4] = from[channel] * strength * 255f
  }
  return matrix
}
