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
import com.skydoves.cloudy.LiquidGlassShaderSource
import com.skydoves.cloudy.corpus.Glslang
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.MirageGlslEs
import com.skydoves.cloudy.internal.glesSourceOf
import com.skydoves.cloudy.port.Glass
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Shader
import kotlin.math.abs

/** Compares the liquid glass shader written with the DSL to the hand-written one. */
internal class LiquidGlassPortTest :
  FunSpec({

    for ((name, look) in LOOKS) {
      test("$name draws the same picture") {
        val handWritten = draw(LiquidGlassShaderSource.SKSL, look)
        val ported = draw(MirageCompiler.compile(Glass, Dialect.Sksl).source, look)
        handWritten.indices.maxOf { abs(handWritten.channel(it) - ported.channel(it)) }
          .shouldBeLessThanOrEqual(1)

        val untouched = rasterize(content(holes = HOLES in look), SIZE)
        val changed = handWritten.indices.count { handWritten[it] != untouched[it] }
        changed shouldBeGreaterThan 1000
      }
    }

    test("the GLSL ES translation compiles").config(enabled = Glslang.isUsable) {
      val compiled = MirageCompiler.compile(Glass, Dialect.GlslEs)
      MirageGlslEs.whyUnsupported(compiled) shouldBe null
      val source = glesSourceOf(compiled)
      source.rejection shouldBe null
      Glslang.errorOf(source.fragment) shouldBe null
    }
  })

private const val SIZE = 200

private val COMMON = mapOf(
  "lensCenter" to floatArrayOf(100f, 100f),
  "lensSize" to floatArrayOf(160f, 100f),
  "cornerRadius" to floatArrayOf(20f),
  "refraction" to floatArrayOf(0f),
  "zoom" to floatArrayOf(1f),
  "curve" to floatArrayOf(0f),
  "dispersion" to floatArrayOf(0f),
  "saturation" to floatArrayOf(1.3f),
  "contrast" to floatArrayOf(1.1f),
  "tint" to floatArrayOf(0.1f, 0.2f, 0.3f, 0.2f),
  "edge" to floatArrayOf(1f),
  "lightDir" to floatArrayOf(-1f, -1f),
  "specStrength" to floatArrayOf(0f),
  "specPower" to floatArrayOf(10f),
  "specRimMix" to floatArrayOf(0.4f),
  "specWidthPx" to floatArrayOf(4f),
  "specLightZ" to floatArrayOf(0.55f),
  "specDomeFrac" to floatArrayOf(1.15f),
  "specBodyPower" to floatArrayOf(2.5f),
  "specBodyGain" to floatArrayOf(0.6f),
  "specFocalK" to floatArrayOf(0.55f),
  "specPoolFrac" to floatArrayOf(0.7f),
  "specPoolGain" to floatArrayOf(1.3f),
)

private fun look(vararg uniforms: Pair<String, Float>) =
  COMMON + uniforms.map { (name, value) -> name to floatArrayOf(value) }

private val LOOKS = mapOf(
  "color adjustment" to look(),
  "color adjustment past the color range" to look("contrast" to 0.5f, "saturation" to 3f),
  "corner radius past half the size" to look("cornerRadius" to 90f),
  "refraction" to look("cornerRadius" to 40f, "refraction" to 0.5f, "curve" to 0.5f),
  "refraction at a sharp corner" to
    look("cornerRadius" to 5f, "refraction" to 0.8f, "curve" to 0.5f),
  "refraction from past the lens center" to
    look("cornerRadius" to 5f, "refraction" to 1.8f, "curve" to 0.5f),
  "dispersion and zoom" to
    look("refraction" to 0.5f, "curve" to 0.5f, "dispersion" to 0.6f, "zoom" to 1.4f),
  "dispersion past the lens edge" to look("dispersion" to 6f, "zoom" to 0.6f),
  "refraction of transparent content" to
    look("refraction" to 0.8f, "curve" to 0.8f, HOLES to 1f),
  "zoom of transparent content" to look("zoom" to 2f, HOLES to 1f),
  "specular highlight" to
    look("refraction" to 0.4f, "curve" to 0.3f, "dispersion" to 0.3f, "specStrength" to 0.7f) +
    ("lensSize" to floatArrayOf(120f, 170f)),
  "specular highlight that is off" to look("specStrength" to 2f, "edge" to 0f),
  "specular rim" to look(
    "specStrength" to 1.5f,
    "specPower" to 2f,
    "specRimMix" to 1f,
    "specWidthPx" to 14f,
  ),
  "specular rim below a pixel" to look(
    "specStrength" to 6f,
    "specPower" to 1f,
    "specRimMix" to 1f,
    "specWidthPx" to 0.4f,
  ),
  "specular rim without a dome" to
    look("specStrength" to 1f, "specRimMix" to 1f, "specDomeFrac" to 0.001f),
  "specular sheen" to look("specStrength" to 1f, "specRimMix" to 0f, "specPoolGain" to 0f),
  "specular pool at the lens edge" to look(
    "specStrength" to 0.8f,
    "specRimMix" to 0f,
    "specBodyGain" to 0f,
    "specFocalK" to 1.2f,
    "specPoolFrac" to 1f,
  ),
  "specular highlight past white" to look("specStrength" to 5f),
  "specular dither" to look(
    "specStrength" to 60f,
    "specRimMix" to 0f,
    "specBodyGain" to 0f,
    "specPoolGain" to 0f,
  ),
)

/** Not a uniform of the shader: `1` cuts transparent holes into the content. */
private const val HOLES = "holes"

private fun draw(source: String, uniforms: Map<String, FloatArray>): ByteArray {
  val builder = RuntimeShaderBuilder(RuntimeEffect.makeForShader(source))
  for ((name, value) in uniforms - HOLES) builder.uniform(name, value)
  builder.child("content", content(holes = HOLES in uniforms))
  return rasterize(builder.makeShader(), SIZE)
}

/** Stripes in both directions, so that any displacement shows. */
private fun content(holes: Boolean): Shader = RuntimeShaderBuilder(
  RuntimeEffect.makeForShader(
    "uniform float holes;\n" +
      "half4 main(float2 p) {\n" +
      "  float diagonal = step(0.5, fract((p.x + p.y) / 31.0));\n" +
      "  half4 color = half4(fract(p.x / 17.0), fract(p.y / 23.0), diagonal, 1.0);\n" +
      "  return holes > 0.0 && fract(p.x / 40.0) < 0.4 ? half4(0.0) : color;\n" +
      "}",
  ),
).apply { uniform("holes", if (holes) 1f else 0f) }.makeShader()

private fun ByteArray.channel(index: Int): Int = this[index].toInt() and 0xFF
