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

package com.skydoves.cloudy.port

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.ImageFilterShader
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.Else
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Float3
import com.skydoves.cloudy.edsl.Float4
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.If
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.abs
import com.skydoves.cloudy.edsl.and
import com.skydoves.cloudy.edsl.b
import com.skydoves.cloudy.edsl.branch
import com.skydoves.cloudy.edsl.clamp
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.dot
import com.skydoves.cloudy.edsl.equalTo
import com.skydoves.cloudy.edsl.float1
import com.skydoves.cloudy.edsl.float2
import com.skydoves.cloudy.edsl.float3
import com.skydoves.cloudy.edsl.floor
import com.skydoves.cloudy.edsl.fract
import com.skydoves.cloudy.edsl.g
import com.skydoves.cloudy.edsl.greaterThan
import com.skydoves.cloudy.edsl.greaterThanEqual
import com.skydoves.cloudy.edsl.guard
import com.skydoves.cloudy.edsl.half3
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.length
import com.skydoves.cloudy.edsl.lessThanEqual
import com.skydoves.cloudy.edsl.local
import com.skydoves.cloudy.edsl.luma
import com.skydoves.cloudy.edsl.max
import com.skydoves.cloudy.edsl.min
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mix
import com.skydoves.cloudy.edsl.normalize
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.pow
import com.skydoves.cloudy.edsl.r
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.sdRoundedBox
import com.skydoves.cloudy.edsl.select
import com.skydoves.cloudy.edsl.shaderFunction
import com.skydoves.cloudy.edsl.smoothstep
import com.skydoves.cloudy.edsl.sqrt
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.unaryMinus
import com.skydoves.cloudy.edsl.w
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.edsl.xyz
import com.skydoves.cloudy.edsl.y

/**
 * The liquid glass shader, written with the DSL. This source set sees only the public API, so it proves
 * that an app can write a shader of this size. `LiquidGlassPortTest` compares the two pictures.
 */
public class GlassUniforms : ShaderUniforms() {
  internal val lensCenter by uniform(Offset.Zero)
  internal val lensSize by uniform(Size(1f, 1f))
  internal val cornerRadius by uniform(0f)
  internal val refraction by uniform(0f)
  internal val zoom by uniform(1f)
  internal val curve by uniform(0f)
  internal val dispersion by uniform(0f)
  internal val saturation by uniform(1f)
  internal val contrast by uniform(1f)
  internal val tint by uniform4(FloatArray(4))
  internal val edge by uniform(1f)
  internal val lightDir by uniform(Offset(-1f, -1f))
  internal val specStrength by uniform(0f)
  internal val specPower by uniform(1f)
  internal val specRimMix by uniform(0f)
  internal val specWidthPx by uniform(0f)
  internal val specLightZ by uniform(0f)
  internal val specDomeFrac by uniform(1f)
  internal val specBodyPower by uniform(1f)
  internal val specBodyGain by uniform(0f)
  internal val specFocalK by uniform(0f)
  internal val specPoolFrac by uniform(0f)
  internal val specPoolGain by uniform(0f)
}

private fun oneIfPositive(v: Float1) = select(v greaterThanEqual 0f, float1(1f), float1(-1f))

private fun quadrant(p: Float2) = float2(oneIfPositive(p.x), oneIfPositive(p.y))

private val surfaceDirection by shaderFunction(
  Float2,
  Float2,
  Float1,
  Float1,
  Float2,
) { p, halfDim, r, band ->
  val minHalf = min(halfDim.x, halfDim.y)
  val d = max(abs(p) - halfDim + min(max(r, band), minHalf), 0f)
  quadrant(p) * d / max(length(d), clamp(band - minHalf, 1.0e-4f, minHalf))
}

private val refractionBend by shaderFunction(
  Float2,
  Float2,
  Float1,
  Float1,
  Float1,
  Float2,
) { p, halfDim, r, sdf, band ->
  val curvature = 1f - clamp(-sdf / band, 0f, 1f)
  val rounded = (1f - sqrt(1f - curvature * curvature)) * surfaceDirection(p, halfDim, r, band)
  branch(r greaterThanEqual band) { rounded } Else {
    val curvatures = 1f - clamp((halfDim - abs(p)) / band, 0f, 1f)
    val square = p / max(abs(p), clamp(band - halfDim, float2(1.0e-4f), halfDim)) *
      (1f - sqrt(1f - curvatures * curvatures))
    mix(square, rounded, r / band)
  }
}

private val adjustColor by shaderFunction(
  Half4,
  Float1,
  Float1,
  Float4,
  Half4,
) { color, saturation, contrast, tint ->
  val vibrant = clamp(mix(half3(luma(color.rgb)), color.rgb, saturation), 0f, color.a)
  val middle = color.a * 0.5f
  val adjusted = clamp((vibrant - middle) * contrast + middle, 0f, color.a)
  mix(half4(adjusted, color.a), half4(half3(tint.xyz), 1f), tint.w)
}

private val grainRemainder by shaderFunction(Float1, Float1) { n ->
  n - 2039f * floor(n * (1f / 2039f) + 0.5f)
}

private val grain by shaderFunction(Float2, Float1) { cell ->
  val column = cell.x + 823f
  val n = grainRemainder(column * grainRemainder(column * column)) + cell.y
  fract(n * grainRemainder(n * n) * (1f / 2039f))
}

public val Glass: ImageFilterShader<GlassUniforms> =
  MirageShader.imageFilter("glass", ::GlassUniforms) { content, xy ->
    val halfDim = lensSize * 0.5f
    val minHalf = min(halfDim.x, halfDim.y)
    val r = min(cornerRadius, minHalf)
    val p = xy - lensCenter
    val sdf = sdRoundedBox(p, halfDim, r)
    guard(sdf greaterThan 1.5f) { content.eval(xy) }

    fun zoomed(at: Float2) = lensCenter + (at - lensCenter) / zoom
    fun sdfAt(at: Float2) = sdRoundedBox(at - lensCenter, halfDim, r)

    var at by local(xy)
    If((refraction greaterThan 0f) and (curve greaterThan 0f)) {
      at = xy - curve * minHalf * refractionBend(p, halfDim, r, sdf, minHalf * refraction)
    }

    var pixel by local(content.eval(zoomed(at)))
    val center = pixel
    If(dispersion greaterThan 0f) {
      val fromCenter = p / halfDim
      val shift = dispersion * fromCenter * fromCenter * fromCenter * minHalf * 0.1f
      val redAt = zoomed(at - shift)
      val blueAt = zoomed(at + shift)
      val red = branch(sdfAt(redAt) lessThanEqual 0f) { content.eval(redAt) } Else { center }
      val blue = branch(sdfAt(blueAt) lessThanEqual 0f) { content.eval(blueAt) } Else { center }
      pixel = half4(red.r, center.g, blue.b, max(center.a, max(red.a, blue.a)))
    }
    If((zoom equalTo 1f) and (center.a lessThanEqual 0f)) { pixel = content.eval(xy) }
    pixel = adjustColor(pixel, saturation, contrast, tint)

    If((edge greaterThan 0f) and (specStrength greaterThan 0f)) {
      val light = normalize(lightDir)
      val depth = clamp(max(-sdf, 0f) / max(minHalf * specDomeFrac, 1f), 0f, 1f)
      val rimCos = 1f - depth
      val rimSin = sqrt(max(1f - rimCos * rimCos, 0f))
      val rimDirection = surfaceDirection(p, halfDim, r, specWidthPx)
      val rimNormal = normalize(float3(rimDirection * rimCos, rimSin + 1.0e-3f))

      val slope = quadrant(p) * pow(abs(p) / halfDim, halfDim / minHalf)
      val bodyNormal = normalize(float3(slope / max(specDomeFrac, 1.0e-2f), 1f))
      val toLight = normalize(float3(light, specLightZ))

      val fromFocus = length(p - light * (minHalf * specFocalK))
      val pool = 1f - smoothstep(0f, max(minHalf * specPoolFrac, 1f), fromFocus)
      val inside = 1f - smoothstep(-6f, 0f, sdf)
      val focalPool = pool * pool * specStrength * specPoolGain * inside
      val sheen =
        pow(max(dot(bodyNormal, toLight), 0f), specBodyPower) * specStrength * specBodyGain

      fun glint(direction: Float3) =
        pow(max(dot(rimNormal, normalize(direction)), 0f), specPower) * specStrength
      val rimBand = smoothstep(-max(specWidthPx, 1f), 0f, sdf) * clamp(specWidthPx, 0f, 1f)
      val rim = glint(toLight + float3(0f, 0f, 1f)) * rimBand
      val back = glint(float3(-light, specLightZ)) * rimBand * 0.25f

      val dither = grain(floor(xy - floor(lensCenter))) - 0.5f
      val body = focalPool + sheen + dither * (1f / 255f) * specStrength
      val highlight = mix(body, rim + back, clamp(specRimMix, 0f, 1f))
      pixel = pixel + (1f - pixel) * clamp(highlight, 0f, 1f)
    }
    mix(content.eval(xy), pixel, 1f - smoothstep(-0.75f, 0.75f, sdf))
  }
