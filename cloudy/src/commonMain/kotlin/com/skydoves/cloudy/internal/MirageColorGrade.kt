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

import androidx.compose.ui.graphics.Color

/** BT.709 luma weights — must match `luma` in the Duotone kernel. */
private val LUMA = floatArrayOf(0.2126f, 0.7152f, 0.0722f)

/**
 * The 4x5 row-major color matrix (rows R,G,B,A; cols R,G,B,A,offset, with the offset in 0..255) that
 * gives the colors of [MirageShaders.Duotone][com.skydoves.cloudy.MirageShaders.Duotone].
 *
 * It is exact on opaque pixels, where the kernel is affine in the source color. The kernel gets
 * premultiplied colors but adds the shadow unscaled, so translucent pixels differ:
 * ```
 *   g       = dot(rgb, LUMA)                              // BT.709 luminance
 *   dz_c    = shadow_c + g * (highlight_c - shadow_c)     // shadow->highlight ramp
 *   out_c   = (1 - amount) * rgb_c + amount * dz_c        // cross-fade toward the ramp
 *   out_a   = a                                           // alpha untouched
 * ```
 * Substituting `g` and grouping by input channel gives one matrix row per output channel c:
 * ```
 *   out_c = amount*(highlight_c - shadow_c) * (LUMA·rgb)    // luminance mix
 *         + (1 - amount) * rgb_c                            // passthrough on channel c
 *         + amount * shadow_c                               // translation
 * ```
 */
internal fun duotoneMatrix(shadow: Color, highlight: Color, amount: Float): FloatArray {
  val s = floatArrayOf(shadow.red, shadow.green, shadow.blue)
  val h = floatArrayOf(highlight.red, highlight.green, highlight.blue)

  // Row-major 4x5. Start at zero; fill each RGB row, alpha passthrough.
  val m = FloatArray(20)
  for (c in 0 until 3) {
    val delta = amount * (h[c] - s[c]) // coefficient on the luminance dot
    val row = c * 5
    m[row + 0] = delta * LUMA[0]
    m[row + 1] = delta * LUMA[1]
    m[row + 2] = delta * LUMA[2]
    m[row + c] += (1f - amount) // passthrough term on this channel's own input
    // android.graphics.ColorMatrix applies the offset column in 0..255 units.
    m[row + 4] = amount * s[c] * 255f
  }
  // Alpha row: pass alpha through unchanged.
  m[15 + 3] = 1f

  return m
}
