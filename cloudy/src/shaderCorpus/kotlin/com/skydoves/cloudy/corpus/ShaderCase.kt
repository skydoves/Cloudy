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
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Width and height of the image every [ShaderCase] filters. */
internal const val CORPUS_SIZE = 32

/** Largest difference per channel (0-255) that still counts as the same color. */
private const val TOLERANCE = 2

/** A defect the corpus already knows about. A case must keep showing it until the fix removes the mark. */
internal enum class KnownDefect {
  /** The GLSL ES translation of the source does not compile, so the effect is missing on API 29-32. */
  GlesDoesNotCompile,

  /** API 29-34 repeats the edge color outside the content, where the other platforms read transparent. */
  RepeatsTheEdge,

  /** The traced shader draws something else than its Kotlin code says, on every platform. */
  DrawsWrong,
}

/**
 * One shader and the picture it must draw over [corpusContent], on every platform.
 *
 * @property expected the color of the pixel in column `x` and row `y`. A shader sees that pixel's center.
 */
internal class ShaderCase(
  val name: String,
  val shader: FilterShader<*>,
  val known: Set<KnownDefect>,
  val expected: (x: Int, y: Int) -> Rgb,
)

/** An opaque color with channels in `0..1`; anything outside is clamped, as a render target does. */
internal data class Rgb(val r: Float, val g: Float, val b: Float) {
  operator fun times(k: Float): Rgb = Rgb(r * k, g * k, b * k)

  operator fun plus(o: Rgb): Rgb = Rgb(r + o.r, g + o.g, b + o.b)
}

/** The filtered image: opaque, red grows to the right and green grows downwards. */
internal fun corpusContent(x: Int, y: Int): Rgb = Rgb(x * 8 / 255f, y * 8 / 255f, 128 / 255f)

/** [corpusContent] as an opaque ARGB int. */
internal fun corpusContentArgb(x: Int, y: Int): Int =
  (0xFF shl 24) or ((x * 8) shl 16) or ((y * 8) shl 8) or 128

/**
 * What `content.eval` reads at the pixel position ([x], [y]), without its alpha: linear between pixel
 * centers, and transparent black outside the image.
 */
internal fun sampledContent(x: Float, y: Float): Rgb {
  val left = floor(x - 0.5f)
  val top = floor(y - 0.5f)
  val fx = x - 0.5f - left
  val fy = y - 0.5f - top
  fun texel(dx: Int, dy: Int): Rgb {
    val column = left.toInt() + dx
    val row = top.toInt() + dy
    val inside = column in 0 until CORPUS_SIZE && row in 0 until CORPUS_SIZE
    return if (inside) corpusContent(column, row) else Rgb(0f, 0f, 0f)
  }
  return (texel(0, 0) * (1 - fx) + texel(1, 0) * fx) * (1 - fy) +
    (texel(0, 1) * (1 - fx) + texel(1, 1) * fx) * fy
}

/**
 * Draws every case with [render] and returns one line per surprise: a case that did not run or drew a wrong
 * picture, or one marked with one of [expectedDefects] that drew the right picture after all. [render] returns
 * the ARGB of a pixel, or `null` when the shader cannot run.
 */
internal fun checkCorpus(
  cases: List<ShaderCase>,
  expectedDefects: Set<KnownDefect>,
  render: (ShaderCase) -> ((x: Int, y: Int) -> Int)?,
): List<String> = cases.mapNotNull { case ->
  val problem = try {
    val pixel = render(case)
    val marks = case.known.filter { it in expectedDefects }
    if (pixel == null) {
      "did not run"
    } else {
      val mistake = mistakeIn(case, pixel)
      when {
        marks.isEmpty() -> mistake
        mistake == null -> "no longer shows $marks, remove the mark"
        else -> null
      }
    }
  } catch (e: Exception) {
    "failed: ${e.message}"
  }
  problem?.let { "${case.name}: $it" }
}

/** The first pixel that is not the expected color, or not opaque. */
private fun mistakeIn(case: ShaderCase, pixel: (x: Int, y: Int) -> Int): String? {
  for (y in 0 until CORPUS_SIZE) {
    for (x in 0 until CORPUS_SIZE) {
      val actual = pixel(x, y).let { argb -> listOf(24, 16, 8, 0).map { argb shr it and 0xFF } }
      val expected = with(case.expected(x, y)) { listOf(1f, r, g, b) }
        .map { (it.coerceIn(0f, 1f) * 255).roundToInt() }
      if (actual.zip(expected).any { (a, b) -> abs(a - b) > TOLERANCE }) {
        return "drew ARGB $actual instead of $expected at ($x, $y)"
      }
    }
  }
  return null
}
