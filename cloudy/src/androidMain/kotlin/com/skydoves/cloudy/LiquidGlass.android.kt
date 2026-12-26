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

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode

/**
 * Android implementation of [Modifier.liquidGlass].
 *
 * Uses RuntimeShader with RenderEffect on API 33+ for GPU-accelerated glass effects.
 * On older API levels, provides a fallback with saturation, contrast, tint, and rim effects.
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
    rimWidth = if (usesShader) glowWidthPx.coerceAtLeast(0f) else edgeToRimWidth(edge),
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

@Composable
private fun Modifier.liquidGlassImpl(params: LiquidGlassParams, enabled: Boolean): Modifier {
  if (!enabled || LocalInspectionMode.current) {
    return this
  }

  return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    liquidGlassApi33(params)
  } else {
    // Pass plain values, not params: a new params instance per recomposition would rebuild the
    // drawWithCache block even when nothing the fallback draws has changed.
    liquidGlassFallback(
      zoom = params.zoom,
      lensCenter = params.lensCenter,
      lensSize = params.lensSize,
      cornerRadius = params.cornerRadius,
      saturation = params.saturation,
      contrast = params.contrast,
      tint = params.tint,
      rimWidth = params.rimWidth,
    )
  }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.liquidGlassApi33(params: LiquidGlassParams): Modifier {
  // Cache the RuntimeShader across recompositions.
  val shader = remember {
    try {
      RuntimeShader(LiquidGlassShaderSource.AGSL)
    } catch (e: Exception) {
      Log.w("LiquidGlass", "RuntimeShader compilation failed", e)
      null
    }
  }

  if (shader == null) {
    return this
  }

  return this.graphicsLayer {
    if (size.width > 0 && size.height > 0) {
      params.writeUniforms(
        resolution = size,
        float = { name, value -> shader.setFloatUniform(name, value) },
        float2 = { name, x, y -> shader.setFloatUniform(name, x, y) },
        float4 = { name, x, y, z, w -> shader.setFloatUniform(name, x, y, z, w) },
      )

      // "content" binds to the underlying layer.
      renderEffect = RenderEffect
        .createRuntimeShaderEffect(shader, "content")
        .asComposeRenderEffect()
      // A runtime shader effect paints past an unclipped layer, over everything around the node.
      clip = true
    }
  }
}

/**
 * Fallback implementation for Android < 33.
 *
 * Provides lens-centered magnification with approximate color overlays, tint, and rim effects.
 * The lens refraction/distortion effect is not available without RuntimeShader (API 33+).
 *
 * For blur effects, use [Modifier.cloudy] separately.
 */
@Composable
private fun Modifier.liquidGlassFallback(
  zoom: Float,
  lensCenter: Offset,
  lensSize: Size,
  cornerRadius: Float,
  saturation: Float,
  contrast: Float,
  tint: Color,
  rimWidth: Float,
): Modifier {
  // No layer allocation/recording when callers opt out of magnification.
  val contentLayer = if (zoom != 1f) rememberGraphicsLayer() else null
  return this.drawWithCache {
    val halfWidth = lensSize.width / 2f
    val halfHeight = lensSize.height / 2f
    val lensLeft = lensCenter.x - halfWidth
    val lensTop = lensCenter.y - halfHeight
    val clampedCornerRadius = cornerRadius.coerceAtMost(minOf(halfWidth, halfHeight))

    val lensPath = Path().apply {
      addRoundRect(
        RoundRect(
          left = lensLeft,
          top = lensTop,
          right = lensLeft + lensSize.width,
          bottom = lensTop + lensSize.height,
          cornerRadius = CornerRadius(clampedCornerRadius, clampedCornerRadius),
        ),
      )
    }

    onDrawWithContent {
      if (contentLayer == null) {
        drawContent()
      } else {
        // Record once, replay disjoint regions: drawing a scaled copy over the original would
        // double-composite translucent content and leave unscaled pixels visible through it.
        contentLayer.record { this@onDrawWithContent.drawContent() }
        clipPath(lensPath, clipOp = ClipOp.Difference) {
          drawLayer(contentLayer)
        }
        clipPath(lensPath) {
          scale(scale = zoom, pivot = lensCenter) {
            drawLayer(contentLayer)
          }
        }
      }

      if (saturation != 1f || contrast != 1f) {
        clipPath(lensPath) {
          // Approximation only: without a shader we can't re-render content through a color filter, so
          // simulate it with an overlay. Absolute deviation from 1.0 handles over/under in both cases.
          val saturationDelta = kotlin.math.abs(1f - saturation).coerceIn(0f, 1f)
          val contrastDelta = kotlin.math.abs(1f - contrast).coerceIn(0f, 1f)
          val overlayAlpha = 0.3f * (saturationDelta + contrastDelta)
          if (overlayAlpha > 0f) {
            drawRect(
              color = Color.Gray.copy(alpha = overlayAlpha.coerceIn(0f, 0.5f)),
              topLeft = Offset(lensLeft, lensTop),
              size = lensSize,
            )
          }
        }
      }

      if (tint != Color.Transparent && tint.alpha > 0f) {
        clipPath(lensPath) {
          drawRect(
            color = tint,
            topLeft = Offset(lensLeft, lensTop),
            size = lensSize,
          )
        }
      }

      if (rimWidth > 0f) {
        drawPath(
          path = lensPath,
          color = FALLBACK_RIM_COLOR,
          style = Stroke(width = rimWidth),
        )
      }
    }
  }
}

private val FALLBACK_RIM_COLOR = Color.White.copy(alpha = 0.1f)
