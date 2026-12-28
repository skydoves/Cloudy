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
import com.skydoves.cloudy.TestShaders
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.translateAgsl
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

private const val BODIES = 3000

/** A few bodies have so many conditions in a row that going through all their paths takes too long. */
private const val MAX_PATHS = 512

/**
 * Proves for one shader at a time that its source computes what its body says. The proof goes through every path of
 * the shader and compares formulas, so it holds for every pixel, uniform and content. It needs no renderer, and finds
 * mistakes that hardly change a picture.
 *
 * It says nothing about a shader that is not here, about the precision of `half`, or about what Skia or a GPU makes of
 * the source. [ShaderCorpusTest] draws pictures for that.
 */
internal class ShaderMeaningTest :
  FunSpec({

    test("the AGSL and GLSL ES of random bodies compute what the bodies say") {
      var proven = 0
      (0 until BODIES).mapNotNull { seed ->
        val body = randomBody(seed)
        try {
          problemOf(body).also { if (it == null) proven++ }?.let { "seed $seed: $it" }
        } catch (_: Paths.TooManyPaths) {
          null
        }
      }.shouldBeEmpty()
      proven shouldBeGreaterThan BODIES * 98 / 100
    }

    test("the GLSL ES translations of DSL shaders compute the same as their AGSL") {
      val shaders = tracedCases.map { it.name to it.shader } +
        listOf(TestShaders.ThinFilm, TestShaders.Duotone).map { it.name to it }
      shaders.mapNotNull { (name, shader) ->
        val agsl = MirageCompiler.compile(shader, Dialect.GlslEs).source
        differenceOf(agsl, glslOf(agsl))?.let { "$name: $it" }
      }.shouldBeEmpty()
    }

    for ((name, first, second) in DIFFERENT) {
      test("notices $name") { differenceOf(main(first), main(second)) shouldNotBe null }
    }

    for ((name, first, second) in SAME) {
      test("accepts $name") { differenceOf(main(first), main(second)) shouldBe null }
    }
  })

/** What is wrong with the sources of [body], or `null` when they are proven right. */
private fun problemOf(body: ShaderBody): String? {
  val agsl = UNIFORMS + body.shader.agsl
  val terms = Terms()
  val paths = Paths(terms, MAX_PATHS)
  val problem = try {
    val sources = listOf("AGSL" to ShaderSource(agsl), "GLSL ES" to ShaderSource(glslOf(agsl)))
    paths.forEach {
      val meant = body.colorOf(terms, paths)
      sources.firstNotNullOfOrNull { (language, source) ->
        val color = source.run(terms, paths)
        if (color === meant) null else "$language computes $color instead of $meant"
      }
    }
  } catch (e: IllegalStateException) {
    // The source reads a variable that is not there, or is no source at all.
    e.message
  }
  return problem?.let { "$it\n$agsl" }
}

private fun differenceOf(first: String, second: String): String? {
  val terms = Terms()
  val paths = Paths(terms, limit = 4096)
  val (a, b) = ShaderSource(first) to ShaderSource(second)
  return paths.forEach {
    val (x, y) = a.run(terms, paths) to b.run(terms, paths)
    if (x === y) null else "$y instead of $x"
  }
}

private fun glslOf(agsl: String): String = translateAgsl(agsl).let { it.helpers + it.body }

private const val UNIFORMS = "uniform shader content;\nuniform float[4] weights;\n"

private fun main(body: String) =
  "${UNIFORMS}half4 main(float2 xy) { float a = xy.x; float b = xy.y; $body }"

/** Mistakes that a compiler of shaders can make. */
private val DIFFERENT = listOf(
  Triple(
    "a value that is read after a write instead of before",
    "float c = a; a = b; return half4(a, c, 0.0, 1.0);",
    "a = b; float c = a; return half4(a, c, 0.0, 1.0);",
  ),
  Triple(
    "a write that is no longer in its block",
    "if (a > 0.5) { b = 1.0; } return half4(b);",
    "b = 1.0; return half4(b);",
  ),
  Triple(
    "a loop with another end",
    "for (int i = 0; i < 3; i++) { float k = float(i); if (k >= a) break; b = b - a; } return half4(b);",
    "for (int i = 0; i < 3; i++) { float k = float(i); if (k > a) break; b = b - a; } return half4(b);",
  ),
  Triple(
    "a sample that leaves a loop that changes its position",
    "for (int i = 0; i < 2; i++) { a = float(content.eval(float2(a, b)).r); } return half4(a);",
    "float t = float(content.eval(float2(a, b)).r); for (int i = 0; i < 2; i++) { a = t; } return half4(a);",
  ),
  Triple(
    "operands in another order",
    "return half4(a - b);",
    "return half4(b - a);",
  ),
  Triple(
    "a number that lost its digits",
    "return half4(a * 1.0E-7);",
    "return half4(a * 0.0);",
  ),
)

private val SAME = listOf(
  Triple(
    "a value that is computed once",
    "return half4(a * b, a * b, 0.0, 1.0);",
    "float t = a * b; return half4(t, t, 0.0, 1.0);",
  ),
  Triple(
    "a condition that is turned around",
    "if (a > 0.5) { b = 1.0; } else { b = a; } return half4(b);",
    "bool t = a > 0.5; if (!t) { b = a; } if (t) { b = 1.0; } return half4(b);",
  ),
  Triple(
    "a loop that is written out",
    "for (int i = 0; i < 2; i++) { a = a - weights[i]; } return half4(a);",
    "return half4((a - weights[0]) - weights[1]);",
  ),
)
