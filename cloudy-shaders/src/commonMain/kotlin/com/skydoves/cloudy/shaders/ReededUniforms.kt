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
 * The parameters of [CloudyTextures.Reeded].
 *
 * @property amount the strength, from `0` for the plain backdrop to `1`. Animate it to fade the glass in.
 * @property ribWidth the width of one rib in dp. Default `24`.
 * @property angle how far the ribs are turned clockwise, in degrees. They are vertical at `0`, the default.
 * @property refraction how far a rib shifts the backdrop at its edges, in rib widths. Default `1.6`.
 * @property softness how far the backdrop is spread within a rib, in dp. Default `12`.
 * @property shading the strength of the dark groove and the bright line of each rib. Default `0.35`.
 */
@ExperimentalMirage
public class ReededUniforms : ShaderUniforms() {
  public val amount: UniformFloat by uniform(1f)
  public val ribWidth: UniformFloat by uniform(24f)
  public val angle: UniformFloat by uniform(0f)
  public val refraction: UniformFloat by uniform(1.6f)
  public val softness: UniformFloat by uniform(12f)
  public val shading: UniformFloat by uniform(0.35f)

  /** Sets [ribWidth]. */
  public fun ribWidth(width: Dp) {
    ribWidth(width.value)
  }

  /** Sets [softness]. */
  public fun softness(distance: Dp) {
    softness(distance.value)
  }
}
