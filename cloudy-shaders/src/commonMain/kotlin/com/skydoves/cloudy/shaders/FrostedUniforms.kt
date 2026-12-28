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
 * The parameters of [CloudyTextures.Frosted].
 *
 * @property amount the strength, from `0` for the plain backdrop to `1`. Animate it to fade the glass in.
 *   Values outside that range count as its nearest end.
 * @property softness how far the backdrop is spread, in dp. Default `24`.
 */
@ExperimentalMirage
public class FrostedUniforms : ShaderUniforms() {
  public val amount: UniformFloat by uniform(1f)
  public val softness: UniformFloat by uniform(24f)

  /** Sets [softness]. */
  public fun softness(distance: Dp) {
    softness(distance.value)
  }
}
