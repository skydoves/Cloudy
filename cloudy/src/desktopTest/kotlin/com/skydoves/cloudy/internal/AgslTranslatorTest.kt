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

package com.skydoves.cloudy.internal

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.FilterShader
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.TestShaders
import com.skydoves.cloudy.corpus.CORPUS_SIZE
import com.skydoves.cloudy.corpus.Glslang
import com.skydoves.cloudy.corpus.KnownDefect
import com.skydoves.cloudy.corpus.agslCases
import com.skydoves.cloudy.corpus.checkCorpus
import com.skydoves.cloudy.corpus.drawOverCorpusContent
import com.skydoves.cloudy.corpus.edgeCases
import com.skydoves.cloudy.corpus.tracedCases
import com.skydoves.cloudy.edsl.EmptyUniforms
import com.skydoves.cloudy.edsl.float1
import com.skydoves.cloudy.edsl.float3
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.half3
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.local
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.times
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The translation is checked twice. GLSL ES must compile, and Skia, which also reads GLSL ES type names,
 * must draw the translated code like the original.
 */
internal class AgslTranslatorTest :
  FunSpec({

    test("two snapshots across repeated local writes agree with the arithmetic oracle") {
      for (start in listOf(0f, 0.125f, 0.25f)) {
        for (step in listOf(0.125f, 0.25f)) {
          val shader = MirageShader.imageFilter("snapshots", ::EmptyUniforms) { _, _ ->
            var v by local(float1(start))
            val first = v * 0.5f
            v = v + step
            val second = v * 0.5f
            v = v + step
            half4(half3(float3(first, second, v)), half(1f))
          }
          val source = MirageCompiler.compile(shader, Dialect.Agsl).source
          source shouldBe MirageCompiler.compile(shader, Dialect.GlslEs).source
          if (Glslang.isUsable) glslError(source) shouldBe null
          val channels = listOf(start / 2, (start + step) / 2, start + 2 * step)
          for (translate in listOf(false, true)) {
            val pixel = draw(shader, translate)(0, 0)
            for ((i, expected) in channels.withIndex()) {
              val actual = pixel shr (16 - 8 * i) and 255
              abs(actual - (expected * 255).roundToInt()) shouldBeInRange 0..1
            }
          }
        }
      }
    }

    val corpus = agslCases + edgeCases + tracedCases
    val presets = listOf(TestShaders.ThinFilm, TestShaders.Duotone)

    test("the corpus translates to GLSL ES that compiles").config(enabled = Glslang.isUsable) {
      corpus.mapNotNull { case ->
        val source = MirageCompiler.compile(case.shader, Dialect.GlslEs).source
        glslError(source)?.let { "${case.name}: $it" }
      }.shouldBeEmpty()
    }

    test("Skia draws the translated corpus like the expected pictures") {
      checkCorpus(corpus, setOf(KnownDefect.DrawsWrong)) { draw(it.shader, translate = true) }
        .shouldBeEmpty()
    }

    for (gap in listOf(" ", "/**/")) {
      test("bind density and resolution after '$gap' when drawing") {
        val kernel = """
          float density() { return${gap}mirageDensity; }
          float2 size() { return${gap}mirageResolution; }
          half4 main(float2 p) {
            return density() == 1.0 && size() == float2($CORPUS_SIZE.0) ? half4(1.0) : half4(0.0);
          }
        """.trimIndent()
        val shader = MirageShader.imageFilter("comment", { object : ShaderUniforms() {} }, kernel)
        draw(shader)(0, 0) shouldBe 0xFFFFFFFF.toInt()
        draw(shader, translate = true)(0, 0) shouldBe 0xFFFFFFFF.toInt()
      }
    }

    test("the presets keep their picture").config(enabled = Glslang.isUsable) {
      for (preset in presets) {
        val source = MirageCompiler.compile(preset, Dialect.GlslEs).source
        glslError(source) shouldBe null
        differenceOf(draw(preset), draw(preset, translate = true)) shouldBe null
      }
    }

    for ((name, source) in SNIPPETS) {
      test("same picture after the translation: $name") {
        val declared = UNIFORMS + source
        differenceOf(drawSnippet(declared), drawSnippet(asSksl(translateAgsl(declared)))) shouldBe
          null
      }
    }

    test("the snippets translate to GLSL ES that compiles").config(enabled = Glslang.isUsable) {
      SNIPPETS.mapNotNull { (name, source) -> glslError(UNIFORMS + source)?.let { "$name: $it" } }
        .shouldBeEmpty()
    }

    // Skia picks the cheapest conversion, and the overload declared first when two cost the same.
    for (declared in listOf("FH", "HF", "FI", "IF", "HI", "IH", "FHI", "IHF")) {
      test("overloads declared as $declared are picked like Skia does") {
        val overloads = declared.map { OVERLOADS.getValue(it) }.joinToString("")
        for (argument in ARGUMENTS) {
          if (argument in INTEGERS && 'I' !in declared) continue
          val source = UNIFORMS + overloads + "half4 main(float2 xy) { half h = 0.5; int i = 1; " +
            "short s = 1; return half4(f($argument), 0.0, 0.0, 1.0); }"
          val difference =
            differenceOf(drawSnippet(source), drawSnippet(asSksl(translateAgsl(source))))
          (argument to difference) shouldBe (argument to null)
        }
      }
    }

    // Skia draws into a bitmap without a color space here, where its own conversions change nothing.
    test("the color space conversions use the sRGB curve") {
      fun draw(rgb: String) =
        drawSnippet(asSksl(translateAgsl(UNIFORMS + main("return half4($rgb, 1);"))))
      val linear = draw("toLinearSrgb(content.eval(xy).rgb)")
      val roundTrip = draw("fromLinearSrgb(toLinearSrgb(content.eval(xy).rgb))")
      for (x in 0 until CORPUS_SIZE) {
        val red = x * 8 / 255f
        val curve = if (red <= 0.04045f) red / 12.92f else ((red + 0.055f) / 1.055f).pow(2.4f)
        val expected = (curve * 255).roundToInt()
        (linear(x, 0) shr 16 and 0xFF) shouldBeInRange expected - 1..expected + 1
        (roundTrip(x, 0) shr 16 and 0xFF) shouldBeInRange x * 8 - 1..x * 8 + 1
      }
    }

    test("comments and line numbers survive") {
      val source = "uniform shader content;\n" +
        "// half4 a = saturate(b);\n" +
        "half4 main(float2 xy) {\n" +
        "  /* float2 */ float2 p = xy * 2; // half\n" +
        "  return content\n" +
        "    .eval(p).rgb1;\n" +
        "}\n"
      translateAgsl(source).body shouldBe "  \n" +
        "// half4 a = saturate(b);\n" +
        "vec4 _glesMain(vec2 xy) {\n" +
        "  /* float2 */ vec2 p = xy * 2.0; // half\n" +
        "  return vec4(_glesSampleContent\n" +
        "    (p).xyz, 1.0);\n" +
        "}\n"
    }

    // Skia does not join lines, so comparing pictures would not notice.
    test("a comment that ends in a backslash does not swallow the next line") {
      val body = main("return half4(0.5); // path\\\n") + "// end \\"
      translateAgsl(body).body shouldNotContain "\\"
    }

    test("every prefix of a source is translated or refused") {
      val source = "struct S { float a; };\nlayout(color) uniform float4 tint;\n" +
        "uniform shader content;\nfloat f(in float a[2]) { return a[0]; }\n" +
        main(
          "for (int i = 0; i < 3; i++) { if (i > 1) break; else continue; } /* c */ " +
            "switch (1) { case 0: default: ; } return content.eval(xy ? 1 : .5).r01g;",
        )
      for (end in source.indices) {
        try {
          translateAgsl(source.substring(0, end))
        } catch (_: UnsupportedAgslException) {
        }
      }
    }

    for ((source, message) in REJECTED) {
      test("rejected: $message") {
        shouldThrow<UnsupportedAgslException> { translateAgsl(source) }.message shouldBe message
      }
    }
  })

private const val UNIFORMS = "uniform shader content;\nuniform float w[4];\nuniform int count;\n" +
  "uniform float2 mirageResolution;\n"

private val OVERLOADS = mapOf(
  'F' to "float f(float a) { return 1.0; }\n",
  'H' to "float f(half a) { return 0.5; }\n",
  'I' to "float f(int a) { return 0.2; }\n",
)

private val INTEGERS = listOf("i", "s", "s + i", "i + s", "s + 1", "1 + s", "s + s")

private val ARGUMENTS = INTEGERS + listOf(
  "0.5", "1", "h", "xy.x", "h * 2.0", "h * xy.x", "0.5 * 0.5", "1 + 1", "xy.x > 1.0 ? 1.0 : 0.5",
  "(1)", "-1", "h + 1", "max(0.5, 0.25)", "max(1, 2)", "abs(h)", "length(xy)", "float2(1).x",
  "dot(half3(1), half3(1))", "content.eval(xy).r", "(half2(1) * xy).x", "0.5.x", "f(1)",
)

private val REJECTED = listOf(
  "half4 main(float2 xy) {\n  while (true) {}\n}" to "line 2: a 'while' statement",
  "half4 main(float2 xy) {\n\n  do {} while (true);\n}" to "line 3: a 'do' statement",
  "half4 main(float2 xy) { int i = 5 % 3; }" to "line 1: '%' where ';' is expected",
  "half4 main(float2 xy) {\n  uint i;\n}" to "line 2: the name 'uint'",
  "half4 main(float2 xy) { return half4(1.0); " to "line 1: a missing '}'",
  "uniform shader noise;\nhalf4 main(float2 xy) { return noise.eval(xy); }" to
    "line 1: the texture 'noise'",
  "half4 main(float2 xy) { return xy.xk; }" to "line 1: '.xk'",
  "#version 300 es\nhalf4 main(float2 xy) { return half4(1.0); }" to
    "line 1: '#' where a name is expected",
  "float f() { return 1.0; }" to "line 1: a source without a main function",
  "float step(float a, half b) { return 0.25; }\nhalf4 main(float2 xy) { return half4(step(xy.x, xy.y)); }"
    to "line 2: a call of 'step', which may mean the built-in function",
  "float pow(float a, int b) { return 0.25; }\nhalf4 main(float2 xy) { return half4(pow(xy.x, 2)); }"
    to "line 2: a call of 'pow', which may mean the built-in function",
  main("float v = 0xFFFFFFFF;") to "line 1: the number 0xFFFFFFFF",
  main("float v = float(3000000000);") to "line 1: the number 3000000000",
  "layout(color" to "line 1: a layout without its ')'",
  "layout" to "line 1: a layout without its ')'",
  main("return half4(xy.xy01z);") to "line 1: '.xy01z'",
  main("return half4(0.5);") + "\n/* abc" to "line 3: a comment without its end",
  main("return half4(${"(".repeat(20_000)}") to "line 1: code nested deeper than 100 levels",
  main("{".repeat(20_000)) to "line 1: code nested deeper than 100 levels",
  main("float v = ${"-(".repeat(20_000)}") to "line 1: code nested deeper than 100 levels",
  "struct S { float a; } s;" to "line 1: a variable declared together with its struct",
  "uniform float a, content;" to "line 1: a uniform called 'content' in a list",
  "uniform float a, mirageResolution;" to
    "line 1: a uniform called 'mirageResolution' in a list",
  main("float v = \u0661;") to "line 1: '\u0661' in an expression",
  main("return xy.\u0661;") to "line 1: '\u0661' where a name is expected",
  "uniform float content;" to "line 1: a uniform called 'content'",
  "float step(float a, half b) { return 0.25; }\nhalf4 main(float2 xy) {\n" +
    "  return half4(step(toLinearSrgb(float3(xy.x)).x, half(xy.y)));\n}" to
    "line 3: a call of 'step', which may mean the built-in function",
  "uniform float mirageResolution;" to "line 1: the type of 'mirageResolution'",
  "float f(float a[2]) { return 0.0; }\nfloat f(float a[3]) { return 1.0; }" to
    "line 2: functions 'f' that differ only in an array size",
)

private fun glslError(source: String): String? =
  Glslang.errorOf(translateAgsl(source).fragmentShader())

/** [translation] with an entry point and a content that Skia understands. */
private fun asSksl(translation: GlslEsTranslation): String =
  "uniform shader content;\nuniform float2 _glesResolution;\n" +
    "vec4 _glesSampleContent(vec2 p) { return content.eval(p); }\n" +
    translation.helpers + translation.body +
    "\nhalf4 main(float2 xy) { return half4($ENTRY_POINT(xy)); }"

private fun draw(shader: FilterShader<*>, translate: Boolean = false): (x: Int, y: Int) -> Int {
  val original = MirageCompiler.compile(shader, Dialect.GlslEs)
  val compiled = original.withSource(
    if (translate) asSksl(translateAgsl(original.source)) else original.source,
  )
  val program = checkNotNull(createBackendProgram(compiled))
  val sink = program.uniformSink()
  bindUniformsInto(
    if (translate) RenamedUniforms(sink) else sink,
    CachedProgram(compiled, program),
    shader.uniformsFactory(),
    uniformsBlock = null,
    width = CORPUS_SIZE.toFloat(),
    height = CORPUS_SIZE.toFloat(),
    density = 1f,
    time = 0f,
  )
  return drawOverCorpusContent(program.builder)::getColor
}

private fun drawSnippet(source: String): (x: Int, y: Int) -> Int {
  val builder = RuntimeShaderBuilder(RuntimeEffect.makeForShader(source))
  val size = CORPUS_SIZE.toFloat()
  builder.uniform("w", floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f))
  builder.uniform("count", 3)
  if ("uniform float2 mirageResolution" in source) builder.uniform("mirageResolution", size, size)
  if ("uniform float2 _glesResolution" in source) builder.uniform("_glesResolution", size, size)
  return drawOverCorpusContent(builder)::getColor
}

private fun differenceOf(expected: (Int, Int) -> Int, actual: (Int, Int) -> Int): String? {
  for (y in 0 until CORPUS_SIZE) {
    for (x in 0 until CORPUS_SIZE) {
      val (a, b) = expected(x, y) to actual(x, y)
      if (listOf(24, 16, 8, 0).any { abs((a shr it and 0xFF) - (b shr it and 0xFF)) > 1 }) {
        return "${b.toHexString()} instead of ${a.toHexString()} at ($x, $y)"
      }
    }
  }
  return null
}

/** Writes each uniform under the name that the translation gave it. */
private class RenamedUniforms(private val sink: UniformSink) : UniformSink by sink {
  private fun rename(name: String) = if (name ==
    FrameUniform.Resolution.uniformName
  ) {
    "_glesResolution"
  } else {
    MirageGlslEs.glslName(name)
  }

  override fun float(name: String, v: Float) = sink.float(rename(name), v)

  override fun float2(name: String, x: Float, y: Float) = sink.float2(rename(name), x, y)
}

private fun main(body: String) = "half4 main(float2 xy) { $body\n}"

private val SNIPPETS: List<Pair<String, String>> = listOf(
  "integer division" to main("return half4(1 / 2, 3 / 2, 1.0 * 1 / 2, 1);"),
  "integer division in parentheses" to main("return half4(0.25 * (1 + 1), 1.0 * (1 / 2), 0, 1);"),
  "integer division in a vector" to main("return half4(half3(3 / 4), 1);"),
  "integer division times a real" to main("float v = 1 / 2 * xy.x; return half4(v, 0, 0, 1);"),
  "integer variable" to main("int i = 3; return half4(float(i / 2) * 0.5, 0, 0, 1);"),
  "integers in built-in functions" to main(
    "return half4(clamp(xy.x, 0, 1), pow(xy.x, 2) * 0.001, max(1, 0) * 0.5, 1);",
  ),
  "only integers in a built-in function" to main("return half4(mod(3, 2) * 0.5);"),
  "integers for a vector parameter" to main(
    "return half4(half2(clamp(xy / 8, 0, 1)), mix(xy.x, 1, 0) / 32, 1);",
  ),
  "integers in a ternary" to main("return half4(xy.x > 9 ? 1 : 0.5, xy.y > 9 ? 1 : 0, 0, 1);"),
  "ternary as a constructor argument" to main("return half4(half3(xy.x > 2 ? 0 : 1), 1);"),
  "compound assignment" to main("float v = 0; v += 1; v *= 2; v /= 4; v -= 0; return half4(v);"),
  "negative integers" to main("float v = -1; v = v * -1; return half4(v, -(-1), +1, 1);"),
  "subtraction without a space" to main("return half4((xy.x -1) / 32, 0, 0, 1);"),
  "chained assignment" to main("float a; float b; a = b = 1; return half4(a, b, 0, 1);"),
  "assignment as a value" to main("float a = 0; return half4(half3(a = 1), 1);"),
  "comma" to main("float v = (0.5, 1.0); return half4(v);"),
  "octal and hexadecimal" to main(
    "float v = 010; float w = 0x10; return half4(v / 16, w / 32, 0, 1);",
  ),
  "spellings of real numbers" to main("return half4(1., .5, 5e-1, 1E+0);"),
  "real counter" to main(
    "float v = 0; for (float i = 0; i < 4; i += 1) { v += 0.1 * i; } return half4(v);",
  ),
  "counting down" to main("float v = 0; for (int i = 3; i > 0; i--) v += 0.25; return half4(v);"),
  "two updates in a loop" to main(
    "float v = 0; int k = 0; for (int i = 0; i < 3; ++i) { v += 0.1, k++; } return " +
      "half4(v);",
  ),
  "return in a loop" to main(
    "for (int i = 0; i < 3; i++) if (i == 1) return half4(1.0); return half4(0.0);",
  ),
  "switch with an empty last label" to main(
    "switch (1) { case 0: return half4(0.0); default: } return half4(1.0);",
  ),
  "switch with a negative label" to main(
    "switch (-1) { case -1: return half4(1.0); } return half4(0.5);",
  ),
  "uninitialized local" to main("half4 c; if (xy.x > 0) c = half4(1.0); return c;"),
  "local after a block that shadowed it" to
    main("int v = 1; { float v = 0.5; v += 1; } return half4(v / 2, 1, 0, 1);"),
  "shadowed local" to main("int v = 1; { float v = 1; v /= 2; return half4(v); }"),
  "exclusive or" to main("bool b = xy.x > 8 ^^ xy.y > 8; return half4(b ? 1 : 0);"),
  "integer vector" to main(
    "int2 i = int2(1, 2); int3 j = i.xy1; return half4(float(j.z), float(i.y) / 4, 0," +
      " 1);",
  ),
  "integer vector to a real one" to main(
    "float2 v = float2(int2(1, 2)); return half4(v / 2, 0, 1);",
  ),
  "comparison of integer vectors" to main(
    "return half4(all(lessThan(int2(1, 2), int2(3))) ? 1.0 : 0.0);",
  ),
  "comparison with an integer vector" to main(
    "bool2 b = lessThan(xy, float2(4)); return half4(any(b) ? 1 : 0);",
  ),
  "bool vector" to main(
    "bool2 b = not(bool2(true, false)); return half4(b.x ? 1 : 0, b.yx.x ? 1 : 0, 0, " +
      "1);",
  ),
  "short" to main("short i = 1; int k = i; return half4(float(i + k) / 4);"),
  "precision qualifiers" to main(
    "mediump float v = 0.5; const highp float w = 0.25; return half4(v, w, 0, 1);",
  ),
  "constant swizzle" to main(
    "half4 c = content.eval(xy); return half4(c.r1.y, c.0g01.y, c.rr01.x, 1);",
  ),
  "chained constant swizzles" to main("return content.eval(xy).rgb1.bgra.r001;"),
  "swizzle of a scalar with a constant" to main("float g = 0.5; return g.xxx1;"),
  "swizzle that repeats a scalar once" to main("float g = 0.5; return half4(g.xx, g.rr);"),
  "swizzle of a scalar expression" to main("return half4(content.eval(xy).r.xxx, 1);"),
  "swizzle of a sum" to main("return half4((xy + 1).yx / 64, (xy.x + 1).x / 64, 1);"),
  "write to a component of a scalar" to main("float v = 0.5; v.x = 1; return half4(v);"),
  "write through a swizzle" to main("half4 c = content.eval(xy); c.LT = c.TL; c.b *= 2; return c;"),
  "swizzle of a constructor" to main("return half4(1.0, 0.5, 0.0, 1.0).gr01;"),
  "matrices" to main(
    "float2x2 m = float2x2(0.8, -0.6, 0.6, 0.8); float2 p = m * xy * 2 / 64; m *= 2; " +
      "m[0] = float2(1); return half4(p.x, m[1].y / 4, m[0][0], 1);",
  ),
  "vector times matrix" to main("return half4(half2(xy * float2x2(0, 1, 1, 0) / 32), 0, 1);"),
  "matrix of integers" to main(
    "float3x3 m = float3x3(1, 0, 0, 0, 1, 0, 0, 0, 1); return half4(half3(m * " +
      "float3(xy, 1) / 32), 1);",
  ),
  "matrix from a smaller one" to main("return half4(half3(float3x3(float2x2(0.5))[0]), 1);"),
  "columns of a matrix" to main("half2x2 q = half2x2(0.5); return half4(q[0], q[1]);"),
  "vector from a matrix" to main("return half4(half2x2(0.5));"),
  "matrix functions" to main(
    "return half4(inverse(mat2(0.5, 0.0, 0.0, 2.0))[1][1], matrixCompMult(mat2(1), " +
      "mat2(0.5))[0][0], 0, 1);",
  ),
  "matrix equality" to main("return mat2(1.0) == mat2(1) ? half4(1) : half4(0);"),
  "array" to main("float k[2]; k[0] = 1; k[1] = 0.5; return half4(k[0], k[1], 0, 1);"),
  "array size after the type" to main(
    "float[2] k; k[0] = 1; k[1 + 0] = 0.5; return half4(k[0], k[1], 0, 1);",
  ),
  "saturate" to main("return half4(half3(saturate(xy.x / 16), saturate(half2(2, -1))), 1);"),
  "saturate of a sum" to main("return saturate(content.eval(xy) * 3 - 1);"),
  "unpremul" to main("return unpremul(content.eval(xy) * 0.5);"),
  "other functions" to main(
    "return half4(atan(xy.y, xy.x), inversesqrt(4.0), exp2(-1.0), radians(57.3));",
  ),
  "geometry functions" to main(
    "return half4(length(xy) / 64, dot(half2(0.5), half2(1)), cross(half3(1, 0, 0), " +
      "half3(0, 1, 0)).z, 1);",
  ),
  "faceforward" to main(
    "return half4(faceforward(0.5, -1.0, 1.0), distance(xy, float2(16)) / 32, 0, 1);",
  ),
  "space around eval" to main("return content . eval ( xy + 1 * 2 ) * 1;"),
  "content of the content" to main("return content.eval( content.eval(xy).rg * 16 );"),
  "comment inside a call" to main("return content /* a.b */ .eval(xy /* px */); // return"),
  "constant swizzle after a line break" to main("return content.eval(xy).rgb\n  .1bgr;"),
  "number right after return" to main("return.5.xxxx;"),
  "shader in parentheses" to main("return ((content)).eval(xy);"),
  "nested empty labels" to main("switch (1) { case 3: {} } return half4(0.5);"),
  "empty statements after the last label" to main("switch (1) { case 4: ; ; } return half4(0.5);"),
  "empty switch" to main("switch (1) {} return half4(0.5);"),
  "qualifiers in any order" to
    "mediump const float h = 0.25;\n" +
    "float f(in const float a, highp const float b, highp in float c) { return a + b + c; }\n" +
    "half4 main(float2 xy) { highp const float v = 0.25; return half4(f(h, v, 0.25)); }",
  "parameter named like the function saturate needs" to
    "float f(float clamp) { return saturate(clamp); }\n" + main("return half4(f(0.5));"),
  "constant initialized next to a variable called clamp" to
    main("float clamp = 0.5; const float k = saturate(2); return half4(k * clamp);"),
  "precision before uniform" to
    "highp uniform float2 unused;\nmediump uniform float unusedToo;\n" +
    main("return half4(0.5);"),
  "overload chosen by the type of a color conversion" to
    "float f(float a) { return 0.75; }\nfloat f(half a) { return 0.25; }\n" +
    main("return half4(f(toLinearSrgb(float3(0.5)).x), f(fromLinearSrgb(float3(0.5)).x), 0, 1);"),
  "overload chosen between int and short" to
    "float f(short a) { return 0.75; }\nfloat f(int a) { return 0.25; }\n" +
    main("int i = 1; short s = 1; return half4(f(s + i), f(i + s), f(s + 1), f(1 + s));"),
  "overload chosen by the type of a ternary" to
    "float f(float a) { return 0.75; }\nfloat f(half a) { return 0.25; }\n" +
    main("half h = 0.5; return half4(f(xy.x > 9 ? h : xy.y), f(xy.x > 9 ? h : h), 0, 1);"),
  "overload that no argument has to be narrowed for" to
    "float f(half a, half b) { return 0.25; }\nfloat f(float a, float b) { return 0.75; }\n" +
    main("half h = 0.5; return half4(f(h, xy.x), f(h, h), 0, 1);"),
  "field called length" to
    "struct S { float length; };\n" + main("S s; s.length = 0.5; return half4(s.length);"),
  "function called content in another scope" to
    main("float content = 0.5; return half4(content);"),
  "function called like a packing function" to
    "float packUnorm2x16(float a) { return a; }\n" + main("return half4(packUnorm2x16(0.5));"),
  "exact call of a function that a built-in one shares its name with" to
    "float step(float a, half b) { return 0.25; }\n" +
    main("half h = 0.5; return half4(step(xy.x, h));"),
  "names of built-in functions" to main(
    "float mix = 0.5; float saturate = 0.25; return half4(mix, saturate, 0, 1);",
  ),
  "names that the translation uses" to main(
    "float _glesResolution = 0.5; float agslx = 0.25; return half4(_glesResolution, " +
      "agslx, 0, 1);",
  ),
  "local that hides the resolution" to main(
    "float mirageResolution = 0.5; return half4(mirageResolution);",
  ),
  "resolution" to main("return half4(half2(xy / mirageResolution), 0, 1);"),
  "integer uniform" to main("return half4(float(count) / 6, w[2], 0, 1);"),
  "comments and prototypes" to
    "/** main(float2 xy) { return */\n" +
    "float g(float a);\n" +
    "// half4 main(float2 xy) { return content.eval(xy); }\n" +
    "half4 main(in float2 p /* px */) {\n" +
    "  // early return here\n" +
    "  return half4(g(1));\n" +
    "}\n" +
    "float g(float a) { return a / 2; }",
  "main without a name for its parameter" to
    "half4 main(float2) { return half4(0.5); }",
  "main that returns float4" to
    "float4 main(float2 xy) { return content.eval(xy); }",
  "constants" to
    "const float K = 1;\n" +
    "const float2 V = float2(1, 0) / 2;\n" +
    "const int N = 3;\n" +
    "const float R = sqrt(4), S = saturate(2);\n" +
    "half4 main(float2 xy) {\n" +
    "  float v = 0;\n" +
    "  for (int i = 0; i < N - 1; i++) v += w[i];\n" +
    "  float k[N];\n" +
    "  k[2] = R / 4;\n" +
    "  switch (N) { case N: return half4(K * v, V.x, k[2], S); }\n" +
    "  return half4(0);\n" +
    "}",
  "global variable" to
    "float g = 0.5;\n" +
    "half4 main(float2 xy) { g += 0.25; return half4(g); }",
  "integer arguments and results" to
    "float one(float2 a, float b) { return 1; }\n" +
    "float two(void) { return 1 / 2; }\n" +
    "half4 main(float2 xy) { return half4(one(xy, 1), two(), 0, 1); }",
  "parameters" to
    "void f(inout float a, out float b, const float c) { a += 0.25; b = c; }\n" +
    "float s(float a[2]) { return a[0] + a[1]; }\n" +
    "half4 main(float2 xy) {\n" +
    "  float a = 0.25; float b; f(a, b, 1);\n" +
    "  float k[2]; k[0] = 0.25; k[1] = 0.25;\n" +
    "  return half4(a, b, s(k), 1);\n" +
    "}",
  "inline functions" to
    "inline float a(float v) { return v; }\n" +
    "noinline half b(half v) { return v; }\n" +
    "half4 main(float2 xy) { return half4(a(1), b(0.5), 0, 1); }",
  "struct" to
    "struct Tone { float gain, filter; half4 color; };\n" +
    "struct Pair { Tone a; float b[2]; };\n" +
    "Tone tone(float gain) { Tone t; t.gain = gain; t.filter = 1; " +
    "t.color = half4(1); return t; }\n" +
    "half4 main(float2 xy) {\n" +
    "  Pair p; p.a = tone(1); p.b[1] = 0.5;\n" +
    "  Tone all[2]; all[1] = p.a;\n" +
    "  return half4(p.a.color.rg1 * p.a.gain * p.b[1], all[1].filter);\n" +
    "}",
  "struct constructor" to
    "struct Tone { float gain; half2 color; };\n" +
    "half4 main(float2 xy) {\n" +
    "  Tone t = Tone(1, half2(0.5));\n" +
    "  return t == Tone(1, half2(0.5)) ? half4(t.color, t.gain, 1) : half4(0);\n" +
    "}",
  "function named like a built-in one" to
    "half3 mix(half3 a, half3 b, half3 c, half t) { return a * t; }\n" +
    "float round(float x, float s) { return floor(x / s + 0.5) * s; }\n" +
    "half3 saturate(half3 c, half k) { return c * k; }\n" +
    "float cross(float2 a, float2 b) { return 0.5; }\n" +
    "half4 main(float2 xy) {\n" +
    "  half3 m = mix(mix(half3(1), half3(0), 0.5), half3(0), half3(0), 0.5);\n" +
    "  return half4(m.r, round(xy.x, 4) / 32, saturate(saturate(half3(2)), 0.5).b, 1) +\n" +
    "    half4(cross(xy, xy), cross(half3(1, 0, 0), half3(0, 1, 0)).x, 0, 0);\n" +
    "}",
  "function named like a GLSL ES keyword" to
    "float filter(float texture) { return texture; }\n" +
    "half4 main(float2 xy) { float sample = filter(1); return half4(sample); }",
)
