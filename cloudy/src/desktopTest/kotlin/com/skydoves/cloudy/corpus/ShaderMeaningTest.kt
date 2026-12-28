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
import org.jetbrains.skia.RuntimeEffect

private const val BODIES = 3000

/** A few bodies have so many conditions in a row that going through all their paths takes too long. */
private const val MAX_PATHS = 512

/**
 * Proves for one random body at a time that its source computes what the body says, and for one DSL shader at a time
 * that its GLSL ES computes the same as its AGSL. The proof goes through every path of the shader and compares
 * formulas, so it holds for every pixel, uniform and content. It also finds mistakes that hardly change a picture.
 *
 * It does not cover other shaders, the precision of `half`, the sign of a zero, the code around `main` such as the
 * sampling of the content on GLSL ES, or what Skia or a GPU makes of the source. [ShaderCorpusTest] draws pictures
 * for that. The random bodies have only the statements and operations of [Statement] and [Value].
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
      proven shouldBeGreaterThan BODIES * 99 / 100
    }

    // The proof does not check types, so a compiler does. A tenth of the bodies is enough for that.
    test("the GLSL ES of random bodies compiles").config(enabled = Glslang.isUsable) {
      val sources = (0 until BODIES / 10).map { seed ->
        translateAgsl(UNIFORMS + randomBody(seed).shader.agsl).fragmentShader()
      }
      Glslang.errorOf(*sources.toTypedArray()) shouldBe null
    }

    test("the GLSL ES translations of DSL shaders compute the same as their AGSL") {
      val shaders = tracedCases.map { it.name to it.shader } +
        listOf(TestShaders.ThinFilm, TestShaders.Duotone).map { it.name to it }
      shaders.mapNotNull { (name, shader) ->
        val agsl = MirageCompiler.compile(shader, Dialect.GlslEs).source
        runCatching { differenceOf(agsl, glslOf(agsl)) }.getOrElse { "$it" }?.let { "$name: $it" }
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
  var source = "$body"
  return try {
    val agsl = UNIFORMS + body.shader.agsl
    source = agsl
    // Checks the types, which the proof does not.
    RuntimeEffect.makeForShader(agsl).close()
    problemOf(body, agsl) ?: glslOf(agsl).let {
      source = it
      problemOf(body, it)
    }
  } catch (e: Paths.TooManyPaths) {
    throw e
  } catch (e: Exception) {
    "$e"
  }?.let { "$it\n$source" }
}

private fun problemOf(body: ShaderBody, source: String): String? {
  val terms = Terms()
  val paths = Paths(terms, MAX_PATHS)
  val shader = ShaderSource(source)
  return paths.forEach {
    val meant = body.colorOf(terms, paths)
    val color = shader.run(terms, paths)
    if (color === meant) null else "computes ${color.differenceFrom(meant)}"
  }
}

private fun differenceOf(first: String, second: String): String? {
  val terms = Terms()
  val paths = Paths(terms, limit = 4096)
  val (a, b) = ShaderSource(first) to ShaderSource(second)
  return paths.forEach {
    val (x, y) = a.run(terms, paths) to b.run(terms, paths)
    if (x === y) null else y.differenceFrom(x)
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
    "another element of a long value",
    "float2 v = float2(a, a - (b - (a - (b - (a - 1.0))))); return half4(v[1]);",
    "float2 v = float2(a, a - (b - (a - (b - (a - 2.0))))); return half4(v[1]);",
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
