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
package com.skydoves.cloudy.internal

import kotlin.math.sqrt

/** The largest radius one native pass accepts. */
private const val MAX_NATIVE_RADIUS = 25f

/**
 * How far a capture is reduced once more before a blur of [radius] screen pixels. A blur this wide
 * hides the coarser pixels, costs less on them, and stays below [MAX_NATIVE_RADIUS] for longer.
 */
internal fun cpuBlurReduction(radius: Int): Int = when {
  radius >= 128 -> 4
  radius >= 40 -> 2
  else -> 1
}

/**
 * The native radius that blurs a capture at 1/[captureScale] size, reduced by [cpuBlurReduction], like
 * a `RenderEffect` of [radius] screen pixels on Android 31 and above. Both are Gaussians, but HWUI's
 * sigma is `0.57735 * radius + 0.5` and the native one `0.4 * radius + 0.6`.
 */
internal fun cpuBlurRadius(radius: Int, captureScale: Int): Float {
  val reduction = cpuBlurReduction(radius)
  val sigma = (0.57735f * radius + 0.5f) / (captureScale * reduction)
  // Averaging the capture and scaling it back up already blur by about half a reduced pixel.
  val remaining = if (reduction == 1) sigma else sqrt(sigma * sigma - 0.25f)
  return ((remaining - 0.6f) / 0.4f).coerceIn(1f, MAX_NATIVE_RADIUS)
}
