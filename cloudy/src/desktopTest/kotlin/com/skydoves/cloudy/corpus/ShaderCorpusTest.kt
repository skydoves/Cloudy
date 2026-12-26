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
import com.skydoves.cloudy.internal.MirageGlslEs
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.io.File
import java.nio.file.Files

/**
 * Draws the shader corpus with Skia, and compiles its GLSL ES translation with the reference compiler,
 * `glslangValidator`. Without that tool the GLSL ES half is skipped, except on CI.
 */
internal class ShaderCorpusTest :
  FunSpec({

    val corpus = agslCases + edgeCases + tracedCases
    val glslang = findGlslang()
    val skipGlslang = glslang == null && System.getenv("CI") == null

    test("every case has its own name") {
      corpus.groupBy { it.name }.filterValues { it.size > 1 }.keys.shouldBeEmpty()
    }

    test("Skia draws every case") {
      checkCorpus(corpus, SKIKO_DEFECTS, ::renderWithSkiko).shouldBeEmpty()
    }

    test("the GLSL ES translation of every case compiles, unless it is a known defect")
      .config(enabled = !skipGlslang) {
        val surprises = corpus.mapNotNull { case ->
          val error = glslangError(checkNotNull(glslang) { "install glslang-tools" }, case.shader)
          val known = KnownDefect.GlesDoesNotCompile in case.known
          when {
            known && error == null -> "${case.name}: compiles now, remove the mark"
            !known && error != null -> "${case.name}: $error"
            else -> null
          }
        }
        surprises.shouldBeEmpty()
      }

    test("the GLSL ES translation of every preset compiles").config(enabled = !skipGlslang) {
      for (preset in PRESETS) {
        glslangError(checkNotNull(glslang) { "install glslang-tools" }, preset) shouldBe null
      }
    }
  })

private val PRESETS: List<FilterShader<*>> = listOf(
  MirageShaders.Specular,
  MirageShaders.Chromatic,
  MirageShaders.Duotone,
)

private fun findGlslang(): File? = System.getenv("PATH").orEmpty().split(File.pathSeparator)
  .map { File(it, "glslangValidator") }
  .firstOrNull { it.canExecute() }

/** The first error of compiling [shader] as GLSL ES 3.00, or `null` when it compiles. */
private fun glslangError(glslang: File, shader: FilterShader<*>): String? {
  val source = MirageGlslEs.translate(MirageCompiler.compile(shader, Dialect.GlslEs).source)
  val file = Files.createTempFile("corpus", ".frag").toFile()
  try {
    file.writeText(source)
    val process = ProcessBuilder(glslang.path, file.path).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().readText()
    return if (process.waitFor() == 0) {
      null
    } else {
      output.lineSequence().firstOrNull { it.startsWith("ERROR") } ?: output
    }
  } finally {
    file.delete()
  }
}
