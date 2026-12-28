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
import androidx.compose.runtime.Stable

/**
 * The state of a blur, as reported by `onStateChanged`.
 *
 * Only this library defines states, and a later version can add more. Give a `when` over a state an
 * `else` branch.
 */
@Stable
public abstract class CloudyState internal constructor() {

  /**
   * Represents the initial state where no blur processing has been initiated.
   * This is the default state before any blur operation begins.
   */
  @Stable
  public data object Idle : CloudyState()

  /**
   * Represents the state where blur processing is currently in progress.
   * This state indicates that the blur operation is running and the UI
   * should show appropriate loading indicators if needed.
   */
  @Stable
  public data object Loading : CloudyState()

  /**
   * Represents the successful completion of the blur processing operation.
   *
   * It has these subtypes, and a later version can add more:
   * - [Applied]: GPU-accelerated blur was applied in the rendering pipeline (no bitmap available)
   * - [Captured]: CPU-based blur completed with a captured bitmap
   * - [ColorOverlay]: a color was drawn instead of a blur
   *
   * ## Platform Behavior
   * - **iOS**: Returns [Applied] (Skia ImageFilter via Metal GPU)
   * - **Android 31+**: Returns [Applied] (RenderEffect GPU)
   * - **Android 30-**: Returns [Captured] (Native C++ CPU blur with bitmap), or [ColorOverlay] for a
   *   backdrop blur with [BlurFallback.ColorOverlay], which is the default
   *
   * @see Applied
   * @see Captured
   * @see ColorOverlay
   */
  @Stable
  public abstract class Success internal constructor() : CloudyState() {

    /**
     * GPU-accelerated blur was applied directly in the rendering pipeline.
     *
     * This state is returned when using GPU-based blur implementations:
     * - iOS: Skia ImageFilter.makeBlur() with Metal backend
     * - Android 31+: RenderEffect.createBlurEffect()
     *
     * No bitmap is extracted for performance reasons (avoiding GPU→CPU readback).
     */
    @Immutable
    public data object Applied : Success()

    /**
     * CPU-based blur completed with a captured bitmap.
     *
     * This state is returned when using CPU-based blur implementations:
     * - Android 30 and below: Native C++ RenderScriptToolkit
     *
     * You can keep the bitmap and draw it at any later time, even after a newer state or after the
     * blur leaves the screen. Do not change, recycle or [dispose] it: the blur may still draw it. The
     * garbage collector frees it once nothing uses it anymore.
     *
     * Note: Uses @Stable instead of @Immutable because PlatformBitmap wraps
     * platform-specific bitmap types (e.g., Android Bitmap) that are mutable.
     *
     * @property bitmap The resulting blurred bitmap.
     */
    @Stable
    public data class Captured(public val bitmap: PlatformBitmap) : Success()

    /**
     * A color was drawn over the sharp background instead of a blur.
     *
     * This state is returned when CPU-based blur is disabled on Android 30 and below:
     * - With [BlurFallback.ColorOverlay] (default)
     * - A color is shown over the sharp background instead of a blur
     *
     * This follows the Haze library approach for better performance on older devices.
     */
    @Immutable
    public data object ColorOverlay : Success()

    /** The former name of [ColorOverlay]. Both names are the same object. */
    @Deprecated(
      "Renamed to ColorOverlay.",
      ReplaceWith("CloudyState.Success.ColorOverlay", "com.skydoves.cloudy.CloudyState"),
    )
    public typealias Scrim = ColorOverlay
  }

  /**
   * Represents a failed blur processing operation.
   * @property throwable The exception that caused the blur operation to fail.
   *                    This can be used for error reporting and debugging.
   */
  @Immutable
  public data class Error(val throwable: Throwable) : CloudyState()

  /** The former name of [Idle]. Both names are the same object. */
  @Deprecated(
    "Renamed to Idle.",
    ReplaceWith("CloudyState.Idle", "com.skydoves.cloudy.CloudyState"),
  )
  public typealias Nothing = Idle
}
