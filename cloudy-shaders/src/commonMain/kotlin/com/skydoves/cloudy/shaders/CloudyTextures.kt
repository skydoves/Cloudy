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
@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy.shaders

import com.skydoves.cloudy.ColorFilterShader
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.ImageFilterShader
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.abs
import com.skydoves.cloudy.edsl.clamp
import com.skydoves.cloudy.edsl.cos
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.dot
import com.skydoves.cloudy.edsl.float1
import com.skydoves.cloudy.edsl.float2
import com.skydoves.cloudy.edsl.floor
import com.skydoves.cloudy.edsl.fract
import com.skydoves.cloudy.edsl.greaterThan
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.half3
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.lessThan
import com.skydoves.cloudy.edsl.local
import com.skydoves.cloudy.edsl.luma
import com.skydoves.cloudy.edsl.max
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mirageDensity
import com.skydoves.cloudy.edsl.mirageResolution
import com.skydoves.cloudy.edsl.mix
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.select
import com.skydoves.cloudy.edsl.sin
import com.skydoves.cloudy.edsl.smoothstep
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.unaryMinus
import com.skydoves.cloudy.edsl.unroll
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.edsl.y
import kotlin.math.sqrt

/** How often a texture that spreads the backdrop reads it for one pixel. */
private const val TAPS = 8

/** Rows and columns of the points that make up the color of a mosaic cell. */
private const val GRID = 3

/** The size of a mosaic cell in dp, unless the caller sets one. */
internal const val DEFAULT_CELL = 24f

/** [amount] in `0..1`. Comparing with NaN is false, so that counts as `1`: it must not uncover the backdrop. */
private fun limited(amount: Float1): Float1 =
  select(amount lessThan 1f, max(amount, 0f), float1(1f))

/** The turn between two points of a spiral that leaves no direction empty, in radians. */
private const val GOLDEN_ANGLE = 2.3999632f

/**
 * Textures for panels that lie over a photo, a video or any other moving backdrop. Pass one to
 * [Modifier.cloudy][com.skydoves.cloudy.cloudy], and call it to set its parameters. Lengths are in dp.
 * ```kotlin
 * Modifier.cloudy(
 *   sky = sky,
 *   texture = CloudyTextures.Reeded { ribWidth(24.dp) },
 *   tint = Color.Black.copy(alpha = 0.4f),
 *   shape = RoundedCornerShape(24.dp),
 * )
 * ```
 *
 * Each one is a single filter that reads neither the time nor an image, so it draws the backdrop of a
 * [Sky][com.skydoves.cloudy.Sky] on Android 10 and above, iOS, macOS, desktop and the web. [Duotone] also does
 * on Android 6 to 9.
 */
@ExperimentalMirage
public object CloudyTextures {

  /**
   * Reeded glass, also called fluted or ribbed glass: a row of glass ribs that split the backdrop into
   * stripes. See [ReededUniforms] for its parameters.
   */
  public val Reeded: ImageFilterShader<ReededUniforms> =
    MirageShader.imageFilter("reeded", ::ReededUniforms) { content, xy ->
      val radians = angle * 0.017453293f
      val across = float2(cos(radians), sin(radians))
      val along = float2(-across.y, across.x)
      val width = max(ribWidth * mirageDensity, 2f)

      // The position across the rib, from -1 to 1. A rib shows a squeezed copy of what is around it.
      val rib = fract(dot(xy - mirageResolution * 0.5f, across) / width) * 2f - 1f
      val bend = rib * (0.35f + 0.65f * rib * rib) * width * refraction * amount

      // The backdrop ends at the edge of the node, and reads transparent beyond it.
      val first = float2(0.5f, 0.5f)
      val last = mirageResolution - 0.5f
      val spread = softness * mirageDensity * amount
      val jitter by local(speckle(xy))
      var sum by local(half4(0f))
      unroll(TAPS) { i ->
        val t = ((jitter + i.toFloat()) / TAPS.toFloat() * 2f - 1f) * spread
        val side = t * (if (i % 2 == 0) 0.35f else -0.35f)
        sum = sum + content.eval(clamp(xy + across * (bend + side) + along * t, first, last))
      }
      val glass = sum * half(1f / TAPS)

      val strength = shading * amount
      val groove = smoothstep(0.55f, 1f, abs(rib)) * strength
      val shine = (1f - smoothstep(0f, 0.22f, abs(rib + 0.45f))) * strength * 0.45f
      half4(glass.rgb * half(1f - groove) + half3(half(shine)) * glass.a, glass.a)
    }

  /**
   * Frosted glass: a blur that keeps the grain of sand-blasted glass. See [FrostedUniforms] for its
   * parameters.
   *
   * For a smooth blur use [Modifier.cloudy][com.skydoves.cloudy.cloudy] with a `sky`. This one also runs on
   * the GPU of Android 10 and 11, where the smooth blur draws a tint by default.
   */
  public val Frosted: ImageFilterShader<FrostedUniforms> =
    MirageShader.imageFilter("frosted", ::FrostedUniforms) { content, xy ->
      val first = float2(0.5f, 0.5f)
      val last = mirageResolution - 0.5f
      val reach = softness * mirageDensity * limited(amount)

      // Points on a spiral cover the disk evenly. Turning it by another angle at each pixel turns the
      // gaps between the points into grain.
      val turn by local(speckle(xy) * 6.2831853f)
      var sum by local(half4(0f))
      unroll(TAPS) { i ->
        val radius = sqrt((i + 0.5f) / TAPS)
        val angle = turn + i * GOLDEN_ANGLE
        val offset = float2(cos(angle), sin(angle)) * (reach * radius)
        sum = sum + content.eval(clamp(xy + offset, first, last))
      }
      sum * half(1f / TAPS)
    }

  /**
   * **This is not a security feature.** A mosaic only makes the backdrop hard to read, and text under it can
   * be recovered. Do not put anything on the screen that its viewer may not see: show a placeholder instead.
   *
   * A mosaic of flat cells, which tells that there is something behind the panel without showing it. See
   * [MosaicUniforms] for its parameters.
   *
   * Use it with [Modifier.cloudy][com.skydoves.cloudy.cloudy] and an opaque `fallback`, which is the default.
   * That keeps the backdrop covered in every frame, as long as `amount` stays at `1`. On Android 10 to 12L a
   * change of `amount` shows a little late, so after a rise to `1` the backdrop still shows for a moment. A
   * [mirage][com.skydoves.cloudy.mirage] of your own does not cover it: the backdrop shows where the sky is
   * transparent, and until the first result is ready.
   *
   * The backdrop is blurred before the cells are drawn, which keeps their colors steady while it scrolls. On an
   * Android 14 emulator that takes about half as much GPU time again. It costs nothing while the backdrop
   * stands still.
   */
  public val Mosaic: ImageFilterShader<MosaicUniforms> =
    MirageShader.imageFilter("mosaic", ::MosaicUniforms, MosaicUniforms::blur) { content, xy ->
      // Values that make no sense must not uncover the backdrop. Comparing with NaN is false.
      val strength = limited(amount)
      val cell = select(cellSize greaterThan 0f, cellSize, float1(DEFAULT_CELL)) * mirageDensity
      val size = clamp(cell, 2f, max(mirageResolution.x, mirageResolution.y))
      val first = float2(0.5f, 0.5f)
      val last = mirageResolution - 0.5f
      val corner = floor(xy / size) * size

      // The mean of the cell: a grid of points, each of which stands for a blurred area. Without the blur
      // the points hit and miss the strokes of a text, and the cells flicker while it scrolls.
      var sum by local(half4(0f))
      unroll(GRID * GRID) { i ->
        val inCell = float2((i % GRID + 0.5f) / GRID, (i / GRID + 0.5f) / GRID)
        sum = sum + content.eval(clamp(corner + inCell * size, first, last))
      }
      mix(content.eval(xy), sum * half(1f / (GRID * GRID)), strength)
    }

  /**
   * Two colors in place of all others: dark parts take the [shadow][DuotoneUniforms.shadow] color and bright
   * parts the [highlight][DuotoneUniforms.highlight] color, so any photo fits the colors of a brand.
   *
   * It also draws on Android 6 to 9, through a color matrix.
   */
  public val Duotone: ColorFilterShader<DuotoneUniforms> =
    MirageShader.colorFilter(
      name = "duotone",
      uniformsFactory = ::DuotoneUniforms,
      colorMatrix = { duotoneMatrix(shadow.value, highlight.value, amount.value) },
    ) { src ->
      // The colors of src are multiplied by its alpha, so the shadow has to be too.
      val tone = shadow.rgb * src.a + (highlight.rgb - shadow.rgb) * luma(src.rgb)
      half4(mix(src.rgb, tone, limited(amount)), src.a)
    }
}
