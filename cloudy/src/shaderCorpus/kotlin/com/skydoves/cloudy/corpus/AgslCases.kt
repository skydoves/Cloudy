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
import com.skydoves.cloudy.LiquidGlassSource
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms

private class NoUniforms : ShaderUniforms()

private class WeightUniforms : ShaderUniforms() {
  @Suppress("unused")
  val weights by uniform(floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f))
}

private val RED = Rgb(1f, 0f, 0f)
private val GREEN = Rgb(0f, 1f, 0f)

private fun agsl(
  name: String,
  source: String,
  vararg known: KnownDefect,
  uniforms: () -> ShaderUniforms = ::NoUniforms,
  expected: (x: Int, y: Int) -> Rgb,
) = ShaderCase(
  name = name,
  shader = MirageShader.imageFilter(name, uniforms, agsl = source, sksl = source),
  known = known.toSet(),
  expected = expected,
)

/** [agsl] whose `main` is only [body]. */
private fun agslMain(
  name: String,
  body: String,
  vararg known: KnownDefect,
  expected: (x: Int, y: Int) -> Rgb,
) = agsl(name, "half4 main(float2 xy) { $body }", *known, expected = expected)

/** Hand-written sources, one per language feature that Skia accepts. */
internal val agslCases: List<ShaderCase> = listOf(
  agslMain("float arithmetic", "return half4(content.eval(xy).rgb * 0.5 + 0.25, 1.0);") { x, y ->
    corpusContent(x, y) * 0.5f + Rgb(0.25f, 0.25f, 0.25f)
  },
  agslMain("swizzle read", "return content.eval(xy).bgra;") { x, y ->
    corpusContent(x, y).let { Rgb(it.b, it.g, it.r) }
  },
  agslMain("swizzle write", "half4 c = content.eval(xy); c.rb = c.br; return c;") { x, y ->
    corpusContent(x, y).let { Rgb(it.b, it.g, it.r) }
  },
  agslMain("resolution", "return half4(half(xy.x / mirageResolution.x), 0.0, 0.0, 1.0);") { x, _ ->
    Rgb((x + 0.5f) / CORPUS_SIZE, 0f, 0f)
  },
  agslMain(
    "if and else",
    "half4 c; if (xy.x > 16.0) { c = half4(1.0, 0.0, 0.0, 1.0); } " +
      "else { c = half4(0.0, 1.0, 0.0, 1.0); } return c;",
  ) { x, _ -> if (x >= 16) RED else GREEN },
  agslMain(
    "early return",
    "if (xy.y > 16.0) { return half4(1.0, 0.0, 0.0, 1.0); } return half4(0.0, 1.0, 0.0, 1.0);",
  ) { _, y -> if (y >= 16) RED else GREEN },
  agslMain(
    "loop with break and continue",
    "float v = 0.0; for (int i = 0; i < 8; i++) { if (i == 1) { continue; } " +
      "if (i > 4) { break; } v += 0.2; } return half4(v, 0.0, 0.0, 1.0);",
  ) { _, _ -> Rgb(0.8f, 0f, 0f) },
  agslMain(
    "switch",
    "int k = xy.x > 16.0 ? 1 : 0; half4 c; switch (k) { case 0: c = half4(0.0, 1.0, 0.0, 1.0); " +
      "break; default: c = half4(1.0, 0.0, 0.0, 1.0); } return c;",
  ) { x, _ -> if (x >= 16) RED else GREEN },
  agslMain(
    "integer variable",
    "int n = 3; return half4(float(n / 2) * 0.5, 0.0, 0.0, 1.0);",
  ) { _, _ -> Rgb(0.5f, 0f, 0f) },
  agslMain(
    "local array",
    "float k[2]; k[0] = 0.25; k[1] = 0.5; return half4(k[0], k[1], 0.0, 1.0);",
  ) { _, _ -> Rgb(0.25f, 0.5f, 0f) },
  agslMain("mat2", "return content.eval(mat2(0.0, 1.0, 1.0, 0.0) * xy);") { x, y ->
    corpusContent(y, x)
  },
  agslMain(
    "vector equality",
    "return xy == float2(0.5, 0.5) ? half4(1.0, 0.0, 0.0, 1.0) : half4(0.0, 1.0, 0.0, 1.0);",
  ) { x, y -> if (x == 0 && y == 0) RED else GREEN },
  agsl(
    "struct",
    "struct Tone { float gain; half4 color; };\n" +
      "half4 main(float2 xy) { Tone t; t.gain = 0.5; t.color = half4(1.0); " +
      "return half4(t.color.rgb * t.gain, 1.0); }",
  ) { _, _ -> Rgb(0.5f, 0.5f, 0.5f) },
  agsl(
    "out parameter",
    "void halve(in float a, out float b) { b = a * 0.5; }\n" +
      "half4 main(float2 xy) { float v; halve(1.0, v); return half4(v, 0.0, 0.0, 1.0); }",
  ) { _, _ -> Rgb(0.5f, 0f, 0f) },
  agsl(
    "constant global",
    "const float GAIN = 0.5;\nhalf4 main(float2 xy) { return half4(GAIN, 0.0, 0.0, 1.0); }",
  ) { _, _ -> Rgb(0.5f, 0f, 0f) },
  agsl(
    "overload for int and float",
    "float pick(int n) { return 0.25; }\nfloat pick(float n) { return 0.75; }\n" +
      "half4 main(float2 xy) { return half4(pick(1), pick(1.0), 0.0, 1.0); }",
  ) { _, _ -> Rgb(0.25f, 0.75f, 0f) },
  agsl(
    "uniform array in a loop",
    "half4 main(float2 xy) { float v = 0.0; " +
      "for (int i = 0; i < 3; i++) { v += weights[i]; } return half4(v, weights[3], 0.0, 1.0); }",
    uniforms = ::WeightUniforms,
  ) { _, _ -> Rgb(0.6f, 0.4f, 0f) },
  agslMain(
    "name that GLSL ES reserves",
    "float filter = 0.5; float sample = 0.25; return half4(filter, sample, 0.0, 1.0);",
  ) { _, _ -> Rgb(0.5f, 0.25f, 0f) },

  // Integer constants where a float is needed.
  agslMain(
    "integer constant initializer",
    "float v = 1; return half4(v, 0, 0, 1);",
  ) { _, _ -> RED },
  agslMain(
    "integer constant operand",
    "return half4(half(xy.x / 32), 0.0, 0.0, 1.0);",
  ) { x, _ -> Rgb((x + 0.5f) / 32, 0f, 0f) },
  agslMain(
    "integer constant argument",
    "return half4(max(xy.x / 32.0 - 0.5, 0), 0.0, 0.0, 1.0);",
  ) { x, _ -> Rgb((x + 0.5f) / 32 - 0.5f, 0f, 0f) },
  agslMain(
    "integer constants in a ternary",
    "float v = xy.x > 16 ? 1 : 0; return half4(v, 0.0, 0.0, 1.0);",
  ) { x, _ -> if (x >= 16) RED else Rgb(0f, 0f, 0f) },
  agslMain(
    "integer division stays an integer",
    "float v = 1 / 2; return half4(v, 1.0, 0.0, 1.0);",
  ) { _, _ -> GREEN },
  agslMain(
    "integer constant in a compound assignment",
    "float v = 0.0; v += 1; return half4(v, 0.0, 0.0, 1.0);",
  ) { _, _ -> RED },
  agsl(
    "integer constant global and return value",
    "const float ONE = 1;\nfloat zero() { return 0; }\n" +
      "half4 main(float2 xy) { return half4(ONE, zero(), 0.0, 1.0); }",
  ) { _, _ -> RED },

  // Type names and functions that GLSL ES spells differently or lacks.
  agslMain(
    "float2x2",
    "return content.eval(float2x2(0.0, 1.0, 1.0, 0.0) * xy);",
  ) { x, y -> corpusContent(y, x) },
  agslMain(
    "half3x3",
    "half3x3 m = half3x3(0.5); return half4(m * content.eval(xy).rgb, 1.0);",
  ) { x, y -> corpusContent(x, y) * 0.5f },
  agslMain(
    "int2 and bool2",
    "int2 i = int2(1, 2); bool2 b = lessThan(xy, float2(16.0)); " +
      "return half4(all(b) ? 1.0 : 0.0, float(i.y) * 0.25, 0.0, 1.0);",
  ) { x, y -> Rgb(if (x < 16 && y < 16) 1f else 0f, 0.5f, 0f) },
  agslMain(
    "short",
    "short n = 1; return half4(float(n), 0.0, 0.0, 1.0);",
  ) { _, _ -> RED },
  agslMain(
    "saturate",
    "return half4(half(saturate(xy.x / 16.0)), 0.0, 0.0, 1.0);",
  ) { x, _ -> Rgb((x + 0.5f) / 16, 0f, 0f) },
  agslMain("unpremul", "return unpremul(content.eval(xy));") { x, y ->
    corpusContent(x, y)
  },
  // 0 and 1 are the same in both color spaces, so the picture does not depend on the working space.
  agslMain(
    "color space conversions",
    "return half4(fromLinearSrgb(toLinearSrgb(half3(1.0, 0.0, 1.0))), 1.0);",
  ) { _, _ -> Rgb(1f, 0f, 1f) },
  agsl(
    "overload for half and float",
    "half tone(half v) { return 0.25; }\nfloat tone(float2 v) { return 0.5; }\n" +
      "float tone(float v) { return 0.75; }\n" +
      "half4 main(float2 xy) { half h = 1.0; return half4(tone(h), tone(xy), tone(xy.x), 1.0); }",
  ) { _, _ -> Rgb(0.25f, 0.5f, 0.75f) },
  agsl(
    "overload of a built-in function",
    "half3 mix(half3 a, half3 b, half3 c, half t) { return a * t; }\n" +
      "half4 main(float2 xy) { return half4(mix(half3(1.0), half3(0.0), half3(0.0), 0.5), 1.0); }",
  ) { _, _ -> Rgb(0.5f, 0.5f, 0.5f) },

  // Swizzles that GLSL ES does not have.
  agslMain("swizzle ending in 1", "return content.eval(xy).rgb1;") { x, y ->
    corpusContent(x, y)
  },
  agslMain(
    "swizzle with 0 and 1 inside",
    "return content.eval(xy).g0r1;",
  ) { x, y -> corpusContent(x, y).let { Rgb(it.g, 0f, it.r) } },
  agslMain(
    "swizzle of a scalar",
    "float v = xy.x / 32.0; return half4(v.xxx, 1.0);",
  ) { x, _ -> ((x + 0.5f) / 32).let { Rgb(it, it, it) } },
  agslMain(
    "LTRB swizzle",
    "float4 r = float4(1.0, 0.0, 0.5, 1.0); return half4(r.LTRB);",
  ) { _, _ -> Rgb(1f, 0f, 0.5f) },

  // Layout and comments that the translation trips over.
  agslMain("space before eval", "return content .eval(xy);") { x, y ->
    corpusContent(x, y)
  },
  agslMain("line break before eval", "return content\n    .eval(xy);") { x, y ->
    corpusContent(x, y)
  },
  agsl(
    "in on the main parameter",
    "half4 main(in float2 xy) { return content.eval(xy); }",
  ) { x, y -> corpusContent(x, y) },
  agsl(
    "comment in the main signature",
    "half4 main(float2 xy /* px */) { return content.eval(xy); }",
  ) { x, y -> corpusContent(x, y) },
  agsl(
    "return in a comment",
    "half4 main(float2 xy) {\n  // the return value is premultiplied\n" +
      "  return content.eval(xy);\n}",
  ) { x, y -> corpusContent(x, y) },
  agsl(
    "function defined after main",
    "half4 dim(half4 c);\nhalf4 main(float2 xy) { return dim(content.eval(xy)); }\n" +
      "half4 dim(half4 c) { return half4(c.rgb * 0.5, 1.0); }",
  ) { x, y -> corpusContent(x, y) * 0.5f },
  // Adds a third of a step, so that rounding cannot turn the smallest value into the largest.
  agsl(
    "dither of the liquid glass near the lens center and 2500 px away",
    LiquidGlassSource.GRAIN +
      "half4 main(float2 xy) { float2 p = floor(xy); " +
      "float3 v = float3(grain(p - 16.0), grain(p + float2(-2500.0, 2468.0)), " +
      "grain(p + float2(2468.0, -2500.0))); return half4(half3(fract(v + 1.0 / 6117.0)), 1.0); }",
  ) { x, y ->
    Rgb(grain(x - 16, y - 16), grain(x - 2500, y + 2468), grain(x + 2468, y - 2500))
  },
)

/** [LiquidGlassSource.GRAIN] in whole numbers. */
private fun grain(x: Int, y: Int): Float {
  fun shuffle(n: Int): Int = n.mod(2039).let { it * it % 2039 * it % 2039 }
  return shuffle(shuffle(x + 823) + y) / 2039f
}

/** Reads outside the content. The alpha is dropped, so transparent shows as black. */
internal val edgeCases: List<ShaderCase> = listOf(
  edgeCase("past the right and bottom edge", 8f, 8f),
  edgeCase("past the left and top edge", -8f, -8f),
  edgeCase("half a pixel over the edge", 0.5f, 0.5f),
  agslMain(
    "coordinates limited to the content",
    "float2 p = clamp(xy + 8.0, float2(0.5), mirageResolution - 0.5); return content.eval(p);",
  ) { x, y -> corpusContent(minOf(x + 8, CORPUS_SIZE - 1), minOf(y + 8, CORPUS_SIZE - 1)) },
)

private fun edgeCase(name: String, dx: Float, dy: Float) = agslMain(
  name,
  "return half4(content.eval(xy + float2($dx, $dy)).rgb, 1.0);",
) { x, y -> sampledContent(x + 0.5f + dx, y + 0.5f + dy) }
