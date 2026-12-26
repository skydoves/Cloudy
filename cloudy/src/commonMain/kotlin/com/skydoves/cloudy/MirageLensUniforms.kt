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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/**
 * The uniforms of a shader that draws in the shape of a lens. Extend it for a shader of your own.
 *
 * The lens covers the whole node unless [lensCenter] and [lensSize] are set: their defaults are replaced
 * by the center and the size of the node in every draw.
 *
 * @property lensCenter the center of the lens in local px. Default [Offset.Unspecified], the center of the
 *   node. Feed it a pointer position for a lens that follows a finger.
 * @property lensSize the size of the lens in px. Default [Size.Unspecified], the size of the node.
 * @property cornerRadius the corner radius of the lens in px. Default `50`.
 * @property lightDir the direction to the light, of any length. Default `(-1, -1)`.
 */
@ExperimentalMirage
public abstract class MirageLensUniforms : ShaderUniforms() {
  public val lensCenter: UniformOffset by uniform(Offset.Unspecified)
  public val lensSize: UniformSize by uniform(Size.Unspecified)
  public val cornerRadius: UniformFloat by uniform(50f)
  public val lightDir: UniformOffset by uniform(Offset(-1f, -1f))
}
