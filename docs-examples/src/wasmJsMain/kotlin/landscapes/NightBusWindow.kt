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

// title: Night bus window
// by: l2hyunwoo
// about: The city passes behind a cold window. It is sharp only in the drops, upside down.
// controls: The finger wipes the window.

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
import landscape.film
import landscape.hash
import landscape.noise
import landscape.rough
import landscape.turned

@Composable
fun NightBusWindow(scene: Scene) =
  Box(Modifier.fillMaxSize().nightBusWindow(SceneSeconds(scene)) { scene.finger })

fun Modifier.nightBusWindow(seconds: () -> Float, finger: () -> Offset) = mirage(Paused) {
  overlay {
    val time = Motion(this, seconds)
    val p = xy / resolution.y
    val wide = resolution.x / resolution.y
    val pixel = 1f / resolution.y

    // Somebody has wiped the window with a sleeve, and the finger wipes it again
    val sweep = 0.46f + 0.10f * sin(p.x * 3.1f + 0.4f)
    val streak =
      noise(float2(p.x * 3f, (p.y - sweep) * 52f)) * 0.55f +
        noise(float2(p.x * 7f, (p.y - sweep) * 130f)) * 0.3f
    val band = (
      1f -
        smoothstep(
          0.150f,
          0.215f,
          abs(p.y - sweep) + (streak - 0.45f) * 0.05f +
            smoothstep(0.36f, 0.60f, abs(p.x - wide * 0.52f)) *
            smoothstep(0.36f, 0.60f, abs(p.x - wide * 0.52f)) *
            0.22f,
        )
      )
    val touch = length(p - uniform(finger) * float2(wide, 1f))
    val dab = (1f - smoothstep(0.050f, 0.075f, touch + (streak - 0.4f) * 0.012f))
    val wiped = max(band * (0.80f + streak * 0.25f), dab)
    val breath = rough(p * 2.3f + 9f)
    val mist = clamp((0.78f + breath * 0.35f) * (1f - wiped * 0.96f), 0f, 1f)

    // Drops: large ones run back along the window, small ones stay. Every row and column of the grid behind them is
    // shifted and stretched, so that no lines show
    var bend = float2(0f, 0f)
    var drop = float1(0f)
    var gleam = float1(0f)
    var rimShade = float1(0f)
    var trail = float1(0f)
    // How large the drop at this place is
    var bulky = float1(0f)
    val bent = p + float2(noise(p * 7f), noise(p * 7f + 50f)) * 0.07f
    // From small to large: a large drop has swallowed the small ones under it
    for (i in 4 downTo 0) {
      val size = listOf(0.170f, 0.100f, 0.056f, 0.033f, 0.019f)[i]
      // The wind of the drive slants the way of the running drops
      val slant = if (i < 2) 0.34f else 0.21f + i * 0.13f
      val from = if (i < 2) p else bent
      val turn = if (i < 2) 0f else 0.6f
      val q = float2(from.x + from.y * slant, from.y - from.x * turn) / size + i * 23f
      val lane = floor(q.x)
      val pace = hash(float2(lane + 5f, i * 9f + 1f))
      val index = floor(pace * 289f + 0.5f)
      val whole = time.value { (kotlin.math.floor(it * 0.30 / 289) % 289).toFloat() }
      val stop = time.shift(0.05) + mod(whole * index, 289f) + pace * time.shift(0.30)
      val run = if (i <
        2
      ) {
        stop + sin(time.angle(0.25, pace, 1.5)) * 0.12f + pace * 7f
      } else {
        pace * 7f
      }
      val r = float2(q.x, q.y - run)
      val cell = floor(r)
      val a = hash(cell + 7f)
      val b = hash(cell + 61f)
      val c = hash(cell + 133f)
      val there = step(listOf(0.66f, 0.62f, 0.60f, 0.58f, 0.55f)[i], hash(cell + 211f))
      val large = 0.09f + 0.20f * c * c
      val local =
        r - cell -
          float2(large * 1.35f + a * (1f - large * 2.7f), large * 1.65f + b * (1f - large * 3.3f))
      // A drop is not round: it hangs, and every one has another outline
      val way = atan(local.y, local.x)
      val outline =
        1f + 0.10f * sin(way * 2f + a * 6f) + 0.07f * sin(way * 3f + b * 9f) -
          (if (i < 2) 0.10f else 0f) * sin(way)
      val d = float2(local.x, local.y * (if (i < 2) 0.84f else 0.95f)) / (large * outline)
      val far = length(d)
      val inside =
        (1f - smoothstep(1f - clamp(pixel / size / large * 2.2f, 0.02f, 0.9f), 1f, far)) * there
      bend = mix(bend, d * far * far * size, inside)
      drop = max(drop, inside)
      bulky = mix(bulky, float1(if (i < 2) 1f else 0.5f - i * 0.12f), inside)
      val spark = (
        1f -
          smoothstep(0.10f, 0.26f, length((d - float2(-0.36f, -0.50f)) * float2(1f, 1.5f)))
        )
      gleam = max(gleam * (1f - inside), inside * spark)
      rimShade = max(rimShade * (1f - inside), inside * smoothstep(0.55f, 1f, far))
      if (i < 2) {
        // The way that it came is clear of mist
        val behind =
          (
            1f -
              smoothstep(large * 0.45f, large * 0.8f, abs(local.x + sin(q.y * 7f + a * 9f) * 0.02f))
            ) *
            (1f - smoothstep(-0.08f, 0f, local.y)) *
            smoothstep(0f, 0.30f, r.y - cell.y) *
            smoothstep(
              0.15f,
              0.6f,
              noise(float2(q.y * 9f, lane + i * 3f)) + smoothstep(-0.35f, -0.1f, local.y),
            )
        trail = max(trail, behind * there)
      }
    }
    val clear = max(max(1f - mist, trail * 0.9f), drop)

    // Behind the glass everything is out of focus. The mist spreads the light even more
    val behindGlass = city(time, p, 1f)
    val spread = lights(time, p)
    val fine = turned(p * 310f, 0.8f, 0.6f)
    val beads =
      0.86f + 0.20f * fine.x + 0.12f * turned(p * 127f, 0.28f, 0.96f).x + 0.10f * rough(p * 19f)
    val fogged = (behindGlass * 0.11f + spread * 0.50f + float3(0.010f, 0.014f, 0.021f)) * beads
    var color = mix(fogged, behindGlass * 1.05f + spread * 0.06f, clear)

    // In a drop the city is small and upside down
    val seen = p - bend * float2(3.2f, 2.8f)
    // The lights in it run together, bright below and dark above
    val upside = float2(seen.x, 1.02f - seen.y)
    val small =
      city(time, upside, 1f) * 0.75f * (1f - rimShade) +
        lights(time, float2(seen.x * 1.4f, 0.9f)) *
        (0.30f + 1.1f * smoothstep(-0.02f, 0.03f, bend.y)) *
        (0.45f + 0.55f * bulky)
    val body =
      small * (1f - rimShade * rimShade * 0.88f) +
        float3(0.85f, 0.9f, 1f) * gleam * (0.10f + luminance(spread) * 1.5f) +
        spread * rimShade * 0.10f
    color = mix(color, body, drop)

    // The inside of the bus shows faintly in the glass
    val rail =
      (1f - smoothstep(0.004f, 0.012f, abs(p.y - 0.135f - p.x * 0.035f))) *
        smoothstep(0.1f, 0.35f, p.x)
    color =
      color +
      float3(0.42f, 0.50f, 0.52f) *
      (
        rail * 0.035f +
          (
            1f -
              smoothstep(0.0f, 0.32f, length((p - float2(wide * 0.86f, 0.30f)) * float2(1f, 0.55f)))
            ) *
          0.012f
        ) *
      (0.4f + clear)

    // The frame: a rubber seal with a soft edge, lit by the street
    val q = abs(p - float2(wide * 0.5f, 0.485f)) - float2(wide * 0.5f - 0.045f, 0.440f) + 0.075f
    val frame = length(max(q, 0f)) + min(max(q.x, q.y), 0f) - 0.075f
    val seal = smoothstep(-pixel, pixel, frame)
    val bulge = 1f - abs(clamp(frame / 0.026f, 0f, 1f) * 2f - 1f)
    val skin = 0.75f + 0.5f * noise(p * 260f)
    val rubber = float3(0.0045f, 0.0050f, 0.0062f) * skin + spread * bulge * bulge * 0.055f
    val panel =
      float3(0.020f, 0.022f, 0.026f) * (0.8f + 0.4f * noise(p * 420f)) +
        spread * 0.030f * (1f - smoothstep(0.02f, 0.10f, frame))
    color = color * (1f - 0.55f * smoothstep(-0.055f, 0f, frame))
    color = mix(color, mix(rubber, panel, smoothstep(0.026f, 0.029f, frame)), seal)

    val corner = length(p - float2(wide * 0.5f, 0.5f))
    val grain = (hash(floor(xy) + time.grain(15)) - 0.5f) * 0.024f
    half4(half3(film(color * (1.5f - corner * corner * 0.5f)) + grain), 1f)
  }
}

private fun ShaderScope.luminance(color: Float3): Float1 = dot(color, float3(0.21f, 0.72f, 0.07f))

/** A lamp of the city: sodium light, white, red, green, or the pink and blue of a sign. */
private fun ShaderScope.hue(seed: Float1): Float3 {
  val street = mix(float3(1f, 0.50f, 0.17f), float3(1f, 0.80f, 0.55f), step(0.42f, seed))
  val traffic = mix(float3(1f, 0.055f, 0.035f), float3(0.10f, 0.90f, 0.55f), step(0.87f, seed))
  val sign = mix(float3(1f, 0.16f, 0.34f), float3(0.14f, 0.50f, 0.95f), step(0.96f, seed))
  return mix(mix(street, traffic, step(0.76f, seed)), sign, step(0.955f, seed))
}

/** The city as it passes. With [blur] at 1 every light is a wide disk, as in a camera that looks at the glass. */
private fun ShaderScope.city(time: Motion, p: Float2, blur: Float): Float3 {
  val sky =
    mix(
      float3(0.010f, 0.013f, 0.030f),
      float3(0.050f, 0.034f, 0.034f),
      smoothstep(0.05f, 0.60f, p.y),
    )
  // Houses, darker than the sky, and the wet street with the light of the lamps on it
  val block = noise(float2(p.x * 2.3f + time.shift(0.05), 2f)) * 0.26f + 0.12f
  var color =
    mix(sky, float3(0.010f, 0.010f, 0.016f), smoothstep(-0.05f, 0.05f, p.y - block) * 0.7f)
  color =
    color +
    float3(0.085f, 0.048f, 0.022f) * smoothstep(0.55f, 0.95f, p.y) *
    (0.4f + noise(float2(p.x * 5f + time.shift(0.5), p.y * 1.5f)))
  for (i in 0..3) {
    val scale = listOf(13f, 7.4f, 4.6f, 3.1f)[i]
    val speed = listOf(0.045f, 0.085f, 0.15f, 0.27f)[i]
    val q = p * scale + float2(time.shift(speed.toDouble() * scale), 0f) + i * 31f
    val cell = floor(q)
    val a = hash(cell + 13f)
    val b = hash(cell + 47f)
    val radius = (0.11f + 0.22f * blur) * (0.45f + 0.65f * a)
    val off = q - cell - 0.5f - (float2(a, b) - 0.5f) * (1f - 2f * radius)
    val far = length(off) / radius
    // A disk of the lens is flat and a little brighter at its edge
    val disk =
      (1f - smoothstep(1f - 0.34f * blur - 0.12f, 1f, far)) *
        (0.80f + 0.34f * smoothstep(0.55f, 0.95f, far) * blur)
    // Lamps hang in the upper part, cars are below
    val where = smoothstep(0.06f, 0.24f, p.y) * (1f - smoothstep(0.80f, 0.98f, p.y))
    val there = step(0.40f + i * 0.06f, hash(cell + 91f)) * where
    val power = hash(cell + 77f)
    val strength = (0.10f + 1.5f * power * power * power) * (1.05f - i * 0.16f) * (1.9f - blur)
    color = color + hue(hash(cell + 5f)) * disk * there * strength
  }
  return color
}

/** The light of the whole city around a place, for what is too soft to show single lamps. */
private fun ShaderScope.lights(time: Motion, p: Float2): Float3 {
  val q = p * 2.4f
  val warm = noise(q + 3f + float2(time.shift(0.24), 0f))
  val cold = noise(q * 0.9f + 40f + float2(time.shift(0.216), 0f))
  val red = noise(q * 1.2f + 80f + float2(time.shift(0.288), 0f))
  return (
    float3(0.52f, 0.25f, 0.085f) * warm * warm + float3(0.035f, 0.085f, 0.16f) * cold * cold +
      float3(0.24f, 0.030f, 0.030f) * red * red * red
    ) *
    smoothstep(-0.15f, 0.35f, p.y) * (1f - 0.35f * smoothstep(0.7f, 1f, p.y))
}
