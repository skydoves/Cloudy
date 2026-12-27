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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.If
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
import com.skydoves.cloudy.edsl.float4
import com.skydoves.cloudy.edsl.floor
import com.skydoves.cloudy.edsl.foilHash
import com.skydoves.cloudy.edsl.fract
import com.skydoves.cloudy.edsl.greaterThan
import com.skydoves.cloudy.edsl.greaterThanEqual
import com.skydoves.cloudy.edsl.guard
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.half3
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.length
import com.skydoves.cloudy.edsl.lessThanEqual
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
import com.skydoves.cloudy.edsl.step
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.unaryMinus
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.edsl.xyz
import com.skydoves.cloudy.edsl.y
import com.skydoves.cloudy.internal.duotoneMatrix

/**
 * Bundled [MirageShader] presets, ready to apply.
 *
 * The look of a preset lives in the declared defaults of its uniforms, so every value can be changed or
 * animated from a `filter { … }` or `overlay { … }` block without compiling the shader again.
 *
 * A lens-shaped preset covers the whole node unless [MirageLensUniforms.lensCenter] and
 * [lensSize][MirageLensUniforms.lensSize] are set.
 */
@ExperimentalMirage
public object MirageShaders {

  /**
   * The iridescence of a thin film such as oil on water: colored rings that follow the edge of the lens
   * and the light. Tune the rings with the uniforms of [ThinFilmUniforms].
   */
  public val ThinFilm: ImageFilterShader<ThinFilmUniforms> =
    MirageShader.imageFilter("thinFilm", ::ThinFilmUniforms) { content, xy ->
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

  /**
   * A foil overlay — a content-free [GeneratorShader] (glare + flowing rainbow + anti-aliased sparkle)
   * drawn over the content. Declare it via `overlay(MirageShaders.Foil)` so it composites on top of any
   * filter result; its [mirageTime] reference lets the clock drive the sparkle shimmer.
   *
   * Authored as an eDSL body lambda — a Generate `main(float2 xy)` with an early-return [guard] and a
   * user-defined helper ([foilHash]).
   */
  public val Foil: GeneratorShader<FoilUniforms> =
    MirageShader.generate("foil", ::FoilUniforms) { xy ->
      val smoothEdgePx = 1.5f // SMOOTH_EDGE_PX

      val halfDim = lensSize * 0.5f
      val r = min(cornerRadius, min(halfDim.x, halfDim.y))
      val p = xy - lensCenter
      val sdf = sdRoundedBox(p, halfDim, r)

      guard(sdf greaterThan smoothEdgePx) { half4(0f) }

      val minHalf = min(halfDim.x, halfDim.y)
      val cLightVec = normalize(lightDir)
      val pNorm = p / minHalf
      val t = clamp(max(-sdf, 0f) / max(minHalf, 1f), 0f, 1f)

      val along = dot(pNorm, cLightVec)
      val glare = smoothstep(0.2f, 1f, along) * (1f - t)
      val dome = (1f - smoothstep(0f, 1f, length(pNorm))) * 0.5f

      val hueF = fract(along * foilBands + foilPhase + 0.05f * mirageTime)
      val hsv = clamp(
        abs(fract(float3(hueF) + float3(0f, 2f / 3f, 1f / 3f)) * 6f - 3f) - 1f,
        0f,
        1f,
      )
      val opd = (0.5f + 0.5f * t) * thinFilmGain
      val film =
        float3(0.5f, 0.5f, 0.5f) +
          float3(0.5f, 0.5f, 0.5f) * cos(6.28318530718f * opd * float3(1f, 1.18f, 1.42f))
      val rainbow = mix(hsv, film, 0.4f)

      val cell = floor(pNorm * sparkleDensity)
      val h = foilHash(cell)
      val cellUv = fract(pNorm * sparkleDensity) - float2(0.5f, 0.5f)
      val d = length(cellUv)
      val aa = clamp(sparkleDensity / max(minHalf, 1f), 0.02f, 0.25f)
      val dot0 = 1f - smoothstep(0.18f - aa, 0.18f + aa, d)
      val twinkle = 0.5f + 0.5f * sin(6.2831853f * (h + 0.3f * mirageTime))
      val spark = step(0.78f, h) * dot0 * twinkle * sparkleAmplitude

      val lum = clamp(glare + dome, 0f, 1f)
      val rgb = rainbow * lum + float3(spark)
      val a = clamp(lum + spark, 0f, 1f)
      val mask = 1f - smoothstep(-smoothEdgePx * 0.5f, smoothEdgePx * 0.5f, sdf)

      half4(half3(rgb) * half(mask), half(a * mask))
    }

  /**
   * A point-wise duotone grade: maps luminance onto a [shadow][DuotoneUniforms.shadow] →
   * [highlight][DuotoneUniforms.highlight] gradient and cross-fades by [amount][DuotoneUniforms.amount].
   * A [ColorFilterShader], which needs no lens framing. The defaults are a warm
   * split-tone (deep indigo shadows, cream highlights).
   *
   * Authored as an eDSL body lambda (a point-wise `kernel(float2 p, half4 src)`), emitted once and
   * reused for both dialects (AGSL and SkSL share this authoring surface).
   */
  public val Duotone: ColorFilterShader<DuotoneUniforms> =
    MirageShader.colorFilter(
      name = "duotone",
      uniformsFactory = ::DuotoneUniforms,
      colorMatrix = { ColorMatrix(duotoneMatrix(shadow.value, highlight.value, amount.value)) },
    ) { src ->
      val g = luma(src.rgb)
      val dz = mix(shadow.rgb, highlight.rgb, g)
      half4(mix(src.rgb, dz, amount), src.a)
    }
}

/** `1` for zero and above, else `-1`; the built-in `sign` returns `0` for zero. */
private fun oneIfPositive(v: Float1): Float1 =
  select(v greaterThanEqual 0f, float1(1f), float1(-1f))

/**
 * Lens-geometry + light uniforms shared by the lens-shaped presets ([MirageShaders.ThinFilm]
 * and [MirageShaders.Foil]). The property names *are* the uniform identifiers the
 * kernels read.
 *
 * Lens framing defaults to **auto**: an [Offset.Unspecified] [lensCenter] / [Size.Unspecified]
 * [lensSize] resolves at bind time to the node's center / full size, so a bare preset frames the node
 * it is attached to. A fixed default would instead pin the lens at the content origin, leaving
 * everything outside it as the kernels' unchanged content — on a backdrop card that reads
 * as "the effect draws behind the content".
 *
 * @property lensCenter the lens center in local px. Default [Offset.Unspecified] (auto: the node
 *   center at draw time — an interactive lens should feed a pointer-tracked value).
 * @property lensSize the lens size in px. Default [Size.Unspecified] (auto: the node size, so the
 *   lens covers the node full-bleed).
 * @property cornerRadius the lens corner radius in px. Default `50`.
 * @property lightDir the direction to the light (unnormalized). Default `(-1, -1)`.
 */
@ExperimentalMirage
public abstract class MirageLensUniforms : ShaderUniforms() {
  public val lensCenter: UniformOffset by uniform(Offset.Unspecified)
  public val lensSize: UniformSize by uniform(Size.Unspecified)
  public val cornerRadius: UniformFloat by uniform(50f)
  public val lightDir: UniformOffset by uniform(Offset(-1f, -1f))
}

/**
 * Uniforms for [MirageShaders.ThinFilm].
 *
 * @property thinFilmIntensity the strength of the effect; `0` turns it off. Default `0.6`.
 * @property thinFilmGain the number of rings. Default `3`.
 * @property thinFilmKRGB how fast the rings repeat in red, green and blue; the fourth value is unused.
 *   A larger spread gives more colors. Default `[1, 1.18, 1.42, 0]`.
 * @property thinFilmFloor the darkest value of a ring; lower gives more contrast. Default `0.12`.
 * @property thinFilmWashout how fast the inner rings fade to white. Default `0.16`.
 * @property thinFilmModulate how much the effect gathers around the light, from `0` for an even film to
 *   `1`. Default `1`.
 * @property thinFilmRimBoost how much the rim of the lens turns white. Default `0`.
 * @property thinFilmPoolFrac the radius of the lit area as a fraction of half the shorter side of the
 *   lens. Raise it on a wide lens. It has no effect when [thinFilmModulate] is `0`. Default `0.7`.
 */
@ExperimentalMirage
public class ThinFilmUniforms : MirageLensUniforms() {
  public val thinFilmIntensity: UniformFloat by uniform(0.6f)
  public val thinFilmGain: UniformFloat by uniform(3.0f)
  public val thinFilmKRGB: UniformVec4 by uniform4(floatArrayOf(1f, 1.18f, 1.42f, 0f))
  public val thinFilmFloor: UniformFloat by uniform(0.12f)
  public val thinFilmWashout: UniformFloat by uniform(0.16f)
  public val thinFilmModulate: UniformFloat by uniform(1f)
  public val thinFilmRimBoost: UniformFloat by uniform(0f)
  public val thinFilmPoolFrac: UniformFloat by uniform(0.7f)
}

/** Uniforms for [MirageShaders.Foil] — the 5 foil/sparkle uniforms plus the shared lens framing. */
@ExperimentalMirage
public class FoilUniforms : MirageLensUniforms() {
  public val foilBands: UniformFloat by uniform(5f)
  public val foilPhase: UniformFloat by uniform(0f)
  public val thinFilmGain: UniformFloat by uniform(3.6f)
  public val sparkleDensity: UniformFloat by uniform(16f)
  public val sparkleAmplitude: UniformFloat by uniform(0.3f)
}

/**
 * Uniforms for [MirageShaders.Duotone] — the two grade endpoints plus the blend amount. Point-wise, so
 * it carries no lens framing.
 *
 * @property shadow the color mapped to the darkest luminance. Default a deep indigo.
 * @property highlight the color mapped to the brightest luminance. Default a warm cream.
 * @property amount `0..1` cross-fade from the original toward the graded duotone. Default `1`.
 */
@ExperimentalMirage
public class DuotoneUniforms : ShaderUniforms() {
  public val shadow: UniformColor by uniformColor(Color(0xFF1B1B3A))
  public val highlight: UniformColor by uniformColor(Color(0xFFFFE8C7))
  public val amount: UniformFloat by uniform(1f)
}
