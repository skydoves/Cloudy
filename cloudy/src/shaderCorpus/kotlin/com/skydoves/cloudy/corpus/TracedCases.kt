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
import androidx.compose.ui.graphics.Color
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.corpus.KnownDefect.DrawsWrong
import com.skydoves.cloudy.edsl.Else
import com.skydoves.cloudy.edsl.Float1Type
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.If
import com.skydoves.cloudy.edsl.When
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.branch
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.float1
import com.skydoves.cloudy.edsl.float2
import com.skydoves.cloudy.edsl.float3
import com.skydoves.cloudy.edsl.get
import com.skydoves.cloudy.edsl.greaterThan
import com.skydoves.cloudy.edsl.guard
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.half3
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.local
import com.skydoves.cloudy.edsl.loop
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mirageResolution
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.sampleContent
import com.skydoves.cloudy.edsl.select
import com.skydoves.cloudy.edsl.shaderFunction
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.unroll
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.edsl.y
import com.skydoves.cloudy.edsl.yx

private class TracedUniforms : ShaderUniforms() {
  val gain by uniform(0.5f)
  val shift by uniform(Offset(2f, 3f))
  val tint by uniformColor(Color.Red)
  val weights by uniform(floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f))
}

private val BLACK = Rgb(0f, 0f, 0f)
private val RED = Rgb(1f, 0f, 0f)
private val GREEN = Rgb(0f, 1f, 0f)
private val BLUE = Rgb(0f, 0f, 1f)

private val red get() = half4(half3(1f, 0f, 0f), half(1f))
private val green get() = half4(half3(0f, 1f, 0f), half(1f))
private val blue get() = half4(half3(0f, 0f, 1f), half(1f))

private fun traced(
  name: String,
  vararg known: KnownDefect,
  expected: (x: Int, y: Int) -> Rgb,
  body: TracedUniforms.(xy: Float2) -> Half4,
) = ShaderCase(name, MirageShader.composite(name, ::TracedUniforms, body), known.toSet(), expected)

/** Shaders built from a Kotlin body, one per feature of the DSL. */
internal val tracedCases: List<ShaderCase> = listOf(
  traced("uniforms", expected = { _, _ -> Rgb(0.5f, 0f, 0f) }) {
    half4(tint.rgb * half(gain), half(1f))
  },
  traced(
    "offset uniform",
    expected = { x, y -> sampledContent((x + 0.5f) / 2 + 2f, (y + 0.5f) / 2 + 3f) },
  ) { xy ->
    half4(sampleContent(xy * 0.5f + shift).rgb, half(1f))
  },
  traced("arithmetic", expected = { x, y -> Rgb((x + 0.5f) / 32, (y + 0.5f) / 64, 0.25f) }) { xy ->
    val uv = xy / mirageResolution
    half4(half3(float3(uv.x, uv.y * gain, float1(1f) - 0.75f)), half(1f))
  },
  traced("swizzle", expected = { x, y -> corpusContent(y, x) }) { xy -> sampleContent(xy.yx) },
  traced("select", expected = { x, _ -> if (x >= 16) RED else BLACK }) { xy ->
    val v = select(xy.x greaterThan 16f, float1(1f), float1(0f))
    half4(half3(float3(v, float1(0f), float1(0f))), half(1f))
  },
  traced("If", expected = { x, _ -> if (x >= 16) BLUE else RED }) { xy ->
    var c by local(red)
    If(xy.x greaterThan 16f) { c = blue }
    c
  },
  traced("branch and Else", expected = { x, _ -> if (x >= 16) BLUE else RED }) { xy ->
    val c = branch(xy.x greaterThan 16f) { half3(0f, 0f, 1f) } Else { half3(1f, 0f, 0f) }
    half4(c, half(1f))
  },
  traced(
    "When",
    expected = { x, _ ->
      if (x >= 24) {
        RED
      } else if (x >= 8) {
        GREEN
      } else {
        BLUE
      }
    },
  ) { xy ->
    val c = When {
      (xy.x greaterThan 24f) then { half3(1f, 0f, 0f) }
      (xy.x greaterThan 8f) then { half3(0f, 1f, 0f) }
      otherwise { half3(0f, 0f, 1f) }
    }
    half4(c, half(1f))
  },
  traced("guard", expected = { x, _ -> if (x >= 16) BLUE else RED }) { xy ->
    guard(xy.x greaterThan 16f) { blue }
    red
  },
  traced("unroll over a uniform array", expected = { _, _ -> Rgb(0.6f, 0f, 0f) }) {
    var sum by local(float1(0f))
    unroll(3) { i -> sum = sum + weights[i] }
    half4(half3(float3(sum, float1(0f), float1(0f))), half(1f))
  },
  traced("loop with a count", expected = { _, _ -> Rgb(0.6f, 0f, 0f) }) {
    var sum by local(float1(0f))
    loop(count = float1(3f), maxIterations = 8) { sum = sum + 0.2f }
    half4(half3(float3(sum, float1(0f), float1(0f))), half(1f))
  },
  traced("shaderFunction", expected = { _, _ -> Rgb(0.25f, 0f, 0f) }) {
    val halve by shaderFunction(Float1Type, Float1Type) { v -> v * 0.5f }
    half4(half3(float3(halve(halve(float1(1f))), float1(0f), float1(0f))), half(1f))
  },
  traced("channel write", expected = { x, y -> corpusContent(x, y) * 0.5f }) { xy ->
    var c by local(sampleContent(xy))
    c.rgb = c.rgb * half(0.5f)
    c.a = half(1f)
    c
  },

  // A value read from a `local` must not follow later writes to it.
  traced("local copied before a write", DrawsWrong, expected = { _, _ -> RED }) {
    var c by local(red)
    val old = c
    c = blue
    old
  },
  traced("channels copied before a write", DrawsWrong, expected = { _, _ -> RED }) {
    var c by local(red)
    val old = c.rgb
    c = blue
    half4(old, half(1f))
  },
  traced("local copied before a write in an If", DrawsWrong, expected = { _, _ -> RED }) { xy ->
    var c by local(red)
    val old = c
    If(xy.x greaterThan 16f) { c = blue }
    old
  },
  traced("local copied before a loop that writes it", DrawsWrong, expected = { _, _ -> RED }) {
    var c by local(red)
    var result by local(green)
    val old = c
    c = blue
    loop(count = float1(2f), maxIterations = 2) {
      result = old
      c = green
    }
    result
  },
  traced(
    "loop count written in the loop",
    DrawsWrong,
    expected = { _, _ -> Rgb(0.8f, 0f, 0f) },
  ) {
    var n by local(float1(4f))
    var sum by local(float1(0f))
    loop(count = n, maxIterations = 8) {
      n = n - 1f
      sum = sum + 0.2f
    }
    half4(half3(float3(sum, float1(0f), float1(0f))), half(1f))
  },
  traced(
    "sample taken before its coordinate moves",
    DrawsWrong,
    expected = { x, y -> corpusContent(x, y) },
  ) { xy ->
    var p by local(xy)
    val c = sampleContent(p)
    p = p + 100f
    half4(c.rgb, half(1f))
  },
  traced(
    "write in a guard value",
    DrawsWrong,
    expected = { x, _ -> if (x >= 16) BLUE else RED },
  ) { xy ->
    var c by local(red)
    guard(xy.x greaterThan 16f) {
      c = blue
      c
    }
    c
  },
)
