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
import androidx.compose.ui.graphics.ColorMatrix
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.abs
import com.skydoves.cloudy.edsl.and
import com.skydoves.cloudy.edsl.clamp
import com.skydoves.cloudy.edsl.cos
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.dot
import com.skydoves.cloudy.edsl.exp
import com.skydoves.cloudy.edsl.float1
import com.skydoves.cloudy.edsl.float2
import com.skydoves.cloudy.edsl.float3
import com.skydoves.cloudy.edsl.floor
import com.skydoves.cloudy.edsl.greaterThan
import com.skydoves.cloudy.edsl.greaterThanEqual
import com.skydoves.cloudy.edsl.guard
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.half3
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.length
import com.skydoves.cloudy.edsl.local
import com.skydoves.cloudy.edsl.luma
import com.skydoves.cloudy.edsl.max
import com.skydoves.cloudy.edsl.min
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mirageTime
import com.skydoves.cloudy.edsl.mix
import com.skydoves.cloudy.edsl.normalize
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.pow
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.sdRoundedBox
import com.skydoves.cloudy.edsl.select
import com.skydoves.cloudy.edsl.sin
import com.skydoves.cloudy.edsl.smoothstep
import com.skydoves.cloudy.edsl.sqrt
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.unaryMinus
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.edsl.xyz
import com.skydoves.cloudy.edsl.y

/**
 * The shaders of the engine tests. They are the tests' own, so that the library can drop or change what it
 * ships without losing a test. The device tests are not part of the commonTest tree, so they live in the
 * folder that both source sets compile.
 */
internal object TestShaders {

  /** A lens over the whole node that samples the content: the largest body the tests trace. */
  val ThinFilm: ImageFilterShader<ThinFilmTestUniforms> =
    MirageShader.imageFilter("thinFilm", ::ThinFilmTestUniforms) { content, xy ->
      val smoothEdgePx = 1.5f // SMOOTH_EDGE_PX
      val chromaOpdBase = 0.10f
      val chromaThickMix = 0.55f
      val chromaRimPow = 3.0f
      val chromaSePow = 4.0f

      val halfDim = lensSize * 0.5f
      val r = min(cornerRadius, min(halfDim.x, halfDim.y))
      val p = xy - lensCenter
      val sdf = sdRoundedBox(p, halfDim, r)

      guard(sdf greaterThan smoothEdgePx) { content.eval(xy) }

      var pixel by local(content.eval(xy))

      val minHalf = min(halfDim.x, halfDim.y)
      val cLightVec = normalize(lightDir)
      val q = abs(p) / float2(max(halfDim.x, 1f), max(halfDim.y, 1f))
      val s2 = float2(oneIfPositive(p.x), oneIfPositive(p.y))
      val f = pow(pow(q.x, chromaSePow) + pow(q.y, chromaSePow), 1f / chromaSePow)
      val cDir = normalize(
        s2 * float2(
          chromaSePow * pow(q.x, chromaSePow - 1f) / max(halfDim.x, 1f),
          chromaSePow * pow(q.y, chromaSePow - 1f) / max(halfDim.y, 1f),
        ) + float2(1.0e-4f, 1.0e-4f),
      )
      val t = clamp(f, 0f, 1f)
      val nCos = 1f - t
      val nSin = sqrt(max(1f - nCos * nCos, 0f))
      val cN = normalize(float3(cDir * nCos, nSin + 1.0e-3f))
      val cL = normalize(float3(cLightVec, 0.55f))

      val cosT = clamp(dot(cN, cL), 0f, 1f)
      val thick = 1f - nCos
      val ringTerm = thick / max(1f - 0.6f * cosT, 1.0e-2f)
      val opdDrive = mix(cosT, ringTerm, chromaThickMix)
      val opd = opdDrive * thinFilmGain + chromaOpdBase
      val interf =
        float3(0.5f, 0.5f, 0.5f) +
          float3(0.5f, 0.5f, 0.5f) * cos(6.28318530718f * opd * thinFilmKRGB.xyz)
      val metalRGB = float3(thinFilmFloor) + (1f - thinFilmFloor) * interf
      val sat = exp(-opd * thinFilmWashout)
      val thinFilm = mix(float3(1f, 1f, 1f), metalRGB, clamp(sat, 0f, 1f))
      val rimBoost = thinFilmRimBoost * pow(clamp(thick, 0f, 1f), chromaRimPow)
      val chromaRGB = mix(thinFilm, float3(1f, 1f, 1f), clamp(rimBoost, 0f, 1f))

      val cFocal = cLightVec * (minHalf * 0.55f)
      val cPoolR = max(minHalf * thinFilmPoolFrac, 1f)
      val cPool = 1f - smoothstep(0f, cPoolR, length(p - cFocal))
      val poolNorm = clamp(cPool * cPool, 0f, 1f)
      val chroma = thinFilmIntensity * mix(1f, poolNorm, clamp(thinFilmModulate, 0f, 1f))

      val cChroma = half(clamp(chroma, 0f, 1f))
      val cChromaRGB = half3(chromaRGB) * cChroma
      val cOnWhite = half3(chromaRGB)
      val pixelBeforeBlend = pixel
      val cOnSrc = half3(1f) - (half3(1f) - pixelBeforeBlend.rgb) * (half3(1f) - cChromaRGB)
      pixel = half4(mix(cOnWhite, cOnSrc, pixelBeforeBlend.a), max(pixelBeforeBlend.a, cChroma))

      val alpha = 1f - smoothstep(-smoothEdgePx * 0.5f, smoothEdgePx * 0.5f, sdf)
      val bg = content.eval(xy)
      mix(bg, pixel, alpha)
    }

  /** A color filter with a color of its own for the shadows and for the highlights. */
  val Duotone: ColorFilterShader<DuotoneTestUniforms> =
    MirageShader.colorFilter(
      name = "duotone",
      uniformsFactory = ::DuotoneTestUniforms,
      colorMatrix = { ColorMatrix(duotoneMatrix(shadow.value, highlight.value, amount.value)) },
    ) { src ->
      half4(mix(src.rgb, mix(shadow.rgb, highlight.rgb, luma(src.rgb)), amount), src.a)
    }

  /** An overlay: a light that fades out from the center of the lens and pulses with the clock. */
  val Glow: GeneratorShader<GlowTestUniforms> = MirageShader.generate(
    "glow",
    ::GlowTestUniforms,
  ) { xy ->
    val d = length((xy - lensCenter) / (lensSize * 0.5f))
    guard(d greaterThan 1f) { half4(0f) }
    val light = half((1f - d) * (0.75f + 0.25f * sin(mirageTime)))
    half4(half3(1f) * light, light)
  }
}

/**
 * The rows of the color matrix that gives the colors of [TestShaders.Duotone] on opaque pixels. The last
 * column is in `0..255`.
 */
internal fun duotoneMatrix(shadow: Color, highlight: Color, amount: Float): FloatArray {
  val from = floatArrayOf(shadow.red, shadow.green, shadow.blue)
  val to = floatArrayOf(highlight.red, highlight.green, highlight.blue)
  val rows = FloatArray(20)
  for (channel in 0..2) {
    val row = channel * 5
    val ramp = (to[channel] - from[channel]) * amount
    rows[row] = ramp * 0.2126f
    rows[row + 1] = ramp * 0.7152f
    rows[row + 2] = ramp * 0.0722f
    rows[row + channel] += 1f - amount
    rows[row + 4] = from[channel] * amount * 255f
  }
  rows[18] = 1f
  return rows
}

/** `1` for zero and above, else `-1`; the built-in `sign` returns `0` for zero. */
private fun oneIfPositive(v: Float1): Float1 =
  select(v greaterThanEqual 0f, float1(1f), float1(-1f))

internal class ThinFilmTestUniforms(
  gain: Float = 3f,
  krgb: FloatArray = floatArrayOf(1f, 1.18f, 1.42f, 0f),
  floor: Float = 0.12f,
  washout: Float = 0.16f,
  modulate: Float = 1f,
  rimBoost: Float = 0f,
) : MirageLensUniforms() {
  val thinFilmIntensity by uniform(0.6f)
  val thinFilmGain by uniform(gain)
  val thinFilmKRGB by uniform4(krgb)
  val thinFilmFloor by uniform(floor)
  val thinFilmWashout by uniform(washout)
  val thinFilmModulate by uniform(modulate)
  val thinFilmRimBoost by uniform(rimBoost)
  val thinFilmPoolFrac by uniform(0.7f)
}

internal class DuotoneTestUniforms : ShaderUniforms() {
  val shadow by uniformColor(Color(0xFF1B1B3A))
  val highlight by uniformColor(Color(0xFFFFE8C7))
  val amount by uniform(1f)
}

internal class GlowTestUniforms : MirageLensUniforms()
