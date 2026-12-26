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

package com.skydoves.cloudy.edsl

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.ShaderCategory
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

/**
 * Verifies mirage failures carry a stable [MirageDiagnosticCode] a tool can branch on, instead of only
 * a free-text message. Asserts on `.code`, never on wording.
 */
internal class MirageDiagnosticsTest :
  FunSpec({

    test("a color filter kernel that references content fails with CONTENT_NOT_AVAILABLE") {
      val ex = shouldThrow<MirageShaderException> {
        MirageCompiler.lint(
          "half4 kernel(float2 p, half4 src) { return content.eval(p); }",
          ShaderCategory.ColorFilter,
        )
      }
      ex.code shouldBe MirageDiagnosticCode.CONTENT_NOT_AVAILABLE
    }

    test("spaces around the call do not hide a content read") {
      for (read in listOf("content.eval (xy)", "content . eval(xy)", "content\n.eval(xy)")) {
        val ex = shouldThrow<MirageShaderException> {
          MirageCompiler.lint("half4 main(float2 xy) { return $read; }", ShaderCategory.Generate)
        }
        ex.code shouldBe MirageDiagnosticCode.CONTENT_NOT_AVAILABLE
      }
      MirageCompiler.lint(
        "half4 main(float2 xy) { return mycontent.eval(xy); }",
        ShaderCategory.Generate,
      )
    }

    test("a forbidden derivative token fails with FORBIDDEN_TOKEN") {
      val ex = shouldThrow<MirageShaderException> {
        MirageCompiler.lint("half4 main() { return half4(fwidth(x)); }", ShaderCategory.ImageFilter)
      }
      ex.code shouldBe MirageDiagnosticCode.FORBIDDEN_TOKEN
    }

    test("the exception tells the code and the fix, and its message has both") {
      val ex =
        shouldThrow<MirageShaderException> {
          guard(Bool(Argument("b", ShaderType.Bool))) { half4(0f) }
        }
      ex.code shouldBe MirageDiagnosticCode.INTRINSIC_OUTSIDE_BODY
      ex.message shouldContain ex.code.name
      ex.message shouldContain ex.hint
    }

    test("content kept from another body fails when a color filter compiles") {
      lateinit var kept: ContentScope
      MirageShader.imageFilter("outer", ::EmptyUniforms) { content, xy ->
        kept = content
        content.eval(xy)
      }
      val filter = MirageShader.colorFilter("leak", ::EmptyUniforms) { _ ->
        kept.eval(float2(0f, 0f))
      }
      val ex = shouldThrow<MirageShaderException> { MirageCompiler.compile(filter, Dialect.Agsl) }
      ex.code shouldBe MirageDiagnosticCode.CONTENT_NOT_AVAILABLE
    }
  })
