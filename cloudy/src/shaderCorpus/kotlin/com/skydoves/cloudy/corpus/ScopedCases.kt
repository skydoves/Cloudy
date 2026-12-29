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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.ImageFilterScope
import com.skydoves.cloudy.MirageFilter
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.float1
import com.skydoves.cloudy.edsl.shaderFunction

private val OPAQUE_RED = Rgb(1f, 0f, 0f)
private val OPAQUE_BLUE = Rgb(0f, 0f, 1f)

private fun scoped(name: String, expected: (x: Int, y: Int) -> Rgb, filter: MirageFilter) =
  ShaderCase(name, filter.shader, emptySet(), expected, filter.binding)

private fun scoped(
  name: String,
  expected: (x: Int, y: Int) -> Rgb,
  body: ImageFilterScope.() -> Half4,
) = scoped(name, expected, MirageShader.imageFilter(body))

/** A value outside of every body, so that several shaders hold one object. */
private val sharedHalf = float1(0.5f)

/** The filter of [body] for the last of [numbers], after one for each of the others was made. */
private fun afterChanges(numbers: List<Float>, body: ImageFilterScope.(Float) -> Half4) =
  numbers.map { MirageShader.imageFilter { body(it) } }.last()

/** Shaders whose body has a scope as its receiver, and brings the values in itself. */
internal val scopedCases: List<ShaderCase> = listOf(
  scoped("scope: every kind of uniform", { x, y ->
    corpusContent(x, y) * 0.25f + Rgb(0.5f, 0.1f, 0.05f)
  }) {
    val sum = uniform { Offset(0.25f, 0.5f) }.x + uniform { Size(1f, 0f) }.y
    val tint = uniform { Color(0.5f, 0.1f, 0f) }
    val rest = uniform { 1 } * uniform { 0.05f } * uniform { 1.dp }
    half4(content(xy).rgb * sum + tint.rgb + half3(float3(0f, 0f, rest)), 1f)
  },
  scoped("scope: values of the composition", { x, y -> sampledContent(x + 3.5f, y + 2.5f) }) {
    half4(content(xy + uniform(Offset(1f, 2f)) + float2(uniform(2), uniform(0.dp))).rgb, 1f)
  },
  scoped("scope: an array in a for and in a loop", { _, _ -> Rgb(0.6f, 0.3f, 0f) }) {
    val weights = uniformArray(3) { floatArrayOf(0.1f, 0.2f, 0.3f) }
    var red = float1(0f)
    for (i in 0 until weights.size) red += weights[i]
    var green by local(float1(0f))
    loop(count = float1(2f), maxIterations = 3) { i -> green = green + weights[i] }
    half4(red, green, 0f, 1f)
  },
  scoped("scope: statements", { x, y ->
    if (y >= 24) {
      OPAQUE_BLUE
    } else if (x >= 16) {
      OPAQUE_RED
    } else {
      corpusContent(x, y) * 0.5f
    }
  }) {
    guard(xy.y greaterThan 24f) { half4(0f, 0f, 1f, 1f) }
    var c by local(content(xy))
    If(lessThan(xy.x, 16f)) { c = c.copy(rgb = c.rgb * 0.5f) } Else { c = half4(1f, 0f, 0f, 1f) }
    c
  },
  scoped("scope: branch, When and select of uniforms", { x, _ ->
    Rgb(if (x >= 16) 0.75f else 0.25f, if (x >= 8) 0.5f else 0f, if (x >= 16) 1f else 0f)
  }) {
    val low = uniform { 0.25f }
    val high = uniform { 0.75f }
    val right = xy.x greaterThan 16f
    val red = branch(right) { high } Else { low }
    val green = When {
      (xy.x greaterThan 8f) then { uniform { 0.5f } }
      otherwise { uniform { 0f } }
    }
    half4(red, green, select(right, half(1f), half(0f)), 1f)
  },
  scoped(
    "scope: color filter",
    { x, y -> corpusContent(x, y) * 0.5f },
    MirageShader.colorFilter { src.copy(rgb = src.rgb * uniform(0.5f)) },
  ),
  scoped(
    "scope: a number that changed without a uniform",
    { x, y -> corpusContent(x, y) * 0.75f },
    afterChanges(listOf(0.25f, 0.5f, 0.75f)) { half4(content(xy).rgb * it, 1f) },
  ),
  scoped(
    "scope: a shared value next to a number that changed",
    { x, y -> corpusContent(x, y) * 0.25f },
    afterChanges(listOf(1f, 0.5f)) { half4(content(xy).rgb * sharedHalf * it, 1f) },
  ),
  // A GPU puts the zero in the place of the variable, and then refuses to divide by it.
  scoped("scope: divisors that are zero through a local and a function", { x, y ->
    corpusContent(x, y)
  }) {
    val ratio by shaderFunction(Float1, Float1, Float1) { value, whole -> value / whole }
    val span by shaderFunction(Float1, Float1, Float1, Float1) { v, low, high ->
      (v - low) /
        (high - low)
    }
    val none by shaderFunction(Float1, Float1) { it * 0f }
    val size by local(float1(0f))
    val undefined = xy.x / size + ratio(xy.x, float1(0f)) + span(xy.x, float1(0.5f), float1(0.5f)) +
      xy.x / none(xy.y)
    // Only the pixels left of the picture would use it.
    half4(content(xy).rgb * select(xy.x lessThan 0f, undefined, float1(1f)), 1f)
  },
  // Skia calculates the outer weights, and a GPU refuses numbers as small as those.
  scoped("scope: weights of a blur that are almost zero", { x, y -> corpusContent(x, y) }) {
    var sum by local(half4(0f))
    var weights by local(float1(0f))
    for (i in -8..8) {
      val weight = exp(float1(-i * i / 0.72f))
      sum += content(xy) * weight
      weights += weight
    }
    half4((sum / weights).rgb, 1f)
  },
  scoped("scope: the shared value in another shader", { x, y -> corpusContent(y, x) * 0.5f }) {
    half4(content(xy.yx).rgb * sharedHalf, 1f)
  },
)
