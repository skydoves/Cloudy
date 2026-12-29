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

// title: Snow under a lamp
// by: l2hyunwoo
// about: One light in a dark street. A flake is bright only while it falls through the light.
// controls: The finger is the wind.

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
fun SnowUnderALamp(scene: Scene) =
  Box(Modifier.fillMaxSize().snowUnderALamp(SceneSeconds(scene)) { scene.finger })

/** The lamp stands at this place of the street, in meters: right, up and ahead of the camera. */
private val LAMP = Triple(1.25f, 3.75f, 8.6f)

/**
 * A street in three dimensions. Each pixel follows a ray until it hits something, in steps as long as the distance to
 * the nearest thing: Hart, "Sphere tracing".
 */
fun Modifier.snowUnderALamp(seconds: () -> Float, wind: () -> Offset) = mirage(Paused) {
  overlay {
    val time = Motion(this, seconds)
    val p = xy / resolution.y
    val wide = resolution.x / resolution.y
    val blow = (uniform(wind).x - 0.5f) * 0.8f
    val lamp = float3(LAMP.first, LAMP.second, LAMP.third)
    val lampColor = float3(1f, 0.64f, 0.33f)
    val eye = float3(0f, 1.62f, 0f)
    // The camera looks along the street, a little to the right
    val flat = float3((p.x - wide * 0.5f) * 0.92f, (0.585f - p.y) * 0.92f, 1f)
    val ray = normalize(
      float3(
        flat.x * 0.94f + flat.z * 0.34f,
        flat.y,
        flat.z * 0.94f - flat.x * 0.34f,
      ),
    )

    var far by local(float1(1.5f))
    loop(float1(100f), 100) {
      If(far lessThan 60f) { far = far + street(eye + ray * far) * 0.82f }
    }
    val hit = eye + ray * far
    // A ray that slips between two houses can run out of steps in the air
    val solid =
      (1f - smoothstep(52f, 60f, far)) *
        (1f - smoothstep(0.08f + far * 0.003f, 0.16f + far * 0.006f, street(hit)))

    // Which way the surface looks
    val e = 0.004f + far * 0.0012f
    val normal = normalize(
      float3(1f, -1f, -1f) * street(hit + float3(1f, -1f, -1f) * e) +
        float3(-1f, -1f, 1f) * street(hit + float3(-1f, -1f, 1f) * e) +
        float3(-1f, 1f, -1f) * street(hit + float3(-1f, 1f, -1f) * e) +
        float3(1f, 1f, 1f) * street(hit + float3(1f, 1f, 1f) * e),
    )

    // Light of the lamp, and what stands in its way
    val toLamp = lamp - hit
    val gap = length(toLamp)
    val aim = toLamp / gap
    var free by local(float1(1f))
    var on by local(float1(0.12f))
    loop(float1(16f), 16) {
      If(on lessThan (gap - 0.5f)) {
        val room = things(hit + normal * 0.03f + aim * on)
        free = min(free, 9f * room / on)
        on = on + clamp(room, 0.10f, 1.4f)
      }
    }
    // The foot of the lantern keeps its light from the snow right below it
    val besidePost = length(float2(hit.x - LAMP.first, hit.z - LAMP.third))
    val seen =
      clamp(free, 0f, 1f) * (0.35f + 0.65f * smoothstep(0.10f, 0.75f, besidePost + hit.y * 0.5f))
    val falls = 19f / (gap * gap + 2.5f)
    // The open sky lights what looks up, less in corners
    val open = clamp(street(hit + normal * 0.45f) / 0.45f, 0f, 1f) * 0.6f + 0.4f
    val sky = float3(0.030f, 0.046f, 0.098f) * (0.55f + 0.45f * normal.y) * open

    val near = houseOf(hit)
    val local = hit - float3(near.x, 0f, near.y)
    val seed = near.z
    val inWall =
      step(things(hit), ground(hit)) * step(local.y, gable(local.x, seed) + 0.02f) *
        step(abs(local.x), 2.63f)

    // Snow: soft light goes a little around its edges, and grains sparkle
    val powder = bumps(float2(hit.x, hit.z) * 24f) + bumps(float2(hit.x, hit.z) * 71f) * 0.6f
    val rough1 =
      normalize(normal - float3(powder.y, 0f, powder.z) * 0.055f * (1f - smoothstep(6f, 26f, far)))
    val snowFacing = clamp((dot(rough1, aim) + 0.22f) / 1.22f, 0f, 1f)
    val glint =
      step(0.9975f, hash(floor(xy * 0.5f) + 3f)) * smoothstep(0.35f, 0.9f, snowFacing) *
        (1f - smoothstep(5f, 17f, far)) *
        seen
    val snow =
      float3(0.86f, 0.90f, 0.97f) *
        (lampColor * falls * snowFacing * (0.10f + 0.90f * seen) + sky * 1.5f) +
        lampColor * glint * falls * 0.9f

    // Walls of boards, with dirt, and snow that the wind has left on them
    val front = step(abs(local.z) - 3.4f, abs(local.x) - 2.55f)
    val along = mix(local.x, local.z, front)
    val row = hit.y * 5.4f
    val board = fract(row)
    val veins = rough(float2(along * 1.3f + floor(row) * 5.7f, row * 5f))
    val paint =
      mix(
        mix(float3(0.22f, 0.060f, 0.040f), float3(0.17f, 0.20f, 0.22f), step(0.35f, seed)),
        float3(0.30f, 0.23f, 0.13f),
        step(0.7f, seed),
      )
    val worn =
      paint * (0.45f + veins * 0.95f) * (1f - 0.55f * smoothstep(0.90f, 1f, board)) *
        (0.80f + 0.20f * board)
    val dusted = mix(
      worn,
      float3(0.60f, 0.64f, 0.70f),
      smoothstep(0.62f, 0.86f, rough(float2(along * 1.9f, hit.y * 2.6f) + seed * 9f)) *
        (1f - smoothstep(0.4f, 2.2f, hit.y)) *
        0.75f,
    )
    val wallFacing = max(dot(normal, aim), 0f) * (0.90f + 0.10f * board)
    var wall = dusted * (lampColor * falls * wallFacing * seen + sky * 1.2f)

    // Windows in the wall to the street, some of them lit
    val floorAt = step(2.35f, hit.y)
    val pane = float2(
      mix((abs(local.x) - 1.25f) / 0.44f, local.x / 0.40f, floorAt),
      (hit.y - 1.42f - floorAt * 1.72f) / 0.58f,
    )
    val edge = max(abs(pane.x), abs(pane.y))
    val street1 = (1f - front) * step(local.z, 0f)
    val lit = step(
      0.40f,
      hash(
        float2(
          seed * 91f + floorAt * 7f,
          step(0f, local.x) * (1f - floorAt) + 2f,
        ),
      ),
    )
    val glass = (1f - smoothstep(0.97f, 1.0f, edge)) * street1
    val frame = (1f - smoothstep(1.21f, 1.24f, edge)) * street1
    val bars = max(
      (1f - smoothstep(0.06f, 0.085f, abs(pane.x))),
      (
        1f -
          smoothstep(0.048f, 0.07f, abs(pane.y - 0.12f))
        ),
    )
    // The room behind the glass: a warm wall with a lamp, seen between curtains, with frost in the corners
    val inside = pane - float2(ray.x, ray.y) * 0.5f
    val room =
      float3(1.0f, 0.58f, 0.25f) *
        (
          0.18f + 1.5f * exp(
            -dot(inside - float2(0.3f, 0.45f), inside - float2(0.3f, 0.45f)) * 0.9f,
          )
          )
    val folds = 0.55f + 0.45f * noise(float2(pane.x * 11f, pane.y * 0.7f + seed * 5f))
    val curtain = smoothstep(0.34f, 0.60f, abs(pane.x) + pane.y * 0.08f)
    val frost = smoothstep(
      0.62f,
      1.25f,
      edge * edge * 0.75f + abs(pane.x * pane.y) * 0.5f + rough(pane * 4f + seed) * 0.35f,
    )
    val view = mix(room, float3(0.80f, 0.42f, 0.20f) * folds * 0.85f, curtain * 0.9f)
    val sheen = float3(0.012f, 0.016f, 0.028f) + lampColor * 0.02f * noise(pane * 1.5f + seed * 7f)
    val window =
      mix(sheen, view * 0.95f, lit) * (1f - frost * 0.35f) +
        float3(0.10f, 0.11f, 0.13f) * frost * (lit * 0.6f + 0.12f)
    val timber = float3(0.42f, 0.38f, 0.32f) * (lampColor * falls * wallFacing * seen + sky * 1.3f)
    wall = mix(wall, timber, frame)
    wall = mix(wall, window, glass * (1f - bars * 0.9f))

    var color = mix(snow, wall, inWall)
    // The front edge of the planks shows under the snow
    val board1 =
      step(local.y - gable(local.x, seed), 0.10f) * step(gable(local.x, seed) - 0.02f, local.y) *
        step(2.0f, hit.y) *
        step(things(hit), ground(hit)) *
        (1f - step(0.55f, normal.y))
    color =
      mix(
        color,
        float3(0.13f, 0.095f, 0.065f) *
          (lampColor * falls * max(dot(normal, aim), 0f) * seen + sky * 1.3f),
        board1,
      )
    // Chimneys of brick, with snow only on top
    val brick =
      step(abs(local.x - 1.2f), 0.32f) * step(abs(local.z + 0.6f), 0.32f) *
        step(gable(local.x, seed) + 0.30f, local.y) *
        step(local.y, gable(float1(1.2f), seed) + 1.70f)
    val layer = hit.y * 8f
    val stone = (hit.x + hit.z) * 4.5f + 0.5f * mod(floor(layer), 2f)
    val joint = min(smoothstep(0.04f, 0.16f, fract(layer)), smoothstep(0.02f, 0.09f, fract(stone)))
    val clay = mix(
      float3(0.075f, 0.065f, 0.058f),
      float3(0.21f, 0.075f, 0.048f) *
        (0.55f + 0.9f * hash(float2(floor(stone) + 60f, floor(layer)))),
      joint,
    )
    color =
      mix(color, clay * (lampColor * falls * max(dot(normal, aim), 0f) * seen + sky * 1.4f), brick)
    val leaves =
      float3(0.020f, 0.024f, 0.022f) +
        float3(0.20f, 0.22f, 0.26f) * smoothstep(0.55f, 0.85f, rough(float2(hit.x, hit.y) * 2.6f))
    color =
      mix(
        color,
        leaves * (lampColor * falls * 0.35f * seen + sky * 1.6f),
        step(22.3f, hit.z) * step(things(hit), ground(hit)),
      )
    // Under the snow of the roof there are planks
    val eaves = (1f - smoothstep(-0.35f, -0.15f, normal.y))
    color =
      mix(
        color,
        float3(0.10f, 0.075f, 0.055f) *
          (lampColor * falls * max(dot(normal, aim), 0f) * seen + sky * 1.2f),
        eaves,
      )
    // Lit windows shine on the snow in front of the houses
    val spill =
      exp(
        -max(3.6f + local.z, 0f) * 0.1f,
      ) * exp(-abs(local.z + 4.6f) * 0.75f) * exp(-hit.y * 1.4f) *
        step(local.z, -3.4f) *
        (1f - smoothstep(1.2f, 3.2f, abs(local.x)))
    color =
      color + float3(0.80f, 0.42f, 0.16f) * snowFacingOf(normal) * spill * 0.11f * (1f - inWall)

    // The post and the lantern
    val post = min(pole(hit), lantern(hit))
    val iron = step(post, 0.02f + far * 0.0008f)
    val gloss = pow(max(dot(reflect(ray, normal), aim), 0f), 18f)
    val metal =
      float3(0.016f, 0.018f, 0.020f) * (lampColor * falls * max(dot(normal, aim), 0f) + sky * 4f) +
        lampColor * gloss * falls * 0.05f
    val capped = smoothstep(0.45f, 0.75f, normal.y)
    color = mix(color, mix(metal, snow, capped), iron)

    // Air: snow far away takes the light and gives the blue of the night
    val night =
      mix(
        float3(0.030f, 0.032f, 0.050f),
        float3(0.0075f, 0.0105f, 0.022f),
        smoothstep(0f, 0.45f, ray.y),
      ) *
        (0.75f + 0.5f * rough(float2(ray.x * 3f, ray.y * 5f)))
    val veil = exp(-max(far - 6f, 0f) * 0.045f)
    color = mix(night, color, veil * solid)

    // What the falling snow scatters of the lamp on the way to the eye, summed along the ray in one step
    val base = eye - lamp
    val middle = dot(ray, base)
    val off = sqrt(max(dot(base, base) - middle * middle, 0.0004f))
    val scatter = (atan((min(far, 60f) + middle) / off) - atan(middle / off)) / off
    val breeze = time.value { t -> (0.08 * (1 - kotlin.math.cos(0.35 * t)) / 0.35).toFloat() }
    val swirl =
      0.72f +
        0.56f *
        if (time.automatic) {
          time.roughAt(float2(p.x * 5f - breeze * 0.1f, p.y * 5f), -0.0464, -0.12)
        } else {
          rough(
            float2(
              p.x * 5f - uniform(seconds) * 0.10f * (0.4f + blow),
              p.y * 5f - uniform(seconds) * 0.12f,
            ),
          )
        }
    color = color + lampColor * scatter * 0.050f * swirl

    // The flame is too bright for the camera and bleeds over its glass
    val seenAt = toScreen(lamp - eye, wide)
    val g = p - seenAt
    val bulb = max(abs(g.x) - 0.0125f - g.y * -0.10f, abs(g.y) - 0.024f)
    val shine = (1f - smoothstep(-0.004f, 0.004f, bulb))
    color =
      mix(
        color,
        float3(7.5f, 5.4f, 3.2f) *
          (1f - 0.75f * (1f - smoothstep(0.0006f, 0.0016f, abs(abs(g.x) - 0.0045f)))),
        shine,
      )
    val d = length(g)
    color = color + lampColor * (exp(-d * 30f) * 0.9f + 0.010f / (d * d * 26f + 0.05f))

    // Flakes. Each one falls a little while the shutter is open, so near ones are streaks
    val way = normalize(float2(blow * 0.55f + 0.05f, 1f))
    for (i in 1..8) {
      val scale = 62f / (i * 1.25f + 0.4f)
      val speed = 0.05f + i * 0.030f
      val rate = speed.toDouble() * scale
      val travel = if (time.automatic) {
        float2(time.shift(rate * 0.0852) + breeze * (0.55f * speed * scale), time.shift(rate))
      } else {
        way * uniform(seconds) * speed * scale
      }
      val drift = p * scale - travel + i * 17f
      // Every column falls from another height, so that no rows show
      val fall = float2(drift.x, drift.y + hash(float2(floor(drift.x) + 9f, i * 5f)) * 19f)
      val cell = floor(fall)
      val seedX = hash(cell + 3f)
      val seedY = hash(cell + 71f)
      val at =
        fall - cell - 0.3f - float2(seedX, seedY) * 0.4f -
          float2(sin(time.angle(0.7, seedX) + seedY * 30f) * 0.08f, 0f)
      val turnedAt = float2(dot(at, float2(way.y, -way.x)), dot(at, way))
      // The fourth row is in focus. The others get larger and thinner the farther they are from it
      val miss = (if (i < 4) 4f - i else (i - 4f) * 0.8f) / 4f
      val body = (0.030f + 0.020f * hash(cell + 19f)) * (1f + (if (i > 4) miss * 1.9f else 0f))
      val shape =
        length(turnedAt / float2(1f, 1.35f + 0.10f * i)) * (0.80f + 0.45f * noise(at * 26f + cell))
      val soft = 0.35f + 0.65f * miss
      val flake =
        (1f - smoothstep(body * (1f - soft), body, shape)) /
          (1f + (if (i > 4) miss * miss * 5f else 0f))
      val there = step(0.40f + i * 0.045f, hash(cell + 200f))
      val near1 = 0.028f + abs(i - 4.2f) * 0.012f
      val beam = 0.013f / (dot(g, g) + near1)
      color =
        color +
        (lampColor * float3(1f, 1.1f, 1.3f) * beam * 2.6f + float3(0.022f, 0.030f, 0.048f)) *
        flake *
        there
    }

    val corner = length((p - float2(wide * 0.5f, 0.5f)) * float2(0.85f, 1f))
    val grain = (hash(floor(xy) + time.grain(24)) - 0.5f) * 0.026f
    half4(half3(film(color * (1.55f - corner * corner * 0.9f)) + grain), 1f)
  }
}

private fun ShaderScope.abs(value: Float) = float1(if (value < 0f) -value else value)

private fun ShaderScope.snowFacingOf(normal: Float3): Float1 =
  clamp(0.35f + normal.y * 0.65f, 0f, 1f)

/** Where a place is on the picture. The way back of the ray of a pixel. */
private fun ShaderScope.toScreen(at: Float3, wide: Float1): Float2 {
  val z = at.z * 0.94f + at.x * 0.34f
  val x = at.x * 0.94f - at.z * 0.34f
  // The camera turns by an angle whose sine and cosine are 0.34 and 0.94
  return float2(x / z / 0.92f + wide * 0.5f, 0.585f - at.y / z / 0.92f)
}

/** The distance to the nearest thing of the street. */
private fun ShaderScope.street(at: Float3): Float1 =
  min(min(ground(at), things(at)), min(pole(at), lantern(at)))

/** The snow on the ground: drifts, the bank that a plow has left, and a trodden path. */
private fun ShaderScope.ground(at: Float3): Float1 {
  val drift =
    noise(float2(at.x, at.z) * 0.55f + 3f) * 0.30f + noise(float2(at.x, at.z) * 1.7f) * 0.09f
  val bank =
    0.55f * smoothstep(10.2f, 11.2f, at.z) * (1f - smoothstep(12.0f, 13.4f, at.z)) *
      (0.6f + 0.8f * noise(float2(at.x * 1.1f, 5f)))
  val way = at.x - 3.1f - sin(at.z * 0.45f) * 0.5f
  val path =
    (1f - smoothstep(0.35f, 0.75f, abs(way))) * (0.09f + 0.11f * noise(float2(at.x, at.z) * 4.6f))
  val x = at.x - LAMP.first
  val z = at.z - LAMP.third
  // Snow has piled up around the foot of the lamp
  val pile = 0.26f * exp(-(x * x + z * z) * 3.2f)
  return at.y - drift - bank - pile + path
}

/** The middle of the nearest house in `x` and `y`, and a number that makes it different from the others in `z`. */
private fun ShaderScope.houseOf(at: Float3): Float3 {
  val number = clamp(floor(at.x / 7.3f + 0.62f), -2f, 5f)
  val seed = hash(float2(number + 7f, 3f))
  return float3((number - 0.12f) * 7.3f, 17.4f + (seed - 0.5f) * 2.6f, seed)
}

/** The height of the roof over a place [x] meters from the middle of a house. */
private fun ShaderScope.gable(x: Float1, seed: Float1): Float1 =
  5.05f + seed * 0.9f - abs(x) * (0.86f + seed * 0.12f)

/** Houses with thick snow on their roofs. */
private fun ShaderScope.things(at: Float3): Float1 {
  val house = houseOf(at)
  val x = at.x - house.x
  val z = abs(at.z - house.y)
  val top = gable(x, house.z)
  val walls = max(
    max(abs(x) - 2.6f, z - 3.4f),
    (at.y - top) * 0.74f + (0.17f - min(abs(x), 0.17f)) * 0.7f,
  )
  // The ridge of the roof is rounded off
  val ridge = (sqrt(x * x + 0.022f) - abs(x)) * (0.86f + house.z * 0.12f)
  // Its planks are thin and straight
  val planks = max(max(abs(x) - 2.98f, z - 3.72f), abs(at.y - top + ridge - 0.05f) * 0.74f - 0.045f)
  // The snow on them is a soft pillow: thin and round at the edges, where some has slid off, and deep in the middle
  val lumps = noise(float2(at.x * 0.85f + house.z * 9f, at.z * 0.65f))
  val edge = min(3.10f - abs(x) + (lumps - 0.5f) * 0.42f, 3.84f - z + (lumps - 0.5f) * 0.30f)
  val depth = (0.27f + lumps * 0.42f) * sqrt(clamp(edge * 1.5f, 0f, 1f))
  val pillow = max(at.y - top - 0.07f - depth + ridge, top - 0.02f - at.y) * 0.62f
  val snow = max(pillow, -edge * 0.7f)
  // A chimney with a flat top, and snow on it
  val stackTop = gable(float1(1.2f), house.z) + 1.72f
  val aside = max(abs(x - 1.2f), abs(at.z - house.y + 0.6f))
  val stack = min(
    max(aside - 0.30f, at.y - stackTop),
    max(aside - 0.25f, abs(at.y - stackTop - 0.03f) - 0.02f) - 0.075f,
  )
  // A dark hedge behind the houses closes the gaps between them
  val hedge =
    max(22.6f - at.z, at.y - 3.1f - sin(at.x * 1.7f) * 0.35f - sin(at.x * 4.3f + 1f) * 0.20f) * 0.7f
  return min(min(min(walls, planks), min(snow, stack)), hedge)
}

private fun ShaderScope.pole(at: Float3): Float1 {
  val x = at.x - LAMP.first
  val z = at.z - LAMP.third
  val round = sqrt(x * x + z * z)
  val thick =
    0.045f + 0.035f * (1f - smoothstep(0.9f, 1.1f, at.y)) +
      0.07f * (1f - smoothstep(0.35f, 0.55f, at.y))
  return max(round - thick, at.y - LAMP.second + 0.30f)
}

/** The housing of the lamp with a hat of snow. */
private fun ShaderScope.lantern(at: Float3): Float1 {
  val x = abs(at.x - LAMP.first)
  val z = abs(at.z - LAMP.third)
  val y = at.y - LAMP.second
  val hat = max(max(x, z) - 0.27f + (y - 0.27f) * 0.75f, abs(y - 0.41f) - 0.15f) * 0.75f
  val foot = max(max(x, z) - 0.13f, abs(y + 0.29f) - 0.04f)
  return min(hat, foot)
}
