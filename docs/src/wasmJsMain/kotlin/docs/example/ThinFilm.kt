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

package docs.example

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.ImageFilterShader
import com.skydoves.cloudy.MirageLensUniforms
import com.skydoves.cloudy.MirageShader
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
import com.skydoves.cloudy.edsl.greaterThan
import com.skydoves.cloudy.edsl.greaterThanEqual
import com.skydoves.cloudy.edsl.guard
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.half3
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.length
import com.skydoves.cloudy.edsl.local
import com.skydoves.cloudy.edsl.max
import com.skydoves.cloudy.edsl.min
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mix
import com.skydoves.cloudy.edsl.normalize
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.pow
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.sdRoundedBox
import com.skydoves.cloudy.edsl.select
import com.skydoves.cloudy.edsl.smoothstep
import com.skydoves.cloudy.edsl.sqrt
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.unaryMinus
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.edsl.xyz
import com.skydoves.cloudy.edsl.y

/**
 * An example of a lens shader that you write yourself: the iridescence of a thin film, such as oil on
 * water. Copy this file into your app to keep the look that `MirageShaders.ThinFilm` had.
 */
internal val ThinFilm: ImageFilterShader<ThinFilmUniforms> =
  MirageShader.imageFilter("thinFilm", ::ThinFilmUniforms) { content, xy ->
    val smoothEdgePx = 1.5f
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
 * @property thinFilmIntensity the strength of the effect; `0` turns it off.
 * @property thinFilmGain the number of rings.
 * @property thinFilmKRGB how fast the rings repeat in red, green and blue. The fourth value is unused.
 * @property thinFilmFloor the darkest value of a ring.
 * @property thinFilmWashout how fast the inner rings fade to white.
 * @property thinFilmModulate how much the effect gathers around the light, from `0` to `1`.
 * @property thinFilmRimBoost how much the rim of the lens turns white.
 * @property thinFilmPoolFrac the radius of the lit area as a fraction of half the shorter side.
 */
internal class ThinFilmUniforms : MirageLensUniforms() {
  val thinFilmIntensity by uniform(0.6f)
  val thinFilmGain by uniform(3f)
  val thinFilmKRGB by uniform4(floatArrayOf(1f, 1.18f, 1.42f, 0f))
  val thinFilmFloor by uniform(0.12f)
  val thinFilmWashout by uniform(0.16f)
  val thinFilmModulate by uniform(1f)
  val thinFilmRimBoost by uniform(0f)
  val thinFilmPoolFrac by uniform(0.7f)
}

/** `1` for zero and above, else `-1`; the built-in `sign` returns `0` for zero. */
private fun oneIfPositive(v: Float1): Float1 =
  select(v greaterThanEqual 0f, float1(1f), float1(-1f))
