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
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.glesSourceOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlin.math.abs

/** The same bodies on every run. */
private val SEEDS = 0..300

/** Rounding moves a color a little, and may decide a comparison for a few pixels. */
private const val TOLERANCE = 2f
private const val MAX_WRONG_PIXELS = 10

/** Compares random shader bodies with what Kotlin computes for them. */
internal class RandomShaderTest :
  FunSpec({

    test("Skia draws random bodies as Kotlin computes them") {
      SEEDS.mapNotNull { seed ->
        runCatching { wrongPixels(RandomShader(seed)) { shader to null } }.fold(
          { wrong -> "seed $seed: $wrong wrong pixels".takeIf { wrong > MAX_WRONG_PIXELS } },
          { "seed $seed: ${it.message?.lineSequence()?.first()}" },
        )
      }.shouldBeEmpty()
    }

    test("Skia draws random lambdas as Kotlin computes them") {
      SEEDS.mapNotNull { seed ->
        runCatching { wrongPixels(RandomShader(seed)) { filter.shader to filter.binding } }.fold(
          { wrong -> "seed $seed: $wrong wrong pixels".takeIf { wrong > MAX_WRONG_PIXELS } },
          { "seed $seed: ${it.message?.lineSequence()?.first()}" },
        )
      }.shouldBeEmpty()
    }

    test("the GLSL ES translations of random bodies compile").config(enabled = Glslang.isUsable) {
      val sources = SEEDS.map { RandomShader(it) }.flatMap { listOf(it.shader, it.filter.shader) }
        .map { glesSourceOf(MirageCompiler.compile(it, Dialect.GlslEs)) }
      Glslang.errorOf(*sources.toTypedArray()) shouldBe null
    }
  })

private fun wrongPixels(
  random: RandomShader,
  form: RandomShader.() -> Pair<FilterShader<*>, (ShaderUniforms.() -> Unit)?>,
): Int {
  val (shader, uniforms) = random.form()
  val pixel =
    renderWithSkiko(ShaderCase("random", shader, emptySet(), random::colorAt, uniforms))
  return (0 until CORPUS_SIZE * CORPUS_SIZE).count { i ->
    val (x, y) = i % CORPUS_SIZE to i / CORPUS_SIZE
    val argb = pixel(x, y)
    val expected = with(random.colorAt(x, y)) { listOf(r, g, b) }
    val actual = listOf(16, 8, 0).map { argb shr it and 0xFF }
    expected.zip(actual).any { (e, a) -> abs(e.coerceIn(0f, 1f) * 255 - a) > TOLERANCE }
  }
}
