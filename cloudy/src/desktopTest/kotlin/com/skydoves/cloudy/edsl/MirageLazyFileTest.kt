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
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import io.kotest.core.spec.style.FunSpec
import org.jetbrains.skia.RuntimeEffect

/** Kotlin creates the top-level shaders of a file at its first use, which can be inside the body of a shader. */
internal class MirageLazyFileTest :
  FunSpec({

    test("a body can call a helper from a file that also has a shader") {
      val shader = MirageShader.imageFilter("rain", ::EmptyUniforms) { content, xy ->
        var p by local(xy)
        p = p + sharedHelper(xy)
        content.eval(p)
      }

      listOf(shader, ShaderNextToHelper, PresetShader).forEach {
        RuntimeEffect.makeForShader(MirageCompiler.compile(it, Dialect.Sksl).source).close()
      }
    }
  })
