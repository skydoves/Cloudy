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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * One instance on every platform, so that calls without a callback build equal modifiers and a
 * recomposition does not redraw the blur.
 */
internal val IgnoreState: (CloudyState) -> Unit = {}

/**
 * Applies a cross-platform blur effect to the current modifier.
 *
 * This modifier uses GPU-accelerated blur when available for optimal performance,
 * with a CPU-based fallback for older platforms.
 *
 * ## Platform Behavior
 *
 * | Platform | Implementation | State Returned |
 * |----------|----------------|----------------|
 * | iOS | Skia BlurEffect (Metal GPU) | [CloudyState.Success.Applied] |
 * | Android 31+ | RenderEffect (GPU) | [CloudyState.Success.Applied] |
 * | Android 30- | Native C++ (CPU) | [CloudyState.Success.Captured] |
 *
 * ## Success State Types
 *
 * - **[CloudyState.Success.Applied]**: GPU blur applied directly in rendering pipeline.
 *   No bitmap is available (GPU→CPU extraction avoided for performance).
 *
 * - **[CloudyState.Success.Captured]**: CPU blur completed with captured bitmap.
 *   The blurred bitmap is available via [CloudyState.Success.Captured.bitmap].
 *
 * ## Example Usage
 *
 * ```kotlin
 * Box(
 *   modifier = Modifier.cloudy(
 *     radius = 6.dp,
 *     onStateChanged = { state ->
 *       when (state) {
 *         is CloudyState.Success.Applied -> {
 *           // GPU blur applied, no bitmap available
 *         }
 *         is CloudyState.Success.Captured -> {
 *           // CPU blur done, bitmap available: state.bitmap
 *         }
 *         is CloudyState.Loading -> { /* Processing */ }
 *         is CloudyState.Error -> { /* Handle error */ }
 *         CloudyState.Idle -> { /* Initial state */ }
 *         else -> { /* A state added in a later version */ }
 *       }
 *     }
 *   )
 * )
 * ```
 *
 * @param radius The blur radius for both the x and y axes. Must be non-negative.
 *               It is converted to pixels and passed to the platform blur (RenderEffect on API 31+,
 *               Skia BlurEffect on Skiko targets), which converts it to a Gaussian sigma
 *               internally (HWUI uses `sigma = 0.57735 * radius + 0.5`). This matches
 *               `Modifier.blur(radius)` and the legacy CPU path.
 *               On Android API 30 and below, the blur does not get wider above about 290 pixels.
 * @param enabled If false, disables the blur effect and returns the original modifier.
 * @param onStateChanged Callback invoked when the blur state changes.
 *        Check the state type to determine if a bitmap is available.
 * @return A [Modifier] with the blur effect applied.
 *
 * @see CloudyState.Success.Applied
 * @see CloudyState.Success.Captured
 */
public expect fun Modifier.cloudy(
  radius: Dp = CloudyDefaults.ContentBlurRadius,
  enabled: Boolean = true,
  onStateChanged: (CloudyState) -> Unit = IgnoreState,
): Modifier

/** [cloudy] with a radius in pixels, which blurs less the denser the screen is. */
@Deprecated(
  "Pass the radius in Dp. The replacement keeps the pixel radius; " +
    "for the same blur on every screen pass a Dp value, such as 6.dp.",
  ReplaceWith(
    "cloudy(with(LocalDensity.current) { radius.toDp() }, enabled, onStateChanged)",
    "androidx.compose.ui.platform.LocalDensity",
  ),
)
@Composable
public fun Modifier.cloudy(
  radius: Int,
  enabled: Boolean = true,
  onStateChanged: (CloudyState) -> Unit = IgnoreState,
): Modifier = cloudy(
  radius = with(LocalDensity.current) { radius.toDp() },
  enabled = enabled,
  onStateChanged = onStateChanged,
)
