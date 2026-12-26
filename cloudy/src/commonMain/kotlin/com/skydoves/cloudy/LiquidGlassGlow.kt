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

/**
 * Former name of [LiquidGlassSpecular]. Only the deprecated `glow` argument of
 * [Modifier.liquidGlass][liquidGlass] accepts it.
 */
@Deprecated(
  "Renamed to LiquidGlassSpecular.",
  ReplaceWith("LiquidGlassSpecular", "com.skydoves.cloudy.LiquidGlassSpecular"),
)
@Immutable
public class LiquidGlassGlow internal constructor(
  public val intensity: Float,
  public val sharpness: Float,
) {
  @Suppress("DEPRECATION")
  override fun equals(other: Any?): Boolean = this === other ||
    (other is LiquidGlassGlow && intensity == other.intensity && sharpness == other.sharpness)

  override fun hashCode(): Int {
    // Normalize -0.0f to 0.0f: it compares == in equals() but Float.hashCode() hashes its bits.
    val i = if (intensity == 0f) 0f else intensity
    val s = if (sharpness == 0f) 0f else sharpness
    return i.hashCode() * 31 + s.hashCode()
  }

  override fun toString(): String = "LiquidGlassGlow(intensity=$intensity, sharpness=$sharpness)"

  public companion object {
    /** Former name of the [LiquidGlassSpecular] factory. */
    @Suppress("DEPRECATION")
    public operator fun invoke(
      intensity: Float = LiquidGlassDefaults.SPECULAR_INTENSITY,
      sharpness: Float = LiquidGlassDefaults.SPECULAR_SHARPNESS,
    ): LiquidGlassGlow = LiquidGlassGlow(intensity, sharpness)
  }
}

@Suppress("DEPRECATION")
internal fun LiquidGlassGlow.toSpecular(edge: Float): LiquidGlassSpecular =
  // An edge of 0 used to turn the whole highlight off, not only the rim.
  if (edge > 0f) LiquidGlassSpecular(intensity, sharpness) else LiquidGlassDefaults.NoSpecular
