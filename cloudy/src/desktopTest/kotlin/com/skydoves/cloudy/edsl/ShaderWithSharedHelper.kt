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

package com.skydoves.cloudy.edsl

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.GeneratorShader
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms

/*
 * A shader and a helper that other files use too. The first call of the helper also creates the shader.
 * MirageLazyFileTest needs to make that call, so nothing else may use this file.
 */

internal fun sharedHelper(p: Float2): Float1 = fract(dot(p, float2(12.9f, 78.2f)))

private class PresetUniforms : ShaderUniforms() {
  val amount by uniform(0f)

  init {
    amount.value = 0.25f
  }
}

internal val PresetShader: MirageShader<*> =
  MirageShader.generate("preset", ::PresetUniforms) { half4(half3(amount), 1f) }

internal val ShaderNextToHelper: GeneratorShader<EmptyUniforms> =
  MirageShader.generate("next to helper", ::EmptyUniforms) { xy ->
    half4(half3(sharedHelper(xy)), 1f)
  }
