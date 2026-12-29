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
package landscape

import androidx.compose.ui.geometry.Offset
import com.skydoves.cloudy.ShaderScope
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Float3
import com.skydoves.cloudy.edsl.Half3
import stage.grainOffset
import stage.phase
import kotlin.math.PI

/** What a landscape can follow. */
interface Scene {
  /** Position in the picture, from 0 to 1 on both axes. */
  val finger: Offset

  /** The time of the picture. The page stops it for a reader who wants less motion, and in a list. */
  val seconds: Float
}

/**
 * Smooth noise from 0 to 1, for every landscape. It repeats after 289 units. The permutation is from Gustavson and
 * McEwan, "Efficient computational noise in GLSL".
 */
fun ShaderScope.noise(p: Float2): Float1 {
  val cell = floor(p)
  val f = p - cell
  val u = f * f * (3f - f * 2f)
  val top = mix(hash(cell), hash(cell + float2(1f, 0f)), u.x)
  val bottom = mix(hash(cell + float2(0f, 1f)), hash(cell + float2(1f, 1f)), u.x)
  return mix(top, bottom, u.y)
}

/** A color of the picture, from 0 to 1 for each part. */
fun ShaderScope.rgb(r: Float, g: Float, b: Float): Half3 = half3(half(r), half(g), half(b))

fun ShaderScope.mix(a: Half3, b: Half3, t: Float1): Half3 = mix(a, b, half(t))

/** A random number from 0 to 1 for each whole [cell]. */
fun ShaderScope.hash(cell: Float2): Float1 {
  val c = mod(cell, 289f)
  val n = mod((c.x * 34f + 1f) * c.x, 289f) + c.y
  return mod((n * 34f + 1f) * n, 289f) / 289f
}

/** [noise] in `x`, and in `y` and `z` how fast it grows to the right and down. Light needs that slope. */
fun ShaderScope.bumps(p: Float2): Float3 {
  val cell = floor(p)
  val f = p - cell
  val u = f * f * (3f - f * 2f)
  val grow = f * (1f - f) * 6f
  val a = hash(cell)
  val b = hash(cell + float2(1f, 0f))
  val c = hash(cell + float2(0f, 1f))
  val d = hash(cell + float2(1f, 1f))
  val both = a - b - c + d
  return float3(
    a + (b - a) * u.x + (c - a) * u.y + both * u.x * u.y,
    grow.x * (b - a + both * u.y),
    grow.y * (c - a + both * u.x),
  )
}

/**
 * The distance to the nearest of many scattered points, which move with [time]: 0 at a point and largest where three
 * cells meet. See Worley, "A cellular texture basis function".
 */
fun ShaderScope.cells(p: Float2, time: Float1 = float1(0f)): Float1 {
  val cell = floor(p)
  var near = float1(1f)
  for (x in -1..1) {
    for (y in -1..1) {
      val other = cell + float2(x * 1f, y * 1f)
      val place = float2(hash(other), hash(other + 101f)) * 6.2832f + time
      near = min(near, length(p - other - 0.5f - float2(sin(place.x), sin(place.y)) * 0.36f))
    }
  }
  return near
}

/** Threads between round holes, 1 in the middle of a thread. */
fun ShaderScope.web(p: Float2): Float1 = smoothstep(0.15f, 0.8f, cells(p))

/** Amounts of light as a camera shows them. The curve is the fit of Narkowicz, "ACES filmic tone mapping curve". */
fun ShaderScope.film(light: Float3): Float3 {
  val curve = light * (light * 2.51f + 0.03f) / (light * (light * 2.43f + 0.59f) + 0.14f)
  return pow(clamp(curve, 0f, 1f), float3(0.4545f, 0.4545f, 0.4545f))
}

/** [bumps] of a turned ground, with the slope in the directions of the picture. */
fun ShaderScope.turned(p: Float2, c: Float, s: Float): Float3 {
  val b = bumps(float2(p.x * c + p.y * s, p.y * c - p.x * s))
  return float3(b.x, b.y * c - b.z * s, b.y * s + b.z * c)
}

/** Five sizes of [noise], each half as strong as the one before, turned against each other. */
fun ShaderScope.rough(p: Float2): Float1 {
  var sum = float1(0f)
  var at = p
  var part = 0.5f
  repeat(5) {
    sum = sum + noise(at) * part
    at = float2(at.x * 1.6f + at.y * 1.2f, at.y * 1.6f - at.x * 1.2f) + 7.3f
    part *= 0.5f
  }
  return sum * 1.03f
}

internal interface TimedScene : Scene {
  val preciseSeconds: Double
}

internal class SceneSeconds(val scene: Scene) : () -> Float {
  override fun invoke() = scene.seconds
}

internal class Motion(private val scope: ShaderScope, private val seconds: () -> Float) {
  private val timed = (seconds as? SceneSeconds)?.scene as? TimedScene
  val automatic get() = timed != null
  private val now get() = timed?.preciseSeconds ?: seconds().toDouble()

  fun value(block: (Double) -> Float): Float1 = scope.uniform(value = fun(): Float = block(now))
  fun shift(rate: Double, period: Double = 289.0) = value { phase(it, rate, period) }
  fun grain(rate: Int) = value { grainOffset(it, rate) }

  // Only for integer cell coordinates, where the hash is an integer divided by 289.
  fun angle(rate: Double, seed: Float1, multiplier: Double = 1.0): Float1 = with(scope) {
    shift(rate, 2 * PI) + shift(multiplier, 289 * 2 * PI) * seed
  }

  fun roughAt(p: Float2, vx: Double, vy: Double): Float1 = with(scope) {
    var at = p
    var x = vx
    var y = vy
    var sum = float1(0f)
    var weight = 0.5f
    repeat(5) {
      sum = sum + noise(at + float2(shift(x), shift(y))) * weight
      at = float2(at.x * 1.6f + at.y * 1.2f, at.y * 1.6f - at.x * 1.2f) + 7.3f
      val next = 1.6 * x + 1.2 * y
      y = 1.6 * y - 1.2 * x
      x = next
      weight *= 0.5f
    }
    sum * 1.03f
  }
}
