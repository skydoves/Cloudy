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

package com.skydoves.cloudy

import androidx.compose.ui.graphics.Color
import com.skydoves.cloudy.edsl.MirageDiagnosticCode
import com.skydoves.cloudy.edsl.MirageShaderException
import com.skydoves.cloudy.internal.DUOTONE_KERNEL_AGSL
import com.skydoves.cloudy.internal.DUOTONE_KERNEL_SKSL
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.FOIL_KERNEL_AGSL
import com.skydoves.cloudy.internal.FrameUniform
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.ShaderCategory
import com.skydoves.cloudy.internal.THIN_FILM_KERNEL_AGSL
import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

/** Uniforms for the Duotone demo color filter shader: two colors plus a blend amount. */
private class CompilerDuotoneUniforms : ShaderUniforms() {
  val shadow by uniformColor(Color(0xFF1B1B3A))
  val highlight by uniformColor(Color(0xFFFFC371))
  val amount by uniform(1f)
}

/** Empty uniforms, for kernels that declare no schema uniforms. */
private class EmptyUniforms : ShaderUniforms()

/**
 * Unit tests for [MirageCompiler] — the pure, device-free codegen layer.
 *
 * Exercises the four assembly parts (preamble gating, referenced-only standard uniforms, schema
 * declarations, kernel wrapping), the raw verbatim path, and every lint rule. No GPU is touched:
 * assertions are on the generated source string and the [com.skydoves.cloudy.internal.CompiledProgram]
 * flags.
 */
internal class MirageCompilerTest :
  FunSpec({

    context("color filter codegen") {
      test("wraps the kernel in a content-sampling main") {
        val shader = MirageShader.colorFilter(
          name = "duotone",
          uniformsFactory = ::CompilerDuotoneUniforms,
          agsl = DUOTONE_KERNEL_AGSL,
          sksl = DUOTONE_KERNEL_SKSL,
        )

        val program = MirageCompiler.compile(shader, Dialect.Agsl)

        // The generated wrapper samples content once and feeds the pixel to the author's kernel.
        program.source.shouldContain(
          "half4 main(float2 xy) { return kernel(xy, content.eval(xy)); }",
        )
        program.source.shouldContain("uniform shader content;")
        program.usesContent.shouldBe(true)
        program.category.shouldBe(ShaderCategory.ColorFilter)
      }

      test("emits one declaration per schema entry in declaration order") {
        val shader = MirageShader.colorFilter(
          name = "duotone",
          uniformsFactory = ::CompilerDuotoneUniforms,
          agsl = DUOTONE_KERNEL_AGSL,
          sksl = DUOTONE_KERNEL_SKSL,
        )

        val src = MirageCompiler.compile(shader, Dialect.Agsl).source

        // Colors become layout(color) float4; the scalar becomes a plain float; order is preserved.
        src.shouldContain("layout(color) uniform float4 shadow;")
        src.shouldContain("layout(color) uniform float4 highlight;")
        src.shouldContain("uniform float amount;")
        src.indexOf("float4 shadow").shouldBeLessThan(src.indexOf("float4 highlight"))
        src.indexOf("float4 highlight").shouldBeLessThan(src.indexOf("uniform float amount"))
      }

      test("does not prepend the lens preamble (point-wise kernels need no helpers)") {
        val shader = MirageShader.colorFilter(
          name = "duotone",
          uniformsFactory = ::CompilerDuotoneUniforms,
          agsl = DUOTONE_KERNEL_AGSL,
          sksl = DUOTONE_KERNEL_SKSL,
        )

        MirageCompiler.compile(shader, Dialect.Agsl).source.shouldNotContain("float sdRoundedBox(")
      }
    }

    context("image filter codegen") {
      test("prepends the lens preamble and splices the author's main without a wrapper") {
        val kernel = """
          half4 main(float2 xy) {
              float sdf = sdRoundedBox(xy - lensCenter, lensSize * 0.5, cornerRadius);
              return content.eval(xy);
          }
        """.trimIndent()
        val shader = MirageShader.imageFilter(
          name = "c",
          uniformsFactory = ::EmptyUniforms,
          agsl = kernel,
          sksl = kernel,
        )

        val program = MirageCompiler.compile(shader, Dialect.Agsl)

        program.source.shouldContain("float sdRoundedBox(")
        program.source.shouldContain("uniform shader content;")
        // No color filter wrapper is appended: the author owns the single main.
        program.source.shouldNotContain("return kernel(xy, content.eval(xy));")
        program.usesContent.shouldBe(true)
        program.category.shouldBe(ShaderCategory.ImageFilter)
      }
    }

    context("Generate codegen") {
      test("has the preamble but no content sampler, and reports usesContent=false") {
        val kernel = """
          half4 main(float2 xy) {
              float sdf = sdRoundedBox(xy - lensCenter, lensSize * 0.5, cornerRadius);
              return half4(0.0);
          }
        """.trimIndent()
        val shader = MirageShader.generate(
          name = "g",
          uniformsFactory = ::EmptyUniforms,
          agsl = kernel,
          sksl = kernel,
        )

        val program = MirageCompiler.compile(shader, Dialect.Agsl)

        program.source.shouldContain("float sdRoundedBox(")
        program.source.shouldNotContain("uniform shader content;")
        program.usesContent.shouldBe(false)
        program.category.shouldBe(ShaderCategory.Generate)
      }
    }

    context("standard uniforms are referenced-only") {
      test("mirageTime is declared only when the kernel names it, and is in frameUniforms") {
        val withTime = """
          half4 main(float2 xy) { return half4(half(sin(mirageTime)), 0.0, 0.0, 1.0); }
        """.trimIndent()
        val withoutTime = """
          half4 main(float2 xy) { return half4(0.0); }
        """.trimIndent()

        val timed = MirageCompiler.compile(
          MirageShader.generate("t", ::EmptyUniforms, withTime, withTime),
          Dialect.Agsl,
        )
        val untimed = MirageCompiler.compile(
          MirageShader.generate("u", ::EmptyUniforms, withoutTime, withoutTime),
          Dialect.Agsl,
        )

        (FrameUniform.Time in timed.frameUniforms).shouldBe(true)
        timed.source.shouldContain("uniform float mirageTime;")

        (FrameUniform.Time in untimed.frameUniforms).shouldBe(false)
        untimed.source.shouldNotContain("uniform float mirageTime;")
      }

      test(
        "mirageResolution / mirageDensity are declared only when referenced, and drive their flags",
      ) {
        val kernel = """
          half4 main(float2 xy) { return half4(half(mirageResolution.x), 0.0, 0.0, 1.0); }
        """.trimIndent()

        val program = MirageCompiler.compile(
          MirageShader.generate("r", ::EmptyUniforms, kernel, kernel),
          Dialect.Agsl,
        )

        program.source.shouldContain("uniform float2 mirageResolution;")
        program.source.shouldNotContain("uniform float mirageDensity;")
        (FrameUniform.Resolution in program.frameUniforms).shouldBe(true)
        (FrameUniform.Density in program.frameUniforms).shouldBe(false)
      }

      // Regression: `code.contains("mirageTime")` used to match inside an unrelated identifier like
      // `mirageTimeScale`, wrongly declaring the uniform and — since the time also drives redraw
      // scheduling — leaving an unwanted per-frame invalidation loop running for a kernel that never
      // reads the clock.
      test("a uniform name that merely contains a standard uniform's name does not trigger it") {
        val kernel = """
          half4 main(float2 xy) { return half4(half(mirageTimeScale), 0.0, 0.0, 1.0); }
        """.trimIndent()

        val program = MirageCompiler.compile(
          MirageShader.generate("shadowed", ::EmptyUniforms, kernel, kernel),
          Dialect.Agsl,
        )

        (FrameUniform.Time in program.frameUniforms).shouldBe(false)
        program.source.shouldNotContain("uniform float mirageTime;")
      }

      // A comment used to join the words around it for these checks.
      test("a comment separates two words, like a space") {
        fun color(statements: String) = MirageShader.colorFilter(
          name = "comment",
          uniformsFactory = ::EmptyUniforms,
          agsl = "half4 kernel(float2 p, half4 src) { $statements }",
        )
        for (gap in listOf(" ", "/**/")) {
          shouldThrow<MirageShaderException> {
            MirageCompiler.compile(color("return${gap}content.eval(p);"), Dialect.Agsl)
          }.code.shouldBe(MirageDiagnosticCode.CONTENT_NOT_AVAILABLE)

          shouldThrow<MirageShaderException> {
            MirageCompiler.compile(color("float${gap}fwidth = 1.0; return src;"), Dialect.Agsl)
          }.code.shouldBe(MirageDiagnosticCode.FORBIDDEN_TOKEN)

          for (statements in listOf(
            "return${gap}mirageTime > 1.0 ? src : half4(0.0);",
            "float${gap}mirageTime = 1.0; return src;",
          )) {
            MirageCompiler.compile(color(statements), Dialect.Agsl).frameUniforms
              .shouldBe(listOf(FrameUniform.Time))
          }
        }
      }

      for (gap in listOf(" ", "/**/")) {
        for ((uniform, type, value) in listOf(
          Triple(FrameUniform.Density, "float", "1.0"),
          Triple(FrameUniform.Resolution, "float2", "float2(1.0)"),
        )) {
          val name = uniform.uniformName
          test("declare and bind $type${gap}$name") {
            val declaration = "$type${gap}$name"
            val source = "uniform $declaration; half4 main(float2 p) { return half4(1.0); }"
            val raw = MirageShader.raw("raw", ::EmptyUniforms, source, source)
            val program = MirageCompiler.compile(raw, Dialect.Agsl)
            program.source.shouldBe(source)
            program.frameUniforms.shouldBe(listOf(uniform))

            for (body in listOf(
              "return${gap}$name == $value ? half4(1.0) : half4(0.0);",
              "$declaration = $value; return half4(1.0);",
            )) {
              val kernel = "half4 main(float2 p) { $body }"
              val shader = MirageShader.generate("comment", ::EmptyUniforms, kernel)
              val compiled = MirageCompiler.compile(shader, Dialect.Agsl)
              compiled.source.shouldContain("uniform $type $name;")
              compiled.frameUniforms.shouldBe(listOf(uniform))
            }
          }
        }

        for (name in listOf("dFdx", "dFdy", "sk_FragCoord")) {
          test("only raw shaders bypass lint for float${gap}$name") {
            val body = "float${gap}$name = 1.0; return half4(0.0);"
            val kernel = "half4 main(float2 p) { $body }"
            val shader = MirageShader.generate("comment", ::EmptyUniforms, kernel)
            shouldThrow<MirageShaderException> {
              MirageCompiler.compile(shader, Dialect.Agsl)
            }.code.shouldBe(MirageDiagnosticCode.FORBIDDEN_TOKEN)

            val raw = MirageShader.raw("raw", ::EmptyUniforms, kernel, kernel)
            MirageCompiler.compile(raw, Dialect.Agsl).source.shouldBe(kernel)
          }
        }

        test("return${gap}content.eval is rejected in generators and allowed in image filters") {
          val kernel = "half4 main(float2 p) { return${gap}content.eval(p); }"
          val generator = MirageShader.generate("comment", ::EmptyUniforms, kernel)
          shouldThrow<MirageShaderException> {
            MirageCompiler.compile(generator, Dialect.Agsl)
          }.code.shouldBe(MirageDiagnosticCode.CONTENT_NOT_AVAILABLE)

          val filter = MirageShader.imageFilter("comment", ::EmptyUniforms, kernel)
          MirageCompiler.compile(filter, Dialect.Agsl).usesContent.shouldBe(true)
        }
      }

      // Android's RuntimeShader throws IllegalArgumentException if the node binds a standard uniform
      // the shader never declared, so a kernel that names no standard uniform must report
      // none and the node must bind none.
      test("a kernel that names no standard uniform reports none") {
        val shader = MirageShader.colorFilter(
          name = "duotone",
          uniformsFactory = ::CompilerDuotoneUniforms,
          agsl = DUOTONE_KERNEL_AGSL,
          sksl = DUOTONE_KERNEL_SKSL,
        )

        val program = MirageCompiler.compile(shader, Dialect.Agsl)

        (FrameUniform.Resolution in program.frameUniforms).shouldBe(false)
        (FrameUniform.Time in program.frameUniforms).shouldBe(false)
        (FrameUniform.Density in program.frameUniforms).shouldBe(false)
        program.source.shouldNotContain("uniform float2 mirageResolution;")
        program.source.shouldNotContain("uniform float mirageTime;")
        program.source.shouldNotContain("uniform float mirageDensity;")
      }
    }

    context("raw shader emits its source verbatim") {
      test("no preamble, no generated declarations, no wrapper — flags still scanned") {
        val fullSource = """
          uniform float2 mirageResolution;
          half4 main(float2 xy) { return half4(half(mirageTime), 0.0, 0.0, 1.0); }
        """.trimIndent()
        val shader = MirageShader.raw(
          name = "raw",
          uniformsFactory = ::EmptyUniforms,
          agsl = fullSource,
          sksl = fullSource,
        )

        val program = MirageCompiler.compile(shader, Dialect.Agsl)

        // The source is exactly what the author wrote — codegen added nothing.
        program.source.shouldBe(fullSource)
        program.source.shouldNotContain("float sdRoundedBox(")
        // raw is always image filter and samples content; the time is still found in the text.
        program.category.shouldBe(ShaderCategory.ImageFilter)
        program.usesContent.shouldBe(true)
        (FrameUniform.Time in program.frameUniforms).shouldBe(true)
      }

      test("a forbidden token in a raw source is NOT linted (the author owns the whole shader)") {
        val fullSource = """
          half4 main(float2 xy) { float e = fwidth(xy.x); return half4(half(e)); }
        """.trimIndent()
        val shader = MirageShader.raw("raw", ::EmptyUniforms, fullSource, fullSource)

        shouldNotThrowAny { MirageCompiler.compile(shader, Dialect.Agsl) }
      }
    }

    context("lint rejects tokens that cannot compile") {
      test("fwidth is rejected") {
        val e = shouldThrow<MirageShaderException> {
          MirageCompiler.lint(
            "half4 main() { return half4(fwidth(x)); }",
            ShaderCategory.ImageFilter,
          )
        }
        e.message.shouldContain("fwidth")
      }

      test("a #version directive is rejected") {
        val e = shouldThrow<MirageShaderException> {
          MirageCompiler.lint(
            "#version 300 es\nhalf4 main() { return half4(0.0); }",
            ShaderCategory.ImageFilter,
          )
        }
        e.message.shouldContain("#version")
      }

      test("dFdx / sk_FragCoord are rejected") {
        shouldThrow<MirageShaderException> {
          MirageCompiler.lint("float d = dFdx(x);", ShaderCategory.ImageFilter)
        }
        shouldThrow<MirageShaderException> {
          MirageCompiler.lint("float2 c = sk_FragCoord.xy;", ShaderCategory.ImageFilter)
        }
      }

      // Regression: a substring match on `dFdx` used to reject a kernel that merely names a uniform
      // like `dFdxScale`, even though it never calls the (unavailable) derivative function.
      test("a name that merely contains a forbidden builtin's name is not rejected") {
        shouldNotThrowAny {
          MirageCompiler.lint(
            "half4 main() { return half4(half(dFdxScale)); }",
            ShaderCategory.ImageFilter,
          )
        }
      }
    }

    context("lint enforces the content-access category contract") {
      test("a color filter that references content is rejected") {
        val e = shouldThrow<MirageShaderException> {
          MirageCompiler.lint(
            "half4 kernel(float2 p, half4 src) { return content.eval(p); }",
            ShaderCategory.ColorFilter,
          )
        }
        e.message.shouldContain("color filter")
        e.message.shouldContain("content")
      }

      test("a Generate kernel that references content is rejected") {
        val e = shouldThrow<MirageShaderException> {
          MirageCompiler.lint(
            "half4 main(float2 xy) { return content.eval(xy); }",
            ShaderCategory.Generate,
          )
        }
        e.message.shouldContain("overlay")
      }

      test("an image filter may reference content freely") {
        shouldNotThrowAny {
          MirageCompiler.lint(
            "half4 main(float2 xy) { return content.eval(xy); }",
            ShaderCategory.ImageFilter,
          )
        }
      }

      // Regression: `code.contains("content")` used to match a uniform name like `contentOpacity`,
      // wrongly rejecting a color filter/overlay kernel that never actually samples content.
      test(
        "a uniform name that merely contains 'content' does not trip the color filter/overlay lint",
      ) {
        shouldNotThrowAny {
          MirageCompiler.lint(
            "half4 kernel(float2 p, half4 src) { return src * half(contentOpacity); }",
            ShaderCategory.ColorFilter,
          )
          MirageCompiler.lint(
            "half4 main(float2 xy) { return half4(half(contentOpacity)); }",
            ShaderCategory.Generate,
          )
        }
      }
    }

    context("carried kernels compile through the pipeline") {
      // The thin-film and foil bodies in MirageKernels.kt use no forbidden tokens, so lint must
      // accept them.
      test("the ported image filter body passes lint") {
        shouldNotThrowAny {
          MirageCompiler.lint(THIN_FILM_KERNEL_AGSL, ShaderCategory.ImageFilter)
        }
      }

      test("the ported Foil overlay body passes Generate lint (never samples content)") {
        shouldNotThrowAny {
          MirageCompiler.lint(FOIL_KERNEL_AGSL, ShaderCategory.Generate)
        }
      }
    }
  })

private fun Int.shouldBeLessThan(other: Int) {
  check(this < other) { "expected $this < $other" }
}
