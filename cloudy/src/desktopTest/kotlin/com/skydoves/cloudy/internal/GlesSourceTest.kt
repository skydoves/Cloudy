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
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.corpus.Glslang
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

internal class GlesSourceTest :
  FunSpec({

    fun compile(shader: MirageShader<*>) = MirageCompiler.compile(shader, Dialect.GlslEs)

    fun composite(vararg lines: String) = compile(
      MirageShader.imageFilter("broken", ::OneUniform, agsl = lines.joinToString("\n"), sksl = ""),
    )

    test("a compile error names the line of the shader's own source")
      .config(enabled = Glslang.isUsable) {
        val source = glesSourceOf(
          composite(
            "half4 main(float2 xy) {",
            "  // A comment.",
            "  amount = 0.5; return half4(1.0);",
            "}",
          ),
        )
        // The parser does not look for writes to a uniform. The driver does.
        source.rejection shouldBe null
        Glslang.errorOf(source.fragment)!! shouldContain "0:3:"

        val filter = MirageShader.colorFilter(
          "broken",
          ::OneUniform,
          agsl = "half4 kernel(float2 p, half4 src) { amount = 0.5; return src; }",
          sksl = "",
        )
        Glslang.errorOf(glesSourceOf(compile(filter)).fragment)!! shouldContain
          "0:1:"
      }

    test("a source that the parser does not know keeps the older translation") {
      val compiled =
        composite("half4 main(float2 xy) {", "  while (false) {}", "  return half4(1.0);", "}")
      val source = glesSourceOf(compiled)
      source.rejection!! shouldContain "in line 2"
      source.fragment.replace("#line 1\n", "") shouldBe MirageGlslEs.translate(compiled.source)
    }

    test("the older translation counts the lines like the parser")
      .config(enabled = Glslang.isUsable) {
        val source = glesSourceOf(
          composite(
            "layout(color)",
            "uniform float4 own;",
            "half4 main(",
            "    float2 xy)",
            "{",
            "  while (false) {}",
            "  if (xy.x > 1.0) return",
            "    half4(0.0);",
            "  amount = 0.5; return half4(1.0);",
            "}",
          ),
        )
        source.rejection!! shouldContain "in line 6"
        Glslang.errorOf(source.fragment)!! shouldContain "0:9:"
      }

    test("a uniform that the parser refuses has no line") {
      val shader = MirageShader.imageFilter(
        "clamp",
        ::BuiltInName,
        agsl = "half4 main(float2 xy) { return half4(1.0); }",
        sksl = "",
      )
      glesSourceOf(compile(shader)).rejection!! shouldContain "'clamp' among its uniforms"
    }

    test("the reason says why a shader cannot run on this band") {
      val main = "half4 main(float2 xy) { return half4(1.0); }"
      fun reason(shader: MirageShader<*>) = MirageGlslEs.whyUnsupported(compile(shader))

      reason(MirageShader.imageFilter("plain", ::OneUniform, agsl = main, sksl = "")) shouldBe null
      reason(MirageShader.raw("raw", ::OneUniform, agsl = main, sksl = ""))!! shouldContain
        "raw shader"
      reason(MirageShader.generate("overlay", ::OneUniform, agsl = main, sksl = ""))!! shouldContain
        "overlay"
      reason(
        MirageShader.imageFilter("texture", ::OneTexture, agsl = main, sksl = ""),
      )!! shouldContain
        "texture"
      reason(
        MirageShader.imageFilter(
          "time",
          ::OneUniform,
          agsl = "half4 main(float2 xy) { return half4(mirageTime); }",
          sksl = "",
        ),
      )!! shouldContain "mirageTime"
    }
  })

private class OneUniform : ShaderUniforms() {
  val amount by uniform(1f)
}

private class BuiltInName : ShaderUniforms() {
  val clamp by uniform(1f)
}

private class OneTexture : ShaderUniforms() {
  val mask by texture()
}
