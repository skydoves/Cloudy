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

// title: Far thunderstorm
// by: l2hyunwoo
// about: A storm cloud at the end of a plain. The lightning stays inside it and lights it like a lantern.
// controls: The lightning follows the finger.

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.skydoves.cloudy.MirageClock.Paused
import com.skydoves.cloudy.ShaderScope
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.mirage
import landscape.Motion
import landscape.Scene
import landscape.SceneSeconds
import landscape.bumps
import landscape.cells
import landscape.film
import landscape.hash
import landscape.noise
import landscape.rough

@Composable
fun FarThunderstorm(scene: Scene) =
  Box(Modifier.fillMaxSize().farThunderstorm(SceneSeconds(scene)) { scene.finger })

/** The seconds from one lightning to the next. Each has two flashes, so no place flashes three times in a second. */
private const val PAUSE = 3.4

fun Modifier.farThunderstorm(seconds: () -> Float, finger: () -> Offset) = mirage(Paused) {
  overlay {
    val time = Motion(this, seconds)
    val p = xy / resolution.y
    val wide = resolution.x / resolution.y
    val pixel = 1f / resolution.y
    val horizon = 0.80f
    val middle = wide * 0.54f

    // Evening: the sun is down on the left and still reaches the top of the cloud
    val low = smoothstep(0f, horizon, p.y)
    var color = mix(float3(0.016f, 0.030f, 0.075f), float3(0.125f, 0.125f, 0.19f), low * low)
    val west = exp(-(p.x * p.x) * 1.1f)
    color =
      color + float3(1.05f, 0.42f, 0.16f) * west * smoothstep(0.35f, 0.80f, p.y) * 0.62f +
      float3(0.20f, 0.08f, 0.07f) * smoothstep(0.5f, 0.8f, p.y)
    val veil = time.roughAt(float2(p.x * 1.4f + 3f, p.y * 8f), 0.004, 0.004)
    color =
      color +
      float3(0.24f, 0.13f, 0.12f) * smoothstep(0.5f, 0.85f, veil) * (0.3f + west) *
      (1f - smoothstep(0.3f, 0.75f, p.y))

    // The time since the lightning, and how bright it is: a flash and a weaker second one
    val beat = time.value { (kotlin.math.floor(it / PAUSE) % 289).toFloat() }
    val since = time.shift(1.0, PAUSE) - 0.5f
    val again = 0.30f + hash(float2(beat, 4f)) * 0.12f
    val shine =
      step(0f, since) * exp(-max(since, 0f) * 6.5f) +
        step(again, since) * exp(-max(since - again, 0f) * 5f) * 0.65f
    val spark = float2(
      mix(
        middle,
        uniform(finger).x * wide,
        float1(0.55f),
      ) + (hash(float2(beat, 1f)) - 0.5f) * 0.30f,
      0.40f + hash(float2(beat, 2f)) * 0.17f,
    )

    // The cloud, and how much of it is between this place and the light of the evening
    val here = cloud(time, p, middle)
    val toLight = float2(-0.86f, -0.5f)
    val near = cloud(time, p + toLight * 0.012f, middle)
    val next = cloud(time, p + toLight * 0.045f, middle)
    val thick = smoothstep(-0.02f, 0.16f, here)
    val relief = clamp(0.40f + (here - near) * 1.5f + (here - next) * 0.95f, 0f, 1.3f)
    val height = (1f - smoothstep(0.12f, 0.66f, p.y))
    val evening =
      mix(float3(0.12f, 0.075f, 0.09f), float3(0.95f, 0.43f, 0.25f), height) *
        (0.45f + 0.55f * (1f - smoothstep(middle - 0.5f, middle + 0.5f, p.x)))
    val shade = mix(float3(0.018f, 0.023f, 0.038f), float3(0.060f, 0.068f, 0.115f), height)
    var body =
      shade * (0.65f + relief * 0.6f) +
        evening * relief * relief * 0.62f * (1f - smoothstep(0.45f, 0.68f, p.y))
    // Lightning shines out where the cloud is thin, and leaves the lumps dark
    val far = length((p - spark) * float2(1f, 1.25f))
    val lantern = shine * (exp(-far * far * 60f) * 2.6f + exp(-far * 4.2f) * 0.75f)
    val folds = clamp(1.25f - (here - near) * 3.4f - here * 0.22f, 0.12f, 1.8f)
    body = body + float3(0.62f, 0.66f, 1.0f) * lantern * folds
    color = mix(color, body, thick)
    // The edge of the cloud glows against the sky
    color =
      color +
      evening * smoothstep(0f, 0.05f, here) * (1f - smoothstep(0.05f, 0.2f, here)) * 0.16f *
      height

    // Rain under it, darker than the sky and slanted by the wind
    val under =
      smoothstep(0.60f, 0.67f, p.y) *
        (1f - smoothstep(0.10f, 0.44f, abs(p.x - middle + 0.02f + (p.y - 0.65f) * 0.35f)))
    val threads =
      0.62f + 0.38f * noise(float2((p.x + p.y * 0.3f) * 34f, p.y * 1.4f - time.shift(0.035))) +
        0.2f * (noise(float2((p.x + p.y * 0.3f) * 110f, p.y * 2.6f - time.shift(0.06))) - 0.5f)
    color =
      mix(
        color,
        float3(0.058f, 0.068f, 0.098f) +
          float3(0.30f, 0.33f, 0.52f) * shine * exp(-abs(p.x - spark.x) * 5f) * 0.5f,
        under * threads * 0.88f,
      )

    // Every second or third lightning reaches the ground
    val strikes =
      step(0.45f, hash(float2(beat, 8f))) * smoothstep(0.62f, 0.64f, p.y) * step(p.y, horizon)
    val way = p.x - spark.x - bolt(p.y, beat)
    val branch =
      p.x - spark.x - bolt(min(p.y, 0.70f), beat) - (p.y - 0.70f) * 0.55f -
        bolt(p.y * 1.7f, beat + 31f) * 0.6f
    val line = exp(-abs(way) * 900f) * 9f + exp(-abs(way) * 90f) * 0.55f +
      (exp(-abs(branch) * 1100f) * 2.6f) * step(0.70f, p.y) * (1f - smoothstep(0.72f, 0.785f, p.y))
    color = color + float3(0.72f, 0.76f, 1.1f) * line * strikes * min(shine * 1.4f, 1f)

    // The plain: a line of trees, a farm, and grass that the wind combs
    val copse =
      0.0035f +
        noise(
          float2(p.x * 21f, 3f),
        ) * 0.010f * smoothstep(0.45f, 0.7f, noise(float2(p.x * 3f, 7f))) +
        noise(float2(p.x * 90f, 5f)) * 0.0025f
    val depth = 0.05f / max(p.y - horizon + 0.012f, 0.004f)
    val spot = float2((p.x - wide * 0.5f) * depth * 6f, depth * 6f)
    val gust = time.roughAt(spot * float2(0.35f, 0.5f), -0.5, 0.1)
    val blades =
      mix(
        float3(0.5f, 0f, 0f),
        bumps(float2(spot.x * 14f, spot.y * 5f + gust * 2f)),
        smoothstep(horizon + 0.02f, horizon + 0.11f, p.y),
      )
    val tuft =
      bumps(float2(spot.x * 38f + gust * 1.5f, spot.y * 13f)) * 0.6f +
        bumps(float2(p.x * 230f, p.y * 90f + gust * 4f)) * 0.4f
    val close = smoothstep(horizon, 1f, p.y)
    val grass =
      mix(
        float3(0.021f, 0.025f, 0.017f),
        float3(0.050f, 0.046f, 0.026f),
        smoothstep(0.3f, 0.7f, gust),
      ) *
        (0.6f + blades.x * 0.5f + (tuft.x - 0.4f) * close * 1.1f)
    val skyLight = float3(0.42f, 0.38f, 0.46f) + float3(1.2f, 0.5f, 0.2f) * west * 0.55f
    var land =
      grass * skyLight * (1.6f - close * 0.7f) +
        grass * float3(0.9f, 1.0f, 1.6f) * shine * 1.4f * exp(-abs(p.x - spark.x) * 1.6f)
    // A track that leads to the farm
    val track = abs(p.x - wide * 0.30f - (p.y - horizon) * 0.95f - sin(p.y * 21f) * 0.012f * close)
    val rut = (
      1f -
        smoothstep(
          0.003f,
          0.010f,
          abs(track - (p.y - horizon) * 0.135f) / (0.25f + (p.y - horizon) * 6f),
        )
      )
    land =
      mix(
        land,
        float3(0.085f, 0.075f, 0.066f) * skyLight * (0.7f + tuft.x * 0.4f),
        rut * 0.30f * (0.4f + 0.6f * smoothstep(0.35f, 0.6f, noise(p * float2(30f, 46f)))),
      )
    color = mix(color, land, smoothstep(-pixel, pixel, p.y - horizon))
    color =
      mix(
        color,
        float3(0.012f, 0.014f, 0.017f),
        smoothstep(-pixel, pixel, p.y - horizon + copse) * step(p.y, horizon + pixel),
      )
    val farm = p - float2(wide * 0.30f, horizon - 0.006f)
    val house = max(
      abs(farm.x) - 0.013f,
      max(
        -farm.y - 0.008f + abs(farm.x) * 0.55f,
        farm.y - 0.007f,
      ),
    )
    color = mix(color, float3(0.013f, 0.013f, 0.015f), (1f - smoothstep(0f, pixel, house)))
    val lamp = farm - float2(0.004f, 0f)
    color =
      color +
      float3(1f, 0.55f, 0.2f) *
      (
        (1f - smoothstep(0.0010f, 0.0022f, max(abs(lamp.x), abs(lamp.y)))) * 1.8f +
          exp(-length(lamp) * 170f) * 0.35f
        )

    val corner = length(p - float2(wide * 0.5f, 0.5f))
    val grain = (hash(floor(xy) + time.grain(15)) - 0.5f) * 0.018f
    half4(half3(film(color * (1.35f - corner * corner * 0.55f)) + grain), 1f)
  }
}

/** How deep a place is in the cloud, below 0 outside: a tower on a flat base, with an anvil of ice on top. */
private fun ShaderScope.cloud(time: Motion, p: Float2, middle: Float1): Float1 {
  fun rise(scale: Double) = float2(0f, time.shift(0.006 * scale))
  val anvil = (1f - smoothstep(0.13f, 0.30f, p.y))
  val waist =
    0.52f - 0.23f * (1f - smoothstep(0.36f, 0.66f, p.y)) +
      (noise(float2(p.y * 6f, clamp((p.x - middle) * 9f, -1f, 1f) * 1.5f + 5f)) - 0.5f) * 0.14f +
      0.45f * anvil * anvil
  val across = waist - abs(p.x - middle - anvil * 0.10f + (0.4f - p.y) * 0.10f)
  // The base is wide, dark and flat
  val inside = min(
    min(across * 2.6f, (p.y - 0.095f) * 7f),
    (
      0.668f - p.y + (noise(float2(p.x * 5f, 2f)) - 0.5f) * 0.012f +
        (noise(float2(p.x * 23f, 4f)) - 0.5f) * 0.006f
      ) *
      16f,
  )
  val q = p
  // Bubbles of three sizes, bent so that they do not look like balls, and torn at the edge
  val bend =
    float2(noise(q * 8f + rise(8.0)), noise(q * 8f + rise(8.0) + 30f)) * 0.050f +
      float2(noise(q * 26f + rise(26.0) + 7f), noise(q * 26f + rise(26.0) + 60f)) * 0.012f
  val r = q + bend
  val puffs =
    (1f - cells(r * 4.6f + rise(4.6) + 3f)) * 0.40f +
      (1f - cells(r * 10.5f + rise(10.5) + 9f)) * 0.29f +
      (1f - cells(r * 23f + rise(23.0))) * 0.17f +
      time.roughAt(r * 33f, 0.0, 0.198) * 0.22f
  val ice = time.roughAt(float2(p.x * 4f, p.y * 24f + p.x * 1.5f), -0.012, 0.0)
  val calm =
    0.45f +
      0.55f *
      max(
        (1f - smoothstep(0.54f, 0.66f, p.y)),
        smoothstep(0.30f, 0.46f, abs(p.x - middle)) * 0.45f,
      )
  return min(inside, 0.75f) +
    mix(max((puffs - 0.61f) * 1.15f * calm, -0.13f), (ice - 0.55f) * 0.8f, anvil * 0.85f)
}

/** How far a bolt is from its start at the height [y]. */
private fun ShaderScope.bolt(y: Float1, seed: Float1): Float1 =
  (noise(float2(y * 17f, seed * 3f)) - 0.5f) * 0.10f +
    (noise(float2(y * 58f, seed * 5f)) - 0.5f) * 0.030f +
    (noise(float2(y * 190f, seed * 7f)) - 0.5f) * 0.007f
