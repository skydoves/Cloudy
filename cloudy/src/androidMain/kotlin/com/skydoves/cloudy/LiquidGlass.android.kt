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

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import com.skydoves.cloudy.internal.LiquidGlassFallbackElement
import com.skydoves.cloudy.internal.LiquidGlassLayerElement

/**
 * Android implementation of [Modifier.liquidGlass].
 *
 * Uses RuntimeShader with RenderEffect on API 33+ for GPU-accelerated glass effects.
 * On older API levels, provides a fallback with saturation, contrast, tint, and rim effects.
 *
 * **Note:** For blur effects, use [Modifier.cloudy] separately.
 */
public actual fun Modifier.liquidGlass(
  lensCenter: Offset,
  lensSize: DpSize,
  cornerRadius: Dp,
  refractionHeight: Float,
  refractionAmount: Float,
  dispersion: Float,
  saturation: Float,
  contrast: Float,
  tint: Color,
  rimWidth: Dp,
  light: LiquidGlassLight,
  specular: LiquidGlassSpecular,
  enabled: Boolean,
  zoom: Float,
): Modifier = liquidGlassImpl(
  LiquidGlassParams(
    lensCenter = lensCenter,
    lensSize = lensSize,
    cornerRadius = cornerRadius,
    refractionHeight = refractionHeight,
    refractionAmount = refractionAmount,
    dispersion = dispersion,
    saturation = saturation,
    contrast = contrast,
    tint = tint,
    rimWidth = rimWidth,
    light = light,
    tuning = specular.toTuning(),
    zoom = resolvePlatformZoom(zoom),
  ),
  enabled = enabled,
)

/** Keeps the entry point that takes a [LiquidGlassGlow] available to already compiled callers. */
@Suppress("DEPRECATION")
@Deprecated(message = "Binary compatibility", level = DeprecationLevel.HIDDEN)
@Composable
public actual fun Modifier.liquidGlass(
  lensCenter: Offset,
  lensSize: Size,
  cornerRadius: Float,
  refraction: Float,
  curve: Float,
  dispersion: Float,
  saturation: Float,
  contrast: Float,
  tint: Color,
  edge: Float,
  light: LiquidGlassLight,
  glow: LiquidGlassGlow,
  enabled: Boolean,
  zoom: Float,
): Modifier = liquidGlass(
  lensCenter = lensCenter,
  lensSize = lensSize,
  cornerRadius = cornerRadius,
  refractionHeight = refraction,
  refractionAmount = curve,
  dispersion = dispersion,
  saturation = saturation,
  contrast = contrast,
  tint = tint,
  rimWidth = edgeToRimWidth(edge),
  light = light,
  specular = glow.toSpecular(edge),
  enabled = enabled,
  zoom = zoom,
)

/** Keeps the pre-zoom entry point available to already compiled callers. */
@Suppress("DEPRECATION")
@Deprecated(message = "Binary compatibility", level = DeprecationLevel.HIDDEN)
@Composable
public actual fun Modifier.liquidGlass(
  lensCenter: Offset,
  lensSize: Size,
  cornerRadius: Float,
  refraction: Float,
  curve: Float,
  dispersion: Float,
  saturation: Float,
  contrast: Float,
  tint: Color,
  edge: Float,
  light: LiquidGlassLight,
  glow: LiquidGlassGlow,
  enabled: Boolean,
): Modifier = liquidGlass(
  lensCenter = lensCenter,
  lensSize = lensSize,
  cornerRadius = cornerRadius,
  refractionHeight = refraction,
  refractionAmount = curve,
  dispersion = dispersion,
  saturation = saturation,
  contrast = contrast,
  tint = tint,
  rimWidth = edgeToRimWidth(edge),
  light = light,
  specular = glow.toSpecular(edge),
  enabled = enabled,
  zoom = LiquidGlassDefaults.ZOOM,
)

@ExperimentalLiquidGlassMotion
@Composable
public actual fun Modifier.liquidGlassTuned(
  lensCenter: Offset,
  lensSize: Size,
  cornerRadius: Float,
  refraction: Float,
  curve: Float,
  dispersion: Float,
  saturation: Float,
  contrast: Float,
  tint: Color,
  edge: Float,
  light: LiquidGlassLight,
  glowIntensity: Float,
  glowSharpness: Float,
  glowRimMix: Float,
  glowWidthPx: Float,
  enabled: Boolean,
  zoom: Float,
): Modifier = with(LocalDensity.current) {
  liquidGlassImpl(
    LiquidGlassParams(
      lensCenter = lensCenter,
      lensSize = lensSize.toDpSize(),
      cornerRadius = cornerRadius.toDp(),
      refractionHeight = refraction,
      refractionAmount = curve,
      dispersion = dispersion,
      saturation = saturation,
      contrast = contrast,
      tint = tint,
      rimWidth = (if (usesShader) glowWidthPx.coerceAtLeast(0f) else edgeToRimWidth(edge)).toDp(),
      light = light,
      tuning = SpecularTuning(
        intensity = if (edge > 0f) glowIntensity else 0f,
        sharpness = glowSharpness,
        rimMix = glowRimMix,
      ),
      zoom = resolvePlatformZoom(zoom),
    ),
    enabled = enabled,
  )
}

/** Preserves the entry point used by previously compiled callers. */
@Deprecated(message = "Binary compatibility", level = DeprecationLevel.HIDDEN)
@ExperimentalLiquidGlassMotion
@Composable
public actual fun Modifier.liquidGlassTuned(
  lensCenter: Offset,
  lensSize: Size,
  cornerRadius: Float,
  refraction: Float,
  curve: Float,
  dispersion: Float,
  saturation: Float,
  contrast: Float,
  tint: Color,
  edge: Float,
  light: LiquidGlassLight,
  glowIntensity: Float,
  glowSharpness: Float,
  glowRimMix: Float,
  glowWidthPx: Float,
  enabled: Boolean,
): Modifier = liquidGlassTuned(
  lensCenter = lensCenter,
  lensSize = lensSize,
  cornerRadius = cornerRadius,
  refraction = refraction,
  curve = curve,
  dispersion = dispersion,
  saturation = saturation,
  contrast = contrast,
  tint = tint,
  edge = edge,
  light = light,
  glowIntensity = glowIntensity,
  glowSharpness = glowSharpness,
  glowRimMix = glowRimMix,
  glowWidthPx = glowWidthPx,
  enabled = enabled,
  zoom = LiquidGlassDefaults.ZOOM,
)

private val usesShader: Boolean
  get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** The automatic zoom differs between the shader and the fallback, so resolve it per API level. */
private fun resolvePlatformZoom(zoom: Float): Float =
  resolveLiquidGlassZoom(zoom, fallback = !usesShader)

private fun Modifier.liquidGlassImpl(params: LiquidGlassParams, enabled: Boolean): Modifier = when {
  !enabled -> this
  usesShader -> this.then(LiquidGlassLayerElement(params))
  else -> this.then(LiquidGlassFallbackElement(params))
}
