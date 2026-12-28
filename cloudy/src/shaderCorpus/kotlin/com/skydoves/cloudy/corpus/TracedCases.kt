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
import com.skydoves.cloudy.edsl.Bool
import com.skydoves.cloudy.edsl.ContentScope
import com.skydoves.cloudy.edsl.Else
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.If
import com.skydoves.cloudy.edsl.When
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.and
import com.skydoves.cloudy.edsl.b
import com.skydoves.cloudy.edsl.branch
import com.skydoves.cloudy.edsl.clamp
import com.skydoves.cloudy.edsl.copy
import com.skydoves.cloudy.edsl.cos
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.equalTo
import com.skydoves.cloudy.edsl.float1
import com.skydoves.cloudy.edsl.float2
import com.skydoves.cloudy.edsl.float3
import com.skydoves.cloudy.edsl.float4
import com.skydoves.cloudy.edsl.floor
import com.skydoves.cloudy.edsl.g
import com.skydoves.cloudy.edsl.get
import com.skydoves.cloudy.edsl.greaterThan
import com.skydoves.cloudy.edsl.greaterThanEqual
import com.skydoves.cloudy.edsl.guard
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.half3
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.length
import com.skydoves.cloudy.edsl.lessThan
import com.skydoves.cloudy.edsl.lessThanEqual
import com.skydoves.cloudy.edsl.local
import com.skydoves.cloudy.edsl.loop
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mirageDensity
import com.skydoves.cloudy.edsl.mirageResolution
import com.skydoves.cloudy.edsl.not
import com.skydoves.cloudy.edsl.notEqualTo
import com.skydoves.cloudy.edsl.or
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.pow
import com.skydoves.cloudy.edsl.r
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.sdRoundedBox
import com.skydoves.cloudy.edsl.select
import com.skydoves.cloudy.edsl.shaderFunction
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.toFloat1
import com.skydoves.cloudy.edsl.unroll
import com.skydoves.cloudy.edsl.w
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.edsl.xy
import com.skydoves.cloudy.edsl.xyz
import com.skydoves.cloudy.edsl.y
import com.skydoves.cloudy.edsl.yx
import com.skydoves.cloudy.edsl.z
import kotlin.math.cos
import kotlin.math.pow

private class TracedUniforms : ShaderUniforms() {
  val gain by uniform(0.5f)
  val shift by uniform(Offset(2f, 3f))
  val tint by uniformColor(Color.Red)
  val weights by uniform(floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f))
  val scale by uniform3(floatArrayOf(0.25f, 0.5f, 1f))
  val count by uniform(3)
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
  body: TracedUniforms.(content: ContentScope, xy: Float2) -> Half4,
) = ShaderCase(
  name,
  MirageShader.imageFilter(name, ::TracedUniforms, body = body),
  known.toSet(),
  expected,
)

/** Shaders built from a Kotlin body, one per feature of the DSL. */
internal val tracedCases: List<ShaderCase> = listOf(
  traced("uniforms", expected = { _, _ -> Rgb(0.5f, 0f, 0f) }) { _, _ ->
    half4(tint.rgb * half(gain), half(1f))
  },
  traced(
    "offset uniform",
    expected = { x, y -> sampledContent((x + 0.5f) / 2 + 2f, (y + 0.5f) / 2 + 3f) },
  ) { content, xy ->
    half4(content.eval(xy * 0.5f + shift).rgb, half(1f))
  },
  traced("arithmetic", expected = { x, y ->
    Rgb((x + 0.5f) / 32, (y + 0.5f) / 64, 0.25f)
  }) { _, xy ->
    val uv = xy / mirageResolution
    half4(half3(float3(uv.x, uv.y * gain, float1(1f) - 0.75f)), half(1f))
  },
  traced("swizzle", expected = { x, y ->
    corpusContent(y, x)
  }) { content, xy -> content.eval(xy.yx) },
  traced("select", expected = { x, _ -> if (x >= 16) RED else BLACK }) { _, xy ->
    val v = select(xy.x greaterThan 16f, float1(1f), float1(0f))
    half4(half3(float3(v, float1(0f), float1(0f))), half(1f))
  },
  traced("If", expected = { x, _ -> if (x >= 16) BLUE else RED }) { _, xy ->
    var c by local(red)
    If(xy.x greaterThan 16f) { c = blue }
    c
  },
  traced("branch and Else", expected = { x, _ -> if (x >= 16) BLUE else RED }) { _, xy ->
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
  ) { _, xy ->
    val c = When {
      (xy.x greaterThan 24f) then { half3(1f, 0f, 0f) }
      (xy.x greaterThan 8f) then { half3(0f, 1f, 0f) }
      otherwise { half3(0f, 0f, 1f) }
    }
    half4(c, half(1f))
  },
  traced("When with 32 cases", expected = { x, y ->
    Rgb(x / 32f, if (y >= 16) x / 32f else 0f, 0f)
  }) { _, xy ->
    var before by local(float1(0f))
    val column = When {
      for (i in 0 until 31) (xy.x lessThan i + 1f) then { float1(i / 32f) }
      otherwise { float1(31 / 32f) }
    }
    // The first case that is true wins, and only its block runs.
    val row = When {
      (xy.y lessThan 16f) then { float1(0f) }
      for (i in 0 until 31) {
        (xy.x lessThan i + 1f) then {
          before = before + 1f
          column * before
        }
      }
      otherwise { column }
    }
    half4(half3(float3(column, row, float1(0f))), half(1f))
  },
  traced("guard", expected = { x, _ -> if (x >= 16) BLUE else RED }) { _, xy ->
    guard(xy.x greaterThan 16f) { blue }
    red
  },
  traced("unroll over a uniform array", expected = { _, _ -> Rgb(0.6f, 0f, 0f) }) { _, _ ->
    var sum by local(float1(0f))
    unroll(3) { i -> sum = sum + weights[i] }
    half4(half3(float3(sum, float1(0f), float1(0f))), half(1f))
  },
  traced("loop with a count", expected = { _, _ -> Rgb(0.6f, 0f, 0f) }) { _, _ ->
    var sum by local(float1(0f))
    loop(count = float1(3f), maxIterations = 8) { sum = sum + 0.2f }
    half4(half3(float3(sum, float1(0f), float1(0f))), half(1f))
  },
  traced("shaderFunction", expected = { _, _ -> Rgb(0.25f, 0f, 0f) }) { _, _ ->
    val halve by shaderFunction(Float1, Float1) { v -> v * 0.5f }
    half4(half3(float3(halve(halve(float1(1f))), float1(0f), float1(0f))), half(1f))
  },
  traced("shaderFunction that reads the content", expected = { x, y ->
    corpusContent(31 - x, y)
  }) { content, xy ->
    val mirrored by shaderFunction(Float2, Half4) { p -> content.eval(float2(32f - p.x, p.y)) }
    mirrored(xy)
  },
  traced("shaderFunction in its own argument", expected = { _, _ ->
    Rgb(0.6f, 0.55f, 0f)
  }) { _, xy ->
    val tone by shaderFunction(Float1, Float1, Float1) { a, b ->
      val part = branch(a greaterThan 0.6f) { b } Else { b * 0.5f }
      a * 0.5f + part * 0.25f
    }
    val small = xy.x * 0f + 0.2f
    val inSum = tone(float1(1f), tone(small, float1(0.4f)) + 0.25f)
    val inSelect = tone(float1(1f), select(xy.x greaterThan 0f, tone(small, float1(0.8f)), small))
    half4(half3(float3(inSum, inSelect, float1(0f))), half(1f))
  },
  traced("shaderFunction in its own second argument", expected = { _, _ ->
    Rgb(0.55f, 0f, 0f)
  }) { _, xy ->
    val tone by shaderFunction(Float1, Float1, Float1, Float1) { a, b, c ->
      val part = branch(a greaterThan 0.6f) { b } Else { b * 0.5f }
      a * 0.5f + part * 0.25f + c
    }
    val small = xy.x * 0f + 0.2f
    val nested = tone(float1(1f), tone(small, float1(0.8f), small * 0f), float1(0f))
    half4(half3(float3(nested, float1(0f), float1(0f))), half(1f))
  },
  traced("When in the otherwise of a When", expected = { x, _ -> Rgb(x / 32f, 0f, 0f) }) { _, xy ->
    fun column(from: Int): Float1 = When {
      for (i in from until from + 4) (xy.x lessThan i + 1f) then { float1(i / 32f) }
      otherwise { if (from == 28) float1(0f) else column(from + 4) }
    }
    half4(half3(float3(column(0), float1(0f), float1(0f))), half(1f))
  },
  traced("local written with its own components in another place", expected = { x, y ->
    Rgb(1f, (x + 0.5f) / 32f, if (x >= 16) (x + 0.5f) / 32f else 0.5f)
  }) { _, xy ->
    var p by local(xy / 32f)
    p = float2(1f, p.x)
    var turned by local(float3(xy.x / 32f, 0.5f, 0.25f))
    loop(count = float1(2f), maxIterations = 2) { turned = float3(turned.z, turned.xy) }
    // Now (0.5, 0.25, xy.x / 32).
    var color by local(half4(half(turned.y), half(turned.z), half(0f), half(1f)))
    color = half4(color.g, color.r, color.b, color.a)
    half4(p.x, p.y, select(xy.x greaterThan 16f, float1(color.r), turned.x), 1f)
  },
  traced("local written with a shaderFunction of itself", expected = { x, y ->
    Rgb((y + 0.5f) / 32f, (x + 0.5f) / 32f, 0f)
  }) { _, xy ->
    val swap by shaderFunction(Float2, Float2) { p -> float2(p.y, p.x) }
    var p by local(xy / 32f)
    p = swap(p)
    half4(p.x, p.y, 0f, 1f)
  },
  traced("sdRoundedBox in its own argument", expected = { _, _ -> Rgb(0.5f, 0f, 0f) }) { _, xy ->
    val center = xy * 0f
    // 3 px inside of the edge, so the radius is 2.
    val radius = sdRoundedBox(center, float2(3f, 4f), float1(1f)) + 5f
    val distance = sdRoundedBox(center + float2(10f, 0f), float2(4f, 4f), radius)
    half4(half3(float3(distance / 12f, float1(0f), float1(0f))), half(1f))
  },
  traced("copy with another channel", expected = { x, y ->
    corpusContent(x, y) * 0.5f
  }) { content, xy ->
    var c by local(content.eval(xy))
    c = c.copy(rgb = c.rgb * half(0.5f))
    c = c.copy(a = half(1f))
    c
  },
  traced("float3 and int uniforms", expected = { _, _ -> Rgb(0.25f, 0.5f, 0.3f) }) { _, _ ->
    half4(scale.x, scale.y, scale.z * count.toFloat1() / 10f, float1(1f))
  },
  traced("mirageDensity", expected = { _, _ -> Rgb(0.5f, 0f, 0f) }) { _, _ ->
    half4(half3(mirageDensity * float3(0.5f, 0f, 0f)), 1f)
  },
  traced(
    "arithmetic on vectors and scalars",
    expected = { x, y ->
      Rgb(0.5f - (x + 0.5f) / 256, 0.5f - (y + 0.5f) / 256, 0.375f)
    },
  ) { _, xy ->
    val v = float3(xy / 32f, 1f) / 2f
    half4((1f - v) * float3(0.5f) + v / float1(4f), 1f)
  },
  traced(
    "arithmetic on colors",
    expected = { x, y -> (Rgb(1f, 1f, 1f) + corpusContent(x, y) * -1f) * 0.5f },
  ) { content, xy ->
    val color = content.eval(xy)
    half4((1f - color.rgb) * gain, 1f) * color.a
  },
  traced(
    "comparisons",
    expected = { x, y ->
      Rgb(
        if (x < 8 || x == 16 || x >= 24) 1f else 0f,
        if (y > 16) 1f else 0f,
        if (x == 16 && y != 16) 1f else 0f,
      )
    },
  ) { _, xy ->
    val pixel = floor(xy)
    fun one(condition: Bool) = select(condition, float1(1f), float1(0f))
    // Whole numbers on both sides, so that `<` and `<=` give different pictures.
    val sixteen = (pixel.x greaterThan 15f) and (pixel.x lessThan 17f)
    half4(
      one((pixel.x lessThan 8f) or sixteen or (pixel.x greaterThanEqual 24f)),
      one(!(pixel.y lessThanEqual 16f)),
      one((pixel.x equalTo 16f) and (pixel.y notEqualTo 16f)),
      float1(1f),
    )
  },
  traced(
    "constructors and swizzles",
    expected = { x, y -> corpusContent(x, y).let { Rgb(it.b, it.r, it.g) } },
  ) { content, xy ->
    val v = float4(1f, 2f, 3f, 4f) * float4(0f) + float4(xy.yx, float2(0f))
    val color = content.eval(v.xyz.yx)
    half4(color.b, color.r, color.g, half(1f))
  },
  traced(
    "built-in functions",
    expected = { x, y ->
      Rgb(
        0.5f + 0.5f * cos((x + 0.5f) / 8),
        ((y + 0.5f) / 32).pow(2),
        corpusContent(x, y).r.coerceIn(0.25f, 0.5f),
      )
    },
  ) { content, xy ->
    half4(
      0.5f + 0.5f * cos(xy.x / 8f),
      pow(xy / 32f, 2f).y,
      float1(clamp(content.eval(xy).rgb, 0.25f, 0.5f).r),
      length(float2(0.6f, 0.8f)),
    )
  },

  // A value read from a `local` must not follow later writes to it.
  traced("local copied before a write", expected = { _, _ -> RED }) { _, _ ->
    var c by local(red)
    val old = c
    c = blue
    old
  },
  traced("channels copied before a write", expected = { _, _ -> RED }) { _, _ ->
    var c by local(red)
    val old = c.rgb
    c = blue
    half4(old, half(1f))
  },
  traced("local copied before a write in an If", expected = { _, _ -> RED }) { _, xy ->
    var c by local(red)
    val old = c
    If(xy.x greaterThan 16f) { c = blue }
    old
  },
  traced("local copied before a loop that writes it", expected = { _, _ ->
    RED
  }) { _, _ ->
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
    expected = { _, _ -> Rgb(0.8f, 0f, 0f) },
  ) { _, _ ->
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
    expected = { x, y -> corpusContent(x, y) },
  ) { content, xy ->
    var p by local(xy)
    val c = content.eval(p)
    p = p + 100f
    half4(c.rgb, half(1f))
  },
  traced(
    "write in a guard value",
    expected = { x, _ -> if (x >= 16) BLUE else RED },
  ) { _, xy ->
    var c by local(red)
    guard(xy.x greaterThan 16f) {
      c = blue
      c
    }
    c
  },
  traced("copy of a color with another channel", expected = { _, _ -> RED }) { _, _ ->
    var c by local(red)
    val old = c
    c = c.copy(rgb = blue.rgb)
    old
  },
  traced("old value only in the condition of an If", expected = { x, _ ->
    if (x >= 16) BLUE else BLACK
  }) { _, xy ->
    var p by local(xy.x)
    var blue by local(float1(0f))
    val old = p
    p = float1(0f)
    If(old greaterThan 16f) { blue = float1(1f) }
    half4(p, 0f, blue, 1f)
  },
  traced("old value only in the condition of a guard", expected = { x, _ ->
    if (x >= 16) BLUE else BLACK
  }) { _, xy ->
    var p by local(xy.x)
    val old = p
    p = float1(0f)
    guard(old greaterThan 16f) { blue }
    half4(p, 0f, 0f, 1f)
  },
  traced("old value only in the color of a guard", expected = { x, y ->
    if (y >= 16) Rgb((x + 0.5f) / 32, 0f, 0f) else BLACK
  }) { _, xy ->
    var p by local(xy.x / 32f)
    val old = p
    p = float1(0f)
    guard(xy.y greaterThan 16f) { half4(old, 0f, 0f, 1f) }
    half4(p, 0f, 0f, 1f)
  },
  traced("read in a loop that writes it later", expected = { _, _ -> Rgb(0.3f, 0f, 0f) }) { _, _ ->
    var n by local(float1(0f))
    var sum by local(float1(0f))
    loop(count = float1(3f), maxIterations = 4) {
      val before = n
      n = n + 0.1f
      sum = sum + before
    }
    half4(half3(float3(sum, float1(0f), float1(0f))), half(1f))
  },
  traced("local read before a nested loop", expected = { _, _ -> Rgb(0.2f, 0f, 0f) }) { _, _ ->
    var n by local(float1(0.1f))
    var last by local(float1(0f))
    loop(count = float1(2f), maxIterations = 2) {
      val before = n
      loop(count = float1(2f), maxIterations = 2) {
        last = before
        n = n + 0.05f
      }
    }
    half4(half3(float3(last, float1(0f), float1(0f))), half(1f))
  },
  traced("local written after a nested loop that uses its value", expected = { _, _ ->
    Rgb(0.4f, 0f, 0f)
  }) { _, _ ->
    var n by local(float1(0.1f))
    var sum by local(float1(0f))
    val before = n
    loop(count = float1(2f), maxIterations = 2) {
      loop(count = float1(2f), maxIterations = 2) { sum = sum + before }
      n = n + 0.05f
    }
    half4(half3(float3(sum, float1(0f), float1(0f))), half(1f))
  },
  traced("local copied before a branch writes it", expected = { x, _ ->
    if (x >= 16) RED else BLUE
  }) { _, xy ->
    var c by local(red)
    val old = c
    branch(xy.x greaterThan 16f) {
      c = blue
      old
    } Else {
      c = blue
      c
    }
  },
  traced("guard that samples and writes only where it ends", expected = { x, y ->
    if (x >= 16) corpusContent(x - 16, y) else RED
  }) { content, xy ->
    var p by local(xy)
    guard(xy.x greaterThan 16f) {
      p = float2(p.x - 16f, p.y)
      content.eval(p)
    }
    branch(p.x lessThan 16f) { red } Else { blue }
  },
  traced("local read in a shaderFunction before a write", expected = { _, _ ->
    Rgb(0.25f, 0f, 0f)
  }) { _, _ ->
    val first by shaderFunction(Float1, Float1) { v ->
      var x by local(v)
      val old = x
      x = x * 2f
      old
    }
    half4(half3(float3(first(float1(0.25f)), float1(0f), float1(0f))), half(1f))
  },

  // A value that is used more than once gets one variable, in a place where it is still the same value.
  traced("coordinate rotated 16 times", expected = { _, _ -> Rgb(0.5f, 0f, 0f) }) { _, _ ->
    var p = float2(0.5f, 0f)
    repeat(16) {
      // 16 quarter turns end where they began.
      p = float2(p.x * 0f - p.y, p.x + p.y * 0f)
    }
    half4(half3(float3(p.x, float1(0f), float1(0f))), half(1f))
  },
  traced("sum of 64 deep samples", expected = { x, y -> corpusContent(x, y) }) { content, xy ->
    var sum = half4(0f)
    unroll(64) { sum = sum + content.eval(xy) }
    half4((sum * half(1f / 64f)).rgb, half(1f))
  },
  traced("equal expressions around a write", expected = { _, _ -> Rgb(0.6f, 0f, 0f) }) { _, _ ->
    var v by local(float1(0.1f))
    val before = v * 2f + v * 2f
    v = v + 0.1f - 0.15f
    half4(half3(float3(before + v * 2f + v * 2f, float1(0f), float1(0f))), half(1f))
  },
  traced("equal expressions around a loop that writes", expected = { _, _ ->
    Rgb(0.7f, 0f, 0f)
  }) { _, _ ->
    var v by local(float1(0.05f))
    var sum by local(v * 2f) // 0.1
    loop(count = float1(2f), maxIterations = 2) {
      sum = sum + v * 2f // 0.1, then 0.2
      v = v + 0.05f
    }
    half4(half3(float3(sum + v * 2f, float1(0f), float1(0f))), half(1f))
  },
  traced("equal expressions in both arms", expected = { x, _ ->
    if (x >= 16) Rgb(0.8f, 0f, 0f) else Rgb(0.4f, 0f, 0f)
  }) { _, xy ->
    var v by local(float1(0.1f))
    val out = branch(xy.x greaterThan 16f) {
      v = v + 0.1f
      v * 2f + v * 2f
    } Else {
      v * 2f + v * 2f
    }
    half4(half3(float3(out, float1(0f), float1(0f))), half(1f))
  },
  traced("sample kept through nested loops", expected = { x, y ->
    corpusContent(x, y)
  }) { content, xy ->
    var p by local(xy)
    var sum by local(half4(0f))
    val fixed = content.eval(p)
    loop(count = float1(2f), maxIterations = 2) {
      loop(count = float1(2f), maxIterations = 2) { sum = sum + fixed * half(0.25f) }
      p = p + 100f
    }
    half4(sum.rgb, half(1f))
  },
  traced("sample that moves in a loop", expected = { x, y ->
    if (x < 16) corpusContent(x + 1, y) else corpusContent(x - 1, y)
  }) { content, xy ->
    var p by local(xy)
    var last by local(half4(0f))
    loop(count = float1(2f), maxIterations = 2) {
      last = content.eval(p)
      p = p + float2(select(xy.x lessThan 16f, float1(1f), float1(-1f)), float1(0f))
    }
    half4(last.rgb, half(1f))
  },
  traced("If and Else as statements", expected = { x, y ->
    Rgb(if (x >= 16) 0.8f else 0.4f, if (x >= 16 || y < 16) 0f else 1f, 0f)
  }) { _, xy ->
    var red by local(float1(0.2f))
    var green by local(float1(0f))
    val before = red
    If(xy.x greaterThan 16f) {
      red = red * 4f
    } Else {
      red = red + before
      If(xy.y greaterThan 16f) { green = float1(1f) }
    }
    half4(half3(float3(red, green, float1(0f))), half(1f))
  },
  traced("locals of the other types", expected = { x, y ->
    Rgb(0.25f, if (x >= 16) 0.5f else 0f, if (x >= 16 && y >= 16) 1f else 0f)
  }) { _, xy ->
    var f3 by local(float3(0f, 0f, 0f))
    var f4 by local(float4(0f, 0f, 0f, 0f))
    var h1 by local(half(0f))
    var h3 by local(half3(0f, 0f, 0f))
    var isRight by local(xy.x greaterThan 16f)
    f3 = float3(0.25f, 0f, 0f)
    f4 = float4(f3, 1f)
    If(isRight) { h1 = half(0.5f) }
    isRight = isRight and (xy.y greaterThan 16f)
    If(isRight) { h3 = half3(0f, 0f, 1f) }
    half4(half3(f4.xyz) + half3(half(0f), h1, half(0f)) + h3, half(f4.w))
  },
  traced("select of every type", expected = { x, _ ->
    if (x >= 16) Rgb(0.5f, 0.25f, 1f) else Rgb(0.25f, 0.5f, 0f)
  }) { _, xy ->
    val isRight = xy.x greaterThan 16f
    // Each value is undone by the next one, so a swapped pair of arguments changes the picture.
    val f1 = select(isRight, 0.5f, 0.25f)
    val f2 = select(isRight, float2(0.25f, 1f), float2(0.5f, 0f))
    val f3 = select(isRight, float3(f2.y, f2.x, f1), float3(f2.x, f1, f2.y))
    val f4 = select(isRight, float4(f3.z, f3.y, f3.x, 1f), float4(f3.y, f3.x, f3.z, 1f))
    val h1 = select(isRight, half(f4.x), half(f4.y))
    val h3 = select(
      isRight,
      half3(h1, half(f4.y), half(f4.z)),
      half3(half(f4.x), h1, half(f4.z)) * 0.5f,
    )
    val isLeft = select(isRight, xy.x lessThan 0f, xy.x lessThan 16f)
    select(isLeft, half4(h3 * 2f, half(1f)), half4(h3, half(1f)))
  },
  traced("array read by the index of a loop", expected = { x, _ ->
    // Half of 0.1 + 0.2 + 0.3 for each step of the inner loop.
    Rgb(if (x >= 16) 0.6f else 0.3f, 0.4f, 0f)
  }) { _, xy ->
    var sum by local(float1(0f))
    var last by local(float1(0f))
    loop(count = float1(3f), maxIterations = 4) { i ->
      loop(count = select(xy.x greaterThan 16f, 2f, 1f), maxIterations = 3) { j ->
        sum = sum + weights[i] * 0.5f + (weights[j] - weights[j])
      }
    }
    loop(count = float1(4f), maxIterations = weights.size) { i -> last = weights[i] }
    half4(half3(float3(sum, last, float1(0f))), half(1f))
  },
  traced("value computed again after a write in a nested block", expected = { x, _ ->
    Rgb(if (x >= 16) 0.8f else 0.4f, 0.8f, 0f)
  }) { _, xy ->
    var v by local(float1(0.1f))
    var w by local(float1(0.1f))
    var red by local(v * 2f)
    var green by local(w * 2f)
    If(xy.x greaterThan 16f) { If(xy.y greaterThan -1f) { v = float1(0.3f) } }
    loop(count = float1(2f), maxIterations = 2) {
      loop(count = float1(1f), maxIterations = 2) { w = w + 0.1f }
    }
    red = red + v * 2f
    green = green + w * 2f
    half4(half3(float3(red, green, float1(0f))), half(1f))
  },
)
