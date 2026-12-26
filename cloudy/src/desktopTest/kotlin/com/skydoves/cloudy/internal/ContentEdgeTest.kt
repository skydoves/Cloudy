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
import com.skydoves.cloudy.corpus.CORPUS_SIZE
import com.skydoves.cloudy.corpus.KnownDefect
import com.skydoves.cloudy.corpus.agslCases
import com.skydoves.cloudy.corpus.checkCorpus
import com.skydoves.cloudy.corpus.corpusContentArgb
import com.skydoves.cloudy.corpus.edgeCases
import com.skydoves.cloudy.corpus.tracedCases
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

/**
 * Skia reads transparent outside a filtered layer, but repeats the edge of an image shader when told to. That
 * stands in for the Android versions that repeat it.
 */
internal class ContentEdgeTest :
  FunSpec({

    val cases = agslCases + edgeCases + tracedCases

    test("the corpus draws the expected pictures over content that repeats its edge") {
      checkCorpus(cases, setOf(KnownDefect.DrawsWrong)) { case ->
        val compiled = MirageCompiler.compile(case.shader, Dialect.Agsl)
        val source = withTransparentOutside(compiled.source) ?: compiled.source
        val uniforms = case.shader.uniformsFactory()
        val changed = CompiledProgram(
          compiled.name,
          source,
          compiled.schema,
          compiled.usesContent,
          compiled.usesResolution,
          compiled.usesTime,
          compiled.usesDensity,
          compiled.category,
        )
        val program = checkNotNull(createBackendProgram(changed))
        val size = CORPUS_SIZE.toFloat()
        bindUniforms(CachedProgram(changed, program), uniforms, null, size, size, 1f, 0f)
        if (CONTENT_SIZE in source) program.builder.uniform(CONTENT_SIZE, size, size)
        drawOverRepeatedContent(program.builder)::getColor
      }.shouldBeEmpty()
    }

    test("every other character stays where it was") {
      val source = "uniform float a, b; // content.eval\nuniform shader content;\n" +
        "half4 main(float2 xy) {\n  half4 contents = content /* c */\n    . eval(xy);\n" +
        "  return contents + content.eval(content.eval(xy).rg);\n}\n"
      val changed = withTransparentOutside(source)!!
      val helper = changed.substringAfter("content;").substringBefore("\nhalf4 main")
      changed.replace(helper, "") shouldBe
        "uniform float a, b; // content.eval\nuniform shader content;\n" +
        "half4 main(float2 xy) {\n  half4 contents = _mirageReadContent\n(xy);\n" +
        "  return contents + _mirageReadContent(_mirageReadContent(xy).rg);\n}\n"
    }

    test("another content before the declaration is left alone") {
      listOf(
        "half4 tint(half4 content) { half a = 1.0; return content * a; }",
        "half one() { half content = 1.0; return content; }",
        "struct S { float content; };",
        "uniform float a; float twice(float content) { return content * 2.0; }",
      ).forEach { before ->
        val main = "half4 main(float2 xy) { return "
        val source = "$before uniform shader content; $main content.eval(xy); }"
        val changed = withTransparentOutside(source)!!
        changed.startsWith("$before uniform shader content; uniform float2 $CONTENT_SIZE;") shouldBe
          true
        changed.endsWith("$main _mirageReadContent(xy); }") shouldBe true
        RuntimeEffect.makeForShader(changed).close()
      }
    }

    test("a source that does not read the content stays the same") {
      withTransparentOutside(
        "uniform shader content;\nhalf4 main(float2 xy) { return half4(1); }",
      ) shouldBe null
      withTransparentOutside("half4 main(float2 xy) { return half4(1); }") shouldBe null
      withTransparentOutside("uniform shader content; /* content.eval(xy)") shouldBe null
      withTransparentOutside("uniform shader content") shouldBe null
      withTransparentOutside("uniform shader content; content.") shouldBe null
    }
  })

private fun drawOverRepeatedContent(builder: RuntimeShaderBuilder): Bitmap {
  val content = Bitmap()
  content.allocN32Pixels(CORPUS_SIZE, CORPUS_SIZE)
  for (y in 0 until CORPUS_SIZE) {
    for (x in 0 until CORPUS_SIZE) {
      content.erase(corpusContentArgb(x, y), IRect.makeXYWH(x, y, 1, 1))
    }
  }
  builder.child(
    "content",
    content.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR),
  )
  val surface = Surface.makeRasterN32Premul(CORPUS_SIZE, CORPUS_SIZE)
  surface.canvas.drawPaint(Paint().apply { shader = builder.makeShader() })
  val pixels = Bitmap()
  pixels.allocN32Pixels(CORPUS_SIZE, CORPUS_SIZE)
  surface.readPixels(pixels, 0, 0)
  surface.close()
  return pixels
}
