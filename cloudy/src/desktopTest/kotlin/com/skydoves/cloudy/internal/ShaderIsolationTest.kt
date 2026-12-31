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

import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.corpus.Glslang
import com.skydoves.cloudy.corpus.drawOverCorpusContent
import com.skydoves.cloudy.edsl.MirageDiagnosticCode
import com.skydoves.cloudy.edsl.MirageShaderException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private class Tint(level: Float) : ShaderUniforms() {
  val intensity by uniform(level)
}

private fun tintStage(level: Float): Stage.ProgramFilter {
  val source = "half4 main(float2 p) { return half4(intensity, 0, 0, 1); }"
  val shader = MirageShader.imageFilter("tint", { Tint(level) }, source)
  return Stage.ProgramFilter(shader, Tint(level), null)
}

internal class ShaderIsolationTest :
  FunSpec({
    test("a raw copy cannot borrow a generated shader's backend eligibility") {
      val stage = tintStage(0f)
      val generated = checkNotNull(MirageProgramCache.obtain(stage.shader, Dialect.Sksl))
      val raw = MirageShader.raw("raw", { Tint(0f) }, generated.compiled.source)
      val copy = checkNotNull(MirageProgramCache.obtain(raw, Dialect.Sksl))
      copy.compiled.source shouldBe generated.compiled.source
      MirageGlslEs.whyUnsupported(generated.compiled) shouldBe null
      (MirageGlslEs.whyUnsupported(copy.compiled) != null) shouldBe true
      (copy.backend === generated.backend) shouldBe false
    }

    test("every interleaving of two bind and draw pairs preserves each stage's default") {
      val schedules = listOf("AABB", "ABAB", "ABBA", "BAAB", "BABA", "BBAA")
      for (schedule in schedules) {
        val stages = mapOf('A' to tintStage(0f), 'B' to tintStage(1f))
        val bound = mutableSetOf<Char>()
        for (id in schedule) {
          val stage = stages.getValue(id)
          val program = checkNotNull(stage.programInPlace)
          if (bound.add(id)) {
            (stage.uniforms as Tint).intensity(0.5f)
            bindUniforms(program, stage.uniforms, null, 1f, 1f, 1f, 0f)
          } else {
            val expected = if (id == 'A') 0xFF000000 else 0xFFFF0000
            drawOverCorpusContent(program.backend.builder).use {
              it.getColor(0, 0) shouldBe expected.toInt()
            }
          }
        }
      }
    }

    test("two draw threads consume the same kernel with independent bindings") {
      val pool = Executors.newFixedThreadPool(2)
      val barrier = CyclicBarrier(2)
      try {
        val jobs = listOf(0f, 1f).map { level ->
          pool.submit {
            val stage = tintStage(level)
            val program = checkNotNull(stage.programInPlace)
            repeat(8) {
              bindUniforms(program, stage.uniforms, null, 1f, 1f, 1f, 0f)
              barrier.await(10, TimeUnit.SECONDS)
              drawOverCorpusContent(program.backend.builder).use {
                it.getColor(0, 0) shouldBe (if (level == 0f) 0xFF000000 else 0xFFFF0000).toInt()
              }
              barrier.await(10, TimeUnit.SECONDS)
            }
          }
        }
        jobs.forEach { it.get(30, TimeUnit.SECONDS) }
      } finally {
        pool.shutdownNow()
      }
    }

    test("comments separate names and hide forbidden tokens across every category") {
      val gaps = listOf(" ", "\t", "\n", "/**/", "/* // # */", "// /*\r\n")
      for (gap in gaps) {
        val sample = listOf("content", ".", "eval", "(").joinToString(gap)
        val tokens = tokenizeAgsl(sample)
        tokens.map { it.text } shouldBe listOf("content", ".", "eval", "(", "")
        for (token in tokens) {
          sample.substring(token.start, token.end) shouldBe token.text
          token.line shouldBe 1 + sample.take(token.start).count { it == '\n' }
        }
        for (category in ShaderCategory.entries) {
          if (category == ShaderCategory.ImageFilter) {
            MirageCompiler.lint(sample, category)
          } else {
            shouldThrow<MirageShaderException> {
              MirageCompiler.lint(sample, category)
            }.code shouldBe MirageDiagnosticCode.CONTENT_NOT_AVAILABLE
          }
          for (name in listOf("fwidth", "dFdx", "dFdy", "sk_FragCoord", "#")) {
            MirageCompiler.lint("/* $name */$gap// $name", category)
            if (name != "#") MirageCompiler.lint("a${name}b", category)
            shouldThrow<MirageShaderException> {
              MirageCompiler.lint("x$gap$name", category)
            }.code shouldBe MirageDiagnosticCode.FORBIDDEN_TOKEN
          }
        }
      }
    }

    test("GLES eligibility across all combinations of raw, time, category and child texture") {
      for (category in ShaderCategory.entries) {
        for (bits in 0..7) {
          val entries = if (bits and 1 == 0) {
            emptyList()
          } else {
            listOf(UniformEntry("noise", "shader", null, isColor = false, isTexture = true))
          }
          val frames = if (bits and 2 == 0) emptyList() else listOf(FrameUniform.Time)
          val program = CompiledProgram(
            "case",
            "",
            UniformSchema(entries),
            false,
            frames,
            category,
            isRaw = bits and 4 != 0,
          )
          (MirageGlslEs.whyUnsupported(program) == null) shouldBe
            (bits == 0 && category != ShaderCategory.Generate)
        }
      }
    }

    test("frame declarations ignore commented reads for every subset of the built-ins") {
      for (bits in 0..7) {
        val active = FrameUniform.entries.filterIndexed { index, _ -> bits and (1 shl index) != 0 }
        val names = FrameUniform.entries.joinToString(" ") { it.uniformName }
        val reads = active.joinToString(" + ") {
          if (it == FrameUniform.Resolution) "mirageResolution.x" else it.uniformName
        }.ifEmpty { "0.0" }
        val body = "/* $names */ half4 main(float2 p) { return half4(/**/$reads); }"
        val shader = MirageShader.imageFilter("frames", { Tint(0f) }, body)
        val compiled = MirageCompiler.compile(shader, Dialect.Agsl)
        compiled.frameUniforms shouldBe active
        (MirageGlslEs.whyUnsupported(compiled) == null) shouldBe (FrameUniform.Time !in active)
      }
    }

    test("nonpositive, nonfinite and overflowing blur inputs yield bounded deviations") {
      for (radius in listOf(
        Float.NaN,
        Float.NEGATIVE_INFINITY,
        -1f,
        -0f,
        0f,
        1f,
        Float.MAX_VALUE,
        Float.POSITIVE_INFINITY,
      )) {
        val shader = MirageShader.imageFilter(
          "blur",
          { Tint(0f) },
          "half4 main(float2 p) { return content.eval(p); }",
          contentBlur = { radius.dp },
        )
        val stage = Stage.ProgramFilter(shader, Tint(0f), null)
        stage.contentBlur(2f) shouldBe when {
          !(radius > 0f) -> 0f
          radius == 1f -> 1.6547f
          else -> 532f
        }
      }
    }

    test("integer literals at the signed boundary either compile or report the exact number") {
      for (radix in listOf(8, 10, 16)) {
        val prefix = when (radix) {
          8 -> "0"
          16 -> "0x"
          else -> ""
        }
        for (delta in -1L..1L) {
          val n = prefix + (Int.MAX_VALUE + delta).toString(radix)
          val source = "half4 main(float2 p) { int x = $n; return half4(float(x)); }"
          if (delta <= 0) {
            val fragment = translateAgsl(source).fragmentShader()
            if (Glslang.isUsable) Glslang.errorOf(fragment) shouldBe null
          } else {
            shouldThrow<UnsupportedAgslException> { translateAgsl(source) }.construct shouldBe
              "the number $n"
          }
        }
      }
    }
  })
