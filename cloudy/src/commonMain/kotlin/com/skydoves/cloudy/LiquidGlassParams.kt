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
package com.skydoves.cloudy

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize

/**
 * Validated arguments of one Liquid Glass modifier call.
 *
 * Construct it before checking `enabled`, so an invalid argument throws even while the effect is
 * off.
 *
 * Data equality lets a recomposition with the same arguments skip the node.
 *
 * @property zoom an already resolved zoom; see [resolveLiquidGlassZoom].
 */
@Immutable
internal data class LiquidGlassParams(
  val lensCenter: Offset,
  val lensSize: DpSize,
  val cornerRadius: Dp,
  val refractionHeight: Float,
  val refractionAmount: Float,
  val dispersion: Float,
  val saturation: Float,
  val contrast: Float,
  val tint: Color,
  val rimWidth: Dp,
  val light: LiquidGlassLight,
  val tuning: SpecularTuning,
  val zoom: Float,
) {
  init {
    // Compares the values, because a comparison of Dp would let the NaN of Dp.Unspecified pass.
    require(lensSize.width.value > 0f) { "lensSize.width must be > 0, but was ${lensSize.width}" }
    require(lensSize.height.value > 0f) {
      "lensSize.height must be > 0, but was ${lensSize.height}"
    }
    require(cornerRadius.value >= 0f) { "cornerRadius must be >= 0, but was $cornerRadius" }
    require(refractionHeight >= 0f) { "refractionHeight must be >= 0, but was $refractionHeight" }
    require(refractionAmount >= 0f) { "refractionAmount must be >= 0, but was $refractionAmount" }
    require(dispersion >= 0f) { "dispersion must be >= 0, but was $dispersion" }
    require(saturation >= 0f) { "saturation must be >= 0, but was $saturation" }
    require(contrast >= 0f) { "contrast must be >= 0, but was $contrast" }
    require(rimWidth.value >= 0f) { "rimWidth must be >= 0, but was $rimWidth" }
  }
}

/**
 * Writes every uniform [LiquidGlassSource] declares. Call it on each draw: Skia throws on an
 * unset uniform, and RuntimeShader would draw with a garbage value.
 *
 * Reads the light direction here, in the draw phase, so a high-frequency light source invalidates
 * the draw without recomposing.
 */
internal inline fun LiquidGlassParams.writeUniforms(
  resolution: Size,
  density: Density,
  float: (name: String, value: Float) -> Unit,
  float2: (name: String, x: Float, y: Float) -> Unit,
  float4: (name: String, x: Float, y: Float, z: Float, w: Float) -> Unit,
) {
  float2("resolution", resolution.width, resolution.height)
  float2("lensCenter", lensCenter.x, lensCenter.y)
  float2("lensSize", density.toPx(lensSize.width), density.toPx(lensSize.height))
  float("cornerRadius", density.toPx(cornerRadius))
  float("zoom", zoom)
  float("refraction", refractionHeight)
  float("curve", refractionAmount)
  float("dispersion", dispersion)
  float("saturation", saturation)
  float("contrast", contrast)
  val srgbTint = tint.convert(ColorSpaces.Srgb)
  float4("tint", srgbTint.red, srgbTint.green, srgbTint.blue, srgbTint.alpha)
  // Only a switch in the shader; rimWidth and the specular intensity decide what is drawn.
  float("edge", 1f)
  // The shader cannot normalize a zero direction, such as a tilt that cancels the base: the lens would be black.
  val lightDir = normalizeOr(light.direction, LiquidGlassDefaults.LIGHT_DIR)
  float2("lightDir", lightDir.x, lightDir.y)
  float("specStrength", tuning.intensity)
  float("specPower", tuning.sharpness)
  float("specRimMix", tuning.rimMix)
  float("specWidthPx", density.toPx(rimWidth))
  float("specLightZ", tuning.lightZ)
  float("specDomeFrac", tuning.domeFrac)
  float("specBodyPower", tuning.bodyPower)
  float("specBodyGain", tuning.bodyGain)
  float("specFocalK", tuning.focalK)
  float("specPoolFrac", tuning.poolFrac)
  float("specPoolGain", tuning.poolGain)
}

internal fun Density.toPx(length: Dp): Float = length.toPx()
