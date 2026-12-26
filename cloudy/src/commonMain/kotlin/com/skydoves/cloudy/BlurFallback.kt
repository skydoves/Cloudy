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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified

/**
 * What a background blur shows on devices that cannot blur in the draw itself, which are those with
 * Android 30 and below. Other platforms always blur and ignore it.
 *
 * ```kotlin
 * Modifier.cloudy(sky, fallback = BlurFallback.ColorOverlay(Color.White.copy(alpha = 0.8f)))
 * Modifier.cloudy(sky, fallback = BlurFallback.CpuBlur)
 * ```
 *
 * More kinds can be added later, so this is neither an enum nor a sealed type to branch on. Two
 * fallbacks are equal when they show the same thing.
 */
@Immutable
public class BlurFallback private constructor(internal val kind: Kind) {

  internal sealed interface Kind {
    data class ColorOverlay(val color: Color) : Kind
    data object CpuBlur : Kind
  }

  override fun equals(other: Any?): Boolean = other is BlurFallback && kind == other.kind

  override fun hashCode(): Int = kind.hashCode()

  override fun toString(): String = "BlurFallback.$kind"

  public companion object {
    private val DefaultColorOverlay = BlurFallback(Kind.ColorOverlay(Color.Unspecified))

    /**
     * A blurred copy of the background, made on the CPU. It costs more than a [ColorOverlay], the more
     * so for large areas and radii, and can trail a moving background by a few frames. The `tint` is
     * drawn over it, as over any other blur.
     */
    @Stable
    public val CpuBlur: BlurFallback = BlurFallback(Kind.CpuBlur)

    /**
     * A color over the sharp background, which costs next to nothing.
     *
     * A [color] given here replaces the `tint` of the modifier instead of mixing with it, so the
     * overlay is exactly this color. A tint that suits a blur is often too thin to keep text readable
     * over a sharp background; pass a more opaque color here. Without a [color] the overlay is the
     * `tint`, or [CloudyDefaults.DefaultScrimColor] when there is no tint either.
     *
     * `ColorOverlay(Color.Transparent)` draws nothing, not even the `tint`, so the sharp background
     * shows as it is. `ColorOverlay()` still covers it with the `tint` or the default color.
     *
     * @param color The color to draw, or [Color.Unspecified] to follow the `tint`.
     */
    @Stable
    public fun ColorOverlay(color: Color = Color.Unspecified): BlurFallback =
      if (color.isSpecified) BlurFallback(Kind.ColorOverlay(color)) else DefaultColorOverlay
  }
}

/** The color of a [BlurFallback.ColorOverlay] on a modifier with [tint], or null for another kind. */
internal fun BlurFallback.overlayColor(tint: Color): Color? = when (val kind = kind) {
  is BlurFallback.Kind.ColorOverlay -> when {
    kind.color.isSpecified -> kind.color
    tint == Color.Transparent -> CloudyDefaults.DefaultScrimColor
    else -> tint
  }

  BlurFallback.Kind.CpuBlur -> null
}
