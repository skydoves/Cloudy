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

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.ImageFilterShader
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.abs
import com.skydoves.cloudy.edsl.clamp
import com.skydoves.cloudy.edsl.cos
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.dot
import com.skydoves.cloudy.edsl.float2
import com.skydoves.cloudy.edsl.fract
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.half3
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.local
import com.skydoves.cloudy.edsl.max
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mirageDensity
import com.skydoves.cloudy.edsl.mirageResolution
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.sin
import com.skydoves.cloudy.edsl.smoothstep
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.unaryMinus
import com.skydoves.cloudy.edsl.unroll
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.edsl.y

/** How often a material that spreads the backdrop reads it for one pixel. */
private const val TAPS = 8

/**
 * Materials for panels that lie over a photo, a video or any other moving backdrop.
 *
 * Each one is a single filter without time or textures, so it draws the backdrop of a
 * [Sky][com.skydoves.cloudy.Sky] on Android 10 and above, iOS, macOS, desktop and the web. Lengths are in dp.
 * ```kotlin
 * Modifier
 *   .clip(RoundedCornerShape(24.dp))
 *   .mirage(sky = sky) { filter(CloudyShaders.Reeded) { ribWidth(24.dp) } }
 * ```
 */
@ExperimentalMirage
public object CloudyShaders {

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
}
