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

import androidx.compose.ui.graphics.ColorMatrix
import com.skydoves.cloudy.edsl.Shape

/**
 * A filter that brings its own values, from [MirageShader.imageFilter] or [MirageShader.colorFilter] with a
 * body. Pass it to [filter][MirageScope.filter], or as the texture of `Modifier.cloudy(sky, texture)`:
 * ```kotlin
 * fun dim(amount: () -> Float): MirageFilter =
 *   MirageShader.imageFilter { content(xy) * uniform(amount) }
 *
 * Modifier.mirage { filter(dim { 0.5f }) }
 * Modifier.cloudy(sky, texture = dim { 0.5f })
 * ```
 * On its own it draws nothing: `mirage { dim { 0.5f } }` compiles, and leaves the content as it is.
 *
 * Two filters are equal when their bodies recorded the same and their values come from the same place: the
 * same lambda, or an equal value.
 */
@ExperimentalMirage
public class MirageFilter internal constructor(
  internal val shader: FilterShader<ScopeUniforms>,
  internal val binding: SourceBinding,
  internal val shape: Shape,
) : CloudyTexture {
  override fun equals(other: Any?): Boolean = this === other ||
    (other is MirageFilter && shader == other.shader && binding == other.binding)

  override fun hashCode(): Int = shader.hashCode()

  override fun toString(): String = "MirageFilter(${shader.name})"
}

/** The matrix of a filter that brings its own values. */
internal class SourceMatrix(private val matrix: () -> ColorMatrix) :
  (ScopeUniforms) -> ColorMatrix {
  override fun invoke(uniforms: ScopeUniforms): ColorMatrix = matrix()

  override fun equals(other: Any?): Boolean = other is SourceMatrix && matrix === other.matrix

  override fun hashCode(): Int = matrix.hashCode()
}
