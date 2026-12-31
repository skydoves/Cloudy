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
package landscapes

// title: Wheat at sunset
// by: l2hyunwoo
// about: Standing in a field with the sun low behind the ears. The wind goes through it in waves.
// controls: The gallery moves the sun automatically.

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.skydoves.cloudy.MirageClock.Paused
import com.skydoves.cloudy.ShaderScope
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Float3
import com.skydoves.cloudy.mirage
import landscape.Motion
import landscape.Scene
import landscape.SceneSeconds
import landscape.bumps
import landscape.film
import landscape.hash
import landscape.noise
import landscape.rough

@Composable
fun WheatAtSunset(scene: Scene) =
  Box(Modifier.fillMaxSize().wheatAtSunset(SceneSeconds(scene)) { scene.finger })

fun Modifier.wheatAtSunset(seconds: () -> Float, sun: () -> Offset) = mirage(Paused) {
  overlay {
    val time = Motion(this, seconds)
    val nod = earMotion(time)
    val p = xy / resolution.y
    val wide = resolution.x / resolution.y
    val pixel = 1f / resolution.y
    val horizon = 0.45f
    val at = float2(uniform(sun).x * wide, 0.27f + uniform(sun).y * 0.17f)
    val away = length(p - at)
    val glow = exp(-away * 2.6f)
    val warm = float3(1f, 0.50f, 0.17f)

    // The sky near the sun is brighter than the field can be
    var color =
      mix(
        float3(0.10f, 0.15f, 0.28f),
        float3(0.85f, 0.40f, 0.19f),
        smoothstep(-0.15f, horizon, p.y),
      )
    val veil = time.roughAt(float2(p.x * 1.6f, p.y * 11f + p.x * 0.9f), -0.008, 0.0)
    val thin = smoothstep(0.46f, 0.80f, veil) * (1f - smoothstep(0.18f, horizon, p.y))
    color =
      color + mix(float3(0.20f, 0.10f, 0.12f), float3(1.5f, 0.62f, 0.25f), glow) * thin * 0.75f
    color =
      color + warm * float3(1.5f, 1.25f, 0.9f) * glow * 0.85f +
      float3(3.4f, 2.1f, 0.95f) * exp(-away * 12f)
    color =
      color + float3(20f, 14f, 7.5f) * (1f - smoothstep(0.024f, 0.037f, away)) +
      float3(5f, 3.4f, 1.7f) * exp(-away * away * 330f)

    // Hills and a line of trees, almost lost in the light
    val hill = horizon - 0.018f - noise(float2(p.x * 2.1f, 3f)) * 0.050f
    color =
      mix(
        color,
        mix(float3(0.20f, 0.13f, 0.14f), warm * 1.15f, clamp(glow * 1.5f, 0f, 0.88f)),
        smoothstep(-pixel, pixel * 2f, p.y - hill) * 0.85f,
      )
    val trees =
      horizon - 0.006f -
        noise(float2(p.x * 13f, 5f)) * 0.020f *
        smoothstep(0.35f, 0.65f, noise(float2(p.x * 2.7f, 9f))) -
        noise(float2(p.x * 60f, 7f)) * 0.005f
    color =
      mix(
        color,
        mix(float3(0.07f, 0.045f, 0.04f), warm * 0.8f, clamp(glow * 1.25f, 0f, 0.8f)),
        smoothstep(
          -pixel,
          pixel,
          p.y - trees,
        ),
      )

    // The field far away: only its waves and the light on the tips are left
    val depth = 0.055f / max(p.y - horizon + 0.004f, 0.004f)
    val spot = float2((p.x - at.x * 0.3f) * depth * 7f, depth * 7f)
    // So far away the waves are too flat to see
    val gust =
      mix(float1(0.42f), wave(time, spot), smoothstep(horizon + 0.02f, horizon + 0.10f, p.y))
    val tips = bumps(float2(p.x * 260f + gust * 4f, (p.y - horizon) * 120f))
    val rows = noise(float2(p.x * 330f, p.y * 95f + gust * 3f))
    val path = exp(-abs(p.x - at.x) * 2.1f)
    val far =
      float3(0.30f, 0.17f, 0.060f) * (0.12f + gust * 1.0f + tips.x * 0.4f + rows * 0.2f) +
        warm * (0.18f + tips.x * 0.42f) * path * (0.15f + gust * 1.2f)
    // Behind the nearer rows it is dark and no longer in focus
    val hidden = 1f - 0.86f * smoothstep(horizon + 0.05f, horizon + 0.22f, p.y)
    val haze = exp(-(p.y - horizon) * 17f)
    color =
      mix(
        color,
        mix(far * hidden, warm * (0.65f + glow * 0.75f), haze * 0.6f),
        smoothstep(
          -pixel * 2f,
          pixel * 5f,
          p.y - horizon +
            (noise(float2(p.x * 420f, 3f)) + noise(float2(p.x * 950f, 5f)) - 0.9f) * 0.0035f +
            (noise(float2(p.x * 3f, 6f)) - 0.5f) * 0.007f,
        ),
      )

    // Ears in rows, from small and hazy to larger ones. The last rows are so near that the camera does not focus on them
    for (i in 0..10) {
      val near = i / 10f
      val size = 0.026f + 0.075f * near + (if (i > 8) (i - 8) * 0.030f else 0f)
      val line =
        horizon + 0.044f + 0.20f * near + 0.24f * near * near +
          (if (i > 8) (i - 8) * 0.025f else 0f)
      val space = size * (if (i > 8) 0.80f else 0.42f)
      val shift = i * 13.71f
      val blow =
        wave(time, float2(p.x * (2.4f - near * 1.3f) + i * 0.37f, (10 - i) * 0.6f)) * 2f -
          0.75f
      val soft = pixel / size * 1.4f + (if (i > 8) (i - 8) * 0.060f else 0f)
      val light =
        (0.07f + path * 0.50f + glow * 0.75f) * (0.42f + clamp(blow + 0.75f, 0f, 2f) * 0.42f)
      val air = warm * (0.50f + glow * 0.8f)
      val lost = (1f - near) * (1f - near) * 0.62f
      for (half in 0..1) {
        val e =
          ears(
            nod,
            p,
            p.x / space + shift + half * 0.5f,
            line - half * size * 0.2f,
            size,
            space,
            blow,
            shift + half * 51f,
            soft,
          )
        // Light comes through the husks and the hair of the ear, and hardly through the grain
        val straw =
          float3(0.62f, 0.36f, 0.13f) * (0.040f + e.y * 0.17f) +
            warm * e.z * light * float3(1.5f, 1.25f, 0.95f)
        color = mix(color, mix(straw, air, lost) * (if (i > 8) 0.80f else 1f), clamp(e.x, 0f, 1f))
      }
    }
    // Between the near stalks it is dark
    color = color * (1f - smoothstep(0.62f, 1.12f, p.y) * 0.55f)

    // Light spreads in the lens
    color = color + warm * float3(1f, 0.85f, 0.6f) * (glow * 0.12f + exp(-away * 6f) * 0.2f)
    val corner = length(p - float2(wide * 0.5f, 0.5f))
    val grain = (hash(floor(xy) + time.grain(15)) - 0.5f) * 0.014f
    half4(half3(film(color * (0.80f - corner * corner * 0.38f)) + grain), 1f)
  }
}

/** The wind on the field, from 0 to 1. Its waves are wide, run to the right and break up as they go. */
private fun ShaderScope.wave(time: Motion, at: Float2): Float1 {
  val run = float2(at.x * 0.62f - time.shift(0.85, 2890.0), at.y * 0.9f + time.shift(0.12, 2890.0))
  return smoothstep(0.12f, 0.85f, noise(run) * 0.68f + noise(run * 2.7f + 5f) * 0.32f)
}

/**
 * A row of wheat: how much it covers in `x`, how light its grains are in `y`, and how much of the sun comes through in
 * `z`. An ear can lean over its neighbor, so the two nearest ones are drawn.
 */
private fun ShaderScope.ears(
  nod: (Float1) -> Float1,
  p: Float2,
  place: Float1,
  line: Float,
  size: Float,
  space: Float,
  wind: Float1,
  seed: Float,
  soft: Float1,
): Float3 {
  // The whole row bends with the wind, more the higher it is
  val rise = clamp(1f - (p.y - line) / size / 4.5f, 0f, 1.4f)
  val at = place - wind * 0.30f * rise * rise * size / space
  var all = float3(0f, 0f, 0f)
  for (n in 0..1) {
    val cell = floor(at - 0.5f) + n * 1f
    val one = ear(nod, p, (at - cell - 0.5f) * space / size, cell, line, size, seed, soft)
    all = mix(all, one, one.x)
  }
  return all
}

private fun ShaderScope.ear(
  nod: (Float1) -> Float1,
  p: Float2,
  from: Float1,
  cell: Float1,
  line: Float,
  size: Float,
  seed: Float,
  soft: Float1,
): Float3 {
  val a = hash(float2(cell + 3f, seed))
  val b = hash(float2(cell + 41f, seed + 7f))
  val v = (p.y - line) / size + a * 0.8f - 0.2f
  val up = clamp(1f - v / 4.5f, 0f, 1.4f)
  val lean = ((b - 0.5f) * 0.42f + sin(nod(a) + a * 40f) * 0.030f) * up * up
  // The ear nods a little to one side
  val u =
    from - lean - (b - 0.5f) * 0.22f * (1f - smoothstep(-0.1f, 0.9f, v)) -
      (hash(float2(cell + 19f, seed)) - 0.5f) * 0.10f
  val wideAt = smoothstep(-0.02f, 0.22f, v) * (1f - smoothstep(0.70f, 1.04f, v))
  // Grains lie on both sides of the ear like tiles, and their tips stand out a little
  val side = step(0f, u)
  val row = v * 8f + side * 0.5f - abs(u) * 3.2f
  val grain = fract(row)
  val broad =
    (0.076f + 0.020f * smoothstep(0.1f, 0.75f, grain) * (1f - smoothstep(0.85f, 1f, grain))) *
      wideAt
  val body = (1f - smoothstep(-soft, soft, abs(u) - broad)) * step(0.02f, wideAt)
  val across = clamp(abs(u) / max(broad, 0.001f), 0f, 1f)
  val tile = smoothstep(0f, 0.30f, grain) * (1f - smoothstep(0.72f, 1f, grain))
  val round =
    tile * (
      0.45f + 0.75f * smoothstep(
        0f,
        0.45f,
        across,
      ) * (1f - smoothstep(0.6f, 1.05f, across))
      ) *
      (0.7f + 0.6f * hash(float2(floor(row) + cell * 3f, seed + side)))
  val husk =
    smoothstep(0.66f, 1f, across) * (0.35f + 0.65f * tile) +
      (1f - smoothstep(0.0f, 0.25f, grain)) * 0.22f
  // Hair as thin as a pixel, one or two from each grain, that fans out above
  val open = 0.10f + 0.24f * (1f - smoothstep(-0.6f, 1f, v))
  val strand = u / open * 5.5f + a * 5f
  val thread = floor(strand)
  val wave1 = (noise(float2(v * 2.4f + thread, cell)) - 0.5f) * 0.55f
  val thin = 0.055f + soft * 5.5f / open * 0.42f
  val end = -0.55f - 0.65f * hash(float2(thread + 3f, cell + seed))
  val hair =
    (1f - smoothstep(thin * 0.25f, thin, abs(fract(strand + wave1) - 0.5f))) *
      (1f - smoothstep(0.75f, 1f, abs(u) / open)) *
      smoothstep(end - 0.15f, end + 0.5f, v) *
      (1f - smoothstep(0.5f, 0.92f, v))
  val faint = min(0.055f / thin * 1.7f, 1f)
  val crooked =
    u + (noise(float2(v * 1.1f + a * 9f, cell)) - 0.5f) * 0.16f * smoothstep(1f, 2.2f, v)
  val stalk = (1f - smoothstep(-soft, soft + 0.006f, abs(crooked) - 0.019f)) * step(0.90f, v)
  val bend = u - (v - 1.9f) * (b - 0.5f) * 1.3f
  val leaf =
    (
      1f -
        smoothstep(
          -soft,
          soft,
          abs(bend) - 0.034f * smoothstep(1.2f, 1.8f, v) * (1f - smoothstep(2.1f, 3.4f, v)),
        )
      ) *
      step(0.55f, a) *
      step(1.2f, v)
  val cover = max(max(body, stalk * 0.9f), max(hair * faint * 0.95f, leaf * 0.85f))
  val through =
    body * (husk * 0.95f + 0.06f) + hair * (1f - body) * 1.6f + stalk * (1f - body) * 0.50f +
      leaf * 0.42f
  return float3(cover, body * round * 1.35f + stalk * 0.5f + leaf * 0.4f, through)
}

// Rows have fractional hash inputs. Each base-64 digit multiplies whole turns,
// while the remainder retains the original speed between adjacent digits.
private fun ShaderScope.earMotion(time: Motion): (Float1) -> Float1 {
  val base = time.shift(1.7, 2 * kotlin.math.PI)
  val high = time.shift(1.0 / 64, 2 * kotlin.math.PI)
  val middle = time.shift(1.0 / 4096, 2 * kotlin.math.PI)
  val low = time.shift(1.0 / 262144, 2 * kotlin.math.PI)
  val tail = time.value { (it / 262144).toFloat() }
  return { seed ->
    val a = seed * 64f
    val b = fract(a) * 64f
    val c = fract(b) * 64f
    base + high * floor(a) + middle * floor(b) + low * floor(c) + tail * fract(c)
  }
}
