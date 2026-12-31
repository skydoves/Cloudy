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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * Captures the content of this composable to a [GraphicsLayer] for background blur.
 *
 * Apply this modifier to the container that holds the background content you want
 * to blur. Child composables can then use [Modifier.cloudy] with the same [Sky]
 * to apply backdrop blur effects.
 *
 * ## Usage
 *
 * ```kotlin
 * val sky = rememberSky()
 *
 * Box(modifier = Modifier.sky(sky)) {
 *   // This content is captured for blur
 *   Image(painter = backgroundPainter, modifier = Modifier.fillMaxSize())
 *
 *   // This child blurs the captured background
 *   Card(
 *     modifier = Modifier.cloudy(sky = sky, radius = 8.dp),
 *     // An opaque card would hide the blur, which is behind its content
 *     colors = CardDefaults.cardColors(containerColor = Color.Transparent),
 *   ) {
 *     Text("Glass Card")
 *   }
 * }
 * ```
 *
 * ## Performance
 *
 * - Overlays follow the content by themselves, see [Sky.invalidate] for the exceptions
 * - Nothing is recorded or drawn while the screen stands still
 * - On Android, `cloudy(sky)` on API 30 and below, `mirage(sky)`, and `cloudy(sky)` with a layer between it
 *   and its sky draw a capture of the content. They capture once or more for each frame in which
 *   the content changes, and not at all while it stands still, even if something on the glass moves.
 *   The first seconds after a scroll and content with a `RuntimeShader` are exceptions.
 *   To tell, the drawing of the content runs once or twice more after a frame in which any state changed
 * - The original content is still drawn to screen after capture
 * - Layer is released when the modifier leaves composition
 *
 * @param sky The [Sky] state holder to store the captured content.
 * @return A [Modifier] that captures content for background blur.
 *
 * @see Sky
 * @see rememberSky
 * @see cloudy
 */
public expect fun Modifier.sky(sky: Sky): Modifier

/**
 * Applies a background blur (backdrop blur) effect using the content captured by [Modifier.sky].
 *
 * This modifier reads the background content from [sky] and renders it with a blur effect,
 * clipped to this composable's bounds. This creates a glassmorphism/frosted glass effect
 * where content behind this composable appears blurred.
 *
 * ## Platform Behavior
 *
 * | Platform | API Level | Implementation | Progressive Blur |
 * |----------|-----------|----------------|------------------|
 * | Android | 31+ | RenderEffect | Supported |
 * | Android | 30- | Color overlay, or bitmap + CPU with [BlurFallback.CpuBlur] | Supported with [BlurFallback.CpuBlur] |
 * | iOS/macOS/Desktop/WASM | - | Skia BlurEffect | Supported |
 *
 * ## Usage
 *
 * ```kotlin
 * val sky = rememberSky()
 *
 * Box(modifier = Modifier.sky(sky)) {
 *   AsyncImage(model = "background.jpg", modifier = Modifier.fillMaxSize())
 *
 *   // Basic backdrop blur
 *   Card(
 *     modifier = Modifier
 *       .cloudy(sky = sky, radius = 8.dp),
 *     colors = CardDefaults.cardColors(containerColor = Color.Transparent),
 *   ) {
 *     Text("Glass Card")
 *   }
 *
 *   // Progressive blur (fades from blurred to clear)
 *   Box(
 *     modifier = Modifier
 *       .cloudy(
 *         sky = sky,
 *         radius = 10.dp,
 *         progressive = CloudyProgressive.TopToBottom(),
 *         tint = Color.White.copy(alpha = 0.1f),
 *       )
 *   )
 * }
 * ```
 *
 * @param sky The [Sky] state holder containing the captured background content.
 * @param radius The blur radius. Must be non-negative. `0.dp` draws the backdrop without a blur or fallback.
 *               It is converted to pixels and passed to the platform blur (RenderEffect on API 31+,
 *               Skia BlurEffect on Skiko targets), which converts it to a Gaussian sigma
 *               internally (HWUI uses `sigma = 0.57735 * radius + 0.5`).
 *               The CPU blur on Android 30 and below does not blur more above about 290
 *               pixels.
 * @param progressive The progressive blur configuration. Use [CloudyProgressive.None]
 *                    for uniform blur, or [CloudyProgressive.TopToBottom]/[CloudyProgressive.BottomToTop]
 *                    for gradient blur effects. Defaults to [CloudyProgressive.None].
 * @param tint Optional tint color to blend over the blurred background.
 *             Use semi-transparent colors for best results.
 *             Defaults to [Color.Transparent] (no tint).
 * @param light Optional [LiquidGlassLight] for a specular highlight over the blur. Only motion-driven
 * light sources require experimental opt-in. Defaults to null (no highlight).
 * @param enabled If false, disables the blur effect and renders nothing (transparent).
 * @param fallback What to show on Android 30 and below, where the platform has no blur: a color, which
 *                 is the default, or a CPU blur that costs more. A color given to
 *                 [BlurFallback.ColorOverlay] replaces [tint] there. Other platforms ignore it.
 * @param shape The shape the blurred backdrop is clipped to. Use a rounded shape to match a
 *              rounded glass surface so the blur follows its corners instead of leaving a hard
 *              rectangular inner box. Defaults to [RectangleShape] (a plain rectangular clip),
 *              which preserves the previous behavior for existing callers.
 * @param onStateChanged Callback invoked when the blur state changes.
 * @return A [Modifier] with the background blur effect applied.
 *
 * @see Sky
 * @see Modifier.sky
 * @see CloudyProgressive
 * @see CloudyState
 */
public expect fun Modifier.cloudy(
  sky: Sky,
  radius: Dp = CloudyDefaults.BackgroundBlurRadius,
  progressive: CloudyProgressive = CloudyProgressive.None,
  tint: Color = Color.Transparent,
  light: LiquidGlassLight? = null,
  enabled: Boolean = true,
  fallback: BlurFallback = BlurFallback.ColorOverlay(),
  shape: Shape = RectangleShape,
  onStateChanged: (CloudyState) -> Unit = IgnoreState,
): Modifier

/** [cloudy] with a radius in pixels, which blurs less the denser the screen is. */
@Deprecated(
  "Pass the radius in Dp. The replacement keeps the pixel radius; " +
    "for the same blur on every screen pass a Dp value, such as 8.dp.",
  ReplaceWith(
    "cloudy(sky, with(LocalDensity.current) { radius.toDp() }, progressive, tint, light, " +
      "enabled, if (cpuBlurEnabled) BlurFallback.CpuBlur else BlurFallback.ColorOverlay(), " +
      "shape, onStateChanged)",
    "androidx.compose.ui.platform.LocalDensity",
    "com.skydoves.cloudy.BlurFallback",
  ),
)
@Composable
public fun Modifier.cloudy(
  sky: Sky,
  // Required: with a default here too, a call without a radius would match both overloads.
  radius: Int,
  progressive: CloudyProgressive = CloudyProgressive.None,
  tint: Color = Color.Transparent,
  light: LiquidGlassLight? = null,
  enabled: Boolean = true,
  cpuBlurEnabled: Boolean = false,
  shape: Shape = RectangleShape,
  onStateChanged: (CloudyState) -> Unit = IgnoreState,
): Modifier = cloudy(
  sky = sky,
  radius = with(LocalDensity.current) { radius.toDp() },
  progressive = progressive,
  tint = tint,
  light = light,
  enabled = enabled,
  fallback = if (cpuBlurEnabled) BlurFallback.CpuBlur else BlurFallback.ColorOverlay(),
  shape = shape,
  onStateChanged = onStateChanged,
)
