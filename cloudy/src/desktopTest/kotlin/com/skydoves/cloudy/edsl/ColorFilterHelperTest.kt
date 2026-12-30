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
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.corpus.Glslang
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.MiragePipelineBuilder
import com.skydoves.cloudy.internal.Stage
import com.skydoves.cloudy.internal.glesSourceOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jetbrains.skia.RuntimeEffect

/** `sdRoundedBox` is offered to every shader body, so a color filter has to know it too. */
internal class ColorFilterHelperTest :
  FunSpec({

    val written = MirageShader.colorFilter("vignette", ::EmptyUniforms) { src ->
      src * half(sdRoundedBox(float2(1f, 2f), float2(3f, 3f), float1(1f)))
    }

    test("a color filter can measure the distance to a rounded box") {
      RuntimeEffect.makeForShader(MirageCompiler.compile(written, Dialect.Sksl).source).close()
    }

    test("a color filter written as a lambda can, too") {
      val stage = MiragePipelineBuilder().apply {
        colorFilter { src * half(sdRoundedBox(float2(1f, 2f), float2(3f, 3f), float1(1f))) }
      }.stages.single() as Stage.ProgramFilter
      RuntimeEffect.makeForShader(MirageCompiler.compile(stage.shader, Dialect.Sksl).source).close()
    }

    test("a function whose name only ends like the helper does not bring it") {
      val shader = MirageShader.colorFilter("named", ::HelperNamedUniforms) { src ->
        val mysdRoundedBox by shaderFunction(Float1, Float1) { x -> x * 0.5f }
        src * half(mysdRoundedBox(sdRoundedBox))
      }
      RuntimeEffect.makeForShader(MirageCompiler.compile(shader, Dialect.Sksl).source).close()
    }

    test("the GLSL ES translation compiles").config(enabled = Glslang.isUsable) {
      Glslang.errorOf(glesSourceOf(MirageCompiler.compile(written, Dialect.GlslEs))) shouldBe null
    }
  })

private class HelperNamedUniforms : ShaderUniforms() {
  val sdRoundedBox by uniform(1f)
}
