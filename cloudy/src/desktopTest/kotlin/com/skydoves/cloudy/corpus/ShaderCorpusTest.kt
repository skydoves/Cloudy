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

package com.skydoves.cloudy.corpus

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.FilterShader
import com.skydoves.cloudy.MirageShaders
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.glesSourceOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

/**
 * Draws the shader corpus with Skia, and compiles its GLSL ES translation with the reference compiler,
 * `glslangValidator`. Without that tool the GLSL ES half is skipped, except on CI.
 */
internal class ShaderCorpusTest :
  FunSpec({

    val corpus = agslCases + edgeCases + tracedCases

    test("every case has its own name") {
      corpus.groupBy { it.name }.filterValues { it.size > 1 }.keys.shouldBeEmpty()
    }

    test("Skia draws every case") {
      checkCorpus(corpus, SKIKO_DEFECTS, ::renderWithSkiko).shouldBeEmpty()
    }

    test("the GLSL ES translation of every case compiles").config(enabled = Glslang.isUsable) {
      corpus.mapNotNull { case -> translationError(case.shader)?.let { "${case.name}: $it" } }
        .shouldBeEmpty()
    }

    test("the GLSL ES translation of every preset compiles").config(enabled = Glslang.isUsable) {
      for (preset in PRESETS) {
        translationError(preset) shouldBe null
      }
    }
  })

private val PRESETS: List<FilterShader<*>> = listOf(
  MirageShaders.Specular,
  MirageShaders.Chromatic,
  MirageShaders.Duotone,
)

/** Falling back to the older translation is an error too: it would hide a gap in the parser. */
private fun translationError(shader: FilterShader<*>): String? {
  val source = glesSourceOf(MirageCompiler.compile(shader, Dialect.GlslEs))
  return source.rejection ?: Glslang.errorOf(source.fragment)
}
