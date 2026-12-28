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
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.glesSourceOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlin.math.abs

/** The same bodies on every run. Seed 74 nests its blocks more deeply than Skia allows. */
private val SEEDS = (0..300) - 74

/** Rounding moves a color a little, and decides a comparison for a pixel or, at times, for a whole row. */
private const val TOLERANCE = 6f
private const val MAX_WRONG_PIXELS = CORPUS_SIZE * 3 / 2

/** Compares random shader bodies with what Kotlin computes for them. */
internal class RandomShaderTest :
  FunSpec({

    test("Skia draws random bodies as Kotlin computes them") {
      SEEDS.mapNotNull { seed ->
        runCatching { wrongPixels(RandomShader(seed)) }.fold(
          { wrong -> "seed $seed: $wrong wrong pixels".takeIf { wrong > MAX_WRONG_PIXELS } },
          { "seed $seed: ${it.message?.lineSequence()?.first()}" },
        )
      }.shouldBeEmpty()
    }

    test("the GLSL ES translations of random bodies compile").config(enabled = Glslang.isUsable) {
      val sources = SEEDS.map {
        glesSourceOf(MirageCompiler.compile(RandomShader(it).shader, Dialect.GlslEs))
      }
      Glslang.errorOf(*sources.toTypedArray()) shouldBe null
    }
  })

private fun wrongPixels(random: RandomShader): Int {
  val pixel = renderWithSkiko(ShaderCase("random", random.shader, emptySet(), random::colorAt))
  return (0 until CORPUS_SIZE * CORPUS_SIZE).count { i ->
    val (x, y) = i % CORPUS_SIZE to i / CORPUS_SIZE
    val argb = pixel(x, y)
    val expected = with(random.colorAt(x, y)) { listOf(r, g, b) }
    val actual = listOf(16, 8, 0).map { argb shr it and 0xFF }
    expected.zip(actual).any { (e, a) -> abs(e.coerceIn(0f, 1f) * 255 - a) > TOLERANCE }
  }
}
