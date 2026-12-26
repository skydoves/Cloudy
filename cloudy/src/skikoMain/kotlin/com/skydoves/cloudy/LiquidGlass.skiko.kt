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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/**
 * Skiko implementation of [Modifier.liquidGlass].
 *
 * Uses Skia's RuntimeEffect with ImageFilter.makeRuntimeShader for GPU-accelerated glass effects.
 * This implementation is shared across iOS, macOS, JVM Desktop, and WASM platforms.
 *
 * **Note:** For blur effects, use [Modifier.cloudy] separately.
 */
@Composable
public actual fun Modifier.liquidGlass(
  lensCenter: Offset,
  lensSize: Size,
  cornerRadius: Float,
  refractionHeight: Float,
  refractionAmount: Float,
  dispersion: Float,
  saturation: Float,
  contrast: Float,
  tint: Color,
  rimWidth: Float,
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
    zoom = resolveLiquidGlassZoom(zoom, fallback = false),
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
): Modifier = liquidGlassImpl(
  LiquidGlassParams(
    lensCenter = lensCenter,
    lensSize = lensSize,
    cornerRadius = cornerRadius,
    refractionHeight = refraction,
    refractionAmount = curve,
    dispersion = dispersion,
    saturation = saturation,
    contrast = contrast,
    tint = tint,
    rimWidth = glowWidthPx.coerceAtLeast(0f),
    light = light,
    tuning = SpecularTuning(
      intensity = if (edge > 0f) glowIntensity else 0f,
      sharpness = glowSharpness,
      rimMix = glowRimMix,
    ),
    zoom = resolveLiquidGlassZoom(zoom, fallback = false),
  ),
  enabled = enabled,
)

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

@Composable
private fun Modifier.liquidGlassImpl(params: LiquidGlassParams, enabled: Boolean): Modifier {
  if (!enabled) {
    return this
  }

  // Cache the RuntimeEffect + RuntimeShaderBuilder across recompositions.
  // Contract: a shader that fails to compile degrades gracefully (glass silently absent) rather
  // than crashing the host — the shipped SKSL is known-good so this never fires in practice.
  // Note: this is the inverse of MirageBackendProgram.skiko, which lets makeForShader throw
  // (fail-fast) since a Mirage program is user-authored and a compile error is a caller bug.
  val shaderBuilder = remember {
    try {
      val effect = RuntimeEffect.makeForShader(LiquidGlassShaderSource.SKSL)
      RuntimeShaderBuilder(effect)
    } catch (e: Exception) {
      null
    }
  }

  if (shaderBuilder == null) {
    return this
  }

  return this.graphicsLayer {
    if (size.width > 0 && size.height > 0) {
      params.writeUniforms(
        resolution = size,
        float = { name, value -> shaderBuilder.uniform(name, value) },
        float2 = { name, x, y -> shaderBuilder.uniform(name, x, y) },
        float4 = { name, x, y, z, w -> shaderBuilder.uniform(name, x, y, z, w) },
      )

      // "content" binds to the underlying content (null input = source content).
      // A fresh ImageFilter per draw is inherent to skiko's RenderEffect model: the layer's
      // renderEffect setter neither reuses nor closes the prior filter, so we cannot close ours
      // (the layer draws it after this block). skiko reclaims the orphaned native filter via its
      // phantom-reference cleaner thread — a cost of the model, not a leak.
      val imageFilter = ImageFilter.makeRuntimeShader(
        runtimeShaderBuilder = shaderBuilder,
        shaderName = "content",
        input = null,
      )

      renderEffect = imageFilter.asComposeRenderEffect()
    }
  }
}
