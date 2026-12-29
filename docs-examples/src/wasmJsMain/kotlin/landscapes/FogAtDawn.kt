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

// title: Fog at dawn
// by: l2hyunwoo
// about: Seven ridges, each a little darker than the one behind it. The fog collects between them.
// controls: The sun follows the finger.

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
import com.skydoves.cloudy.edsl.Float4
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
fun FogAtDawn(scene: Scene) =
  Box(Modifier.fillMaxSize().fogAtDawn(SceneSeconds(scene)) { scene.finger })

fun Modifier.fogAtDawn(seconds: () -> Float, sun: () -> Offset) = mirage(Paused) {
  overlay {
    val time = Motion(this, seconds)
    val p = xy / resolution.y
    val wide = resolution.x / resolution.y
    val pixel = 1f / resolution.y
    val at = float2(uniform(sun).x * wide, 0.16f + uniform(sun).y * 0.26f)
    val away = length((p - at) * float2(1f, 1.25f))
    val glow = exp(-away * 3.1f)

    // Air: blue above, warm where the light of the sun comes through more of it
    val high = 1f - p.y
    var color =
      mix(float3(0.95f, 0.50f, 0.30f), float3(0.09f, 0.19f, 0.42f), smoothstep(0.38f, 1.0f, high))
    val veil =
      time.roughAt(float2(p.x * 1.7f + p.y * 2.4f, p.y * 9f), 0.006, 0.0) *
        smoothstep(0.45f, 0.9f, high)
    color =
      color + float3(0.55f, 0.36f, 0.27f) * smoothstep(0.42f, 0.85f, veil) * (0.35f + glow * 2f)
    color =
      color + float3(1.35f, 0.66f, 0.26f) * glow * 1.1f +
      float3(3.2f, 2.0f, 1.0f) * exp(-away * 13f)
    color = color + float3(9f, 6.8f, 4.4f) * (1f - smoothstep(0.014f, 0.029f, length(p - at)))

    val warm = clamp(glow * 1.7f, 0f, 1f)
    val air = mix(float3(0.27f, 0.34f, 0.50f), float3(1.40f, 0.76f, 0.38f), warm)
    val side = clamp((at.x - p.x) * 1.6f, -1f, 1f)

    // The lines of the ridges, from the farthest to the nearest
    val lines = List(7) { i ->
      val near = i / 6f
      val x = p.x * (0.9f + i * 0.33f) + i * 11.3f
      0.385f + i * 0.083f +
        (0.5f - ridge((x + time.shift(0.0016 * (i + 1), 5780.0)) * 1.5f, i * 3f + 1f)) *
        (0.33f - near * 0.13f)
    }
    var shown by local(color)
    for (i in 0..6) {
      val near = i / 6f
      val size = 0.0085f + near * near * 0.031f
      // Most of a ridge is behind the next one. Only what shows is drawn
      val above = p.y greaterThan (lines[i] - (if (i < 2) 0.01f else size * 1.7f))
      val below = if (i == 6) p.y lessThan 2f else p.y lessThan (lines[i + 1] + 0.014f)
      If(above and below) {
        val zoom = 0.9f + i * 0.33f
        val speed = 0.0016 * (i + 1)
        val base = p.x * zoom + i * 11.3f
        val x = base + time.shift(speed, 2890.0)
        // The tops of trees that are too far to draw
        val fuzz =
          (noise(float2(base * 130f + time.shift(speed * 130), i + 70f)) - 0.5f) * 0.0045f +
            (noise(float2(base * 290f + time.shift(speed * 290), i + 80f)) - 0.5f) * 0.0035f
        val crest = lines[i] + fuzz
        val down = p.y - crest
        // Far ridges are mostly air
        val clear = exp(float1(-(1f - near) * (1f - near) * 3.3f - 0.05f))
        val drawn = if (i < 2) {
          bareRidge(x, float2(x, p.y * zoom), down, side, warm, air, clear, near, i)
        } else {
          forest(
            x,
            base / zoom,
            time,
            speed / zoom,
            p.y,
            crest,
            down,
            side,
            warm,
            air,
            clear,
            near,
            i,
            size,
            pixel,
          )
        }

        // Fog fills the valley below the ridge. Its top is a slow swell, and thicker parts are lighter
        val swell = time.roughAt(
          float2(
            p.x * 2.1f * zoom + i * 4.1f,
            p.y * 6.5f * zoom + i * 9f,
          ),
          -(0.010 + near * 0.012),
          0.006,
        )
        val bank =
          smoothstep(0f, 0.035f, p.y - lines[i]) *
            smoothstep(0.03f, 0.24f, p.y - lines[i] + (swell - 0.55f) * 0.42f) *
            (0.97f - near * near * 0.42f)
        val body = air * (0.78f + swell * 0.7f) + float3(0.09f, 0.11f, 0.14f)
        val cover = max(smoothstep(0f, pixel * 1.6f, down + (if (i < 2) 0f else 0.003f)), drawn.w)
        shown = mix(shown, mix(float3(drawn.x, drawn.y, drawn.z), body, clamp(bank, 0f, 1f)), cover)
      }
    }
    color = shown

    // Light that spreads in the air in front of everything, and in the lens
    color = color + float3(0.9f, 0.42f, 0.16f) * glow * 0.2f
    val corner = length(p - float2(wide * 0.5f, 0.5f))
    val grain = (hash(floor(xy) + time.grain(12)) - 0.5f) * 0.012f
    half4(half3(film(color * (0.70f - corner * corner * 0.2f)) + grain), 1f)
  }
}

/** A slope of spurs and gullies that is too far for trees. */
private fun ShaderScope.bareRidge(
  x: Float1,
  at: Float2,
  down: Float1,
  side: Float1,
  warm: Float1,
  air: Float3,
  clear: Float1,
  near: Float,
  i: Int,
): Float4 {
  val spur = bumps(float2(x * 7f + down * 9f, down * 7f + i * 5f))
  val wood = bumps(at * (64f + i * 9f) + spur.x * 2f)
  val gully = bumps(float2(x * 15f + down * 26f, down * 11f + i * 3f))
  val turn = max(
    0.42f + gully.y * side * 0.34f * smoothstep(0f, 0.03f, down) +
      (spur.y * 0.34f + wood.y * 0.26f) * side -
      wood.z * 0.2f -
      spur.z * 0.12f,
    0f,
  )
  val bark = float3(0.040f, 0.050f, 0.034f) * (0.80f + wood.x * 0.6f)
  val lit =
    bark * (float3(0.34f, 0.40f, 0.58f) + float3(2.6f, 1.55f, 0.85f) * turn * (0.25f + warm)) *
      (1f + (1f - near) * 5f * turn)
  // Even in the haze the folds of a far slope show as lighter and darker air
  val folded =
    1f +
      (gully.y * side * 0.16f + (spur.x - 0.5f) * 0.10f + (wood.x - 0.5f) * 0.05f) *
      smoothstep(0f, 0.05f, down) *
      (1f - near)
  return float4(lit * clear + air * (1f - clear) * (0.80f - near * 0.1f) * folded, 0f)
}

/**
 * A slope of forest, with how much its trees cover in `w`. Trees stand in rows, each in front of the one above. Only the
 * rows whose trees can reach this place are drawn, from the back to the front.
 */
private fun ShaderScope.forest(
  x: Float1,
  across: Float1,
  time: Motion,
  velocity: Double,
  y: Float1,
  crest: Float1,
  down: Float1,
  side: Float1,
  warm: Float1,
  air: Float3,
  clear: Float1,
  near: Float,
  i: Int,
  size: Float,
  pixel: Float1,
): Float4 {
  // Every slope has shoulders and hollows. Shoulders turn to the sun, and the haze lies in the hollows
  val fold =
    bumps(float2(x * 3.4f + down * 6f, down * 4.2f + i * 7f)) +
      bumps(float2(x * 8.3f - down * 5f, down * 9f + i * 3f)) * 0.45f
  val relief = clamp(0.62f + fold.y * side * 0.62f - fold.z * 0.30f, 0.12f, 1.7f)
  val hollow = clamp(1.05f - fold.x, 0f, 1f) * smoothstep(0f, 0.10f, down)
  val haze = clamp(1f - clear + hollow * (0.30f - near * 0.16f), 0f, 1f)
  val far = air * haze * (0.60f + near * 0.06f + relief * 0.09f)
  val skyLight = float3(0.55f, 0.66f, 0.95f)
  // Between the trees it is as dark as under them
  var layer = far + float3(0.0045f, 0.0062f, 0.0050f) * relief * (1f - haze)
  var cover = float1(0f)
  val between = size * 0.36f
  val first = max(ceil(down / between - 0.02f), 0f)
  val speed = velocity / size * 1.35
  val travel = time.shift(speed)
  val stretch = time.shift(speed * 0.31)
  val groupOffset = time.value {
    ((kotlin.math.floor(it * speed / 289) % 100) * 289 * 0.17 % 289).toFloat()
  }
  for (r in -1..4) {
    val row = max(first + r * 1f, 0f)
    // Rows follow the ground, so they are not parallel
    val foot =
      crest + row * between +
        (noise(float2(x * 9f, row * 0.45f + i * 11f)) - 0.5f) * size * 1.5f * min(row, 1f)
    val base = across / size * 1.35f + row * 3.71f + i * 5f
    val place = float2(base + travel, (foot - y) / size)
    val tree = fir(place, base * 0.31f + stretch, groupOffset, row + i * 40f, pixel / size)
    // The side to the sun is lighter, the feet of the trees are in the shade of the next ones
    val tint = 0.55f + 0.9f * hash(float2(floor(place.x) + 5f, row + i * 9f))
    val top = smoothstep(-0.1f, 0.9f, place.y)
    val twigs = 0.375f + noise(float2(place.x * 13f, place.y * 23f + place.x * 7f)) * 0.55f
    val rim = clamp(0.35f + tree.y * side * 0.9f, 0f, 1f)
    val dark =
      float3(0.022f, 0.031f, 0.021f) * tint * (0.25f + top) * (0.35f + twigs) * relief *
        (skyLight + float3(3.4f, 1.9f, 0.9f) * rim * (0.15f + warm))
    layer = mix(layer, far + dark * (1f - haze), tree.x)
    cover = max(cover, tree.x)
  }
  return float4(layer, cover)
}

/** The line of a ridge from 0 to 1: large shapes that are sharp at the top, and small ones on them. */
private fun ShaderScope.ridge(x: Float1, seed: Float): Float1 {
  val large = 1f - abs(noise(float2(x, seed)) * 2f - 1f)
  val middle = 1f - abs(noise(float2(x * 2.3f + 5f, seed + 20f)) * 2f - 1f)
  return noise(float2(x * 0.8f + 3f, seed + 50f)) * 0.42f + large * 0.27f + middle * 0.15f +
    noise(float2(x * 6f, seed + 30f)) * 0.09f + noise(float2(x * 15f, seed + 40f)) * 0.045f +
    noise(float2(x * 37f, seed + 60f)) * 0.025f
}

/**
 * A row of trees: how much it covers in `x`, and how far a place is from the middle of its tree in `y`. Most are firs,
 * some are round, and they stand in groups of different height.
 */
private fun ShaderScope.fir(
  at: Float2,
  stretched: Float1,
  groupOffset: Float1,
  row: Float1,
  soft: Float1,
): Float2 {
  // Stretched ground: here the trees are close together, there they have room
  val along = at.x + (noise(float2(stretched, row * 2f)) - 0.5f) * 2.3f
  val tree = floor(along)
  val seed = hash(float2(tree + 11f, row * 3f + 3f))
  val other = hash(float2(tree + 57f, row * 5f + 9f))
  val kind = hash(float2(tree + 23f, row * 7f + 1f))
  val group = noise(float2(tree * 0.17f + groupOffset, row * 0.9f + 4f))
  val tall = (0.30f + seed * seed * 0.75f) * (0.55f + group * 0.95f)
  val rooted = at.y + (other - 0.5f) * 0.22f
  val t = rooted / tall
  val lean = (kind - 0.5f) * 0.10f * t
  val from = along - tree - 0.5f - (other - 0.5f) * 0.36f - lean
  // Branches of many lengths, and gaps between them
  val ragged =
    noise(float2(rooted * 17f + tree * 7f, from * 4f + row * 3f)) * 0.60f +
      noise(float2(rooted * 41f, from * 9f + tree)) * 0.40f
  val broad = 0.17f + other * 0.22f + tall * 0.08f
  val pointed = (1f - t) * broad * (0.45f + ragged * 1.05f)
  val round =
    sqrt(max(1f - (t * 2f - 1.05f) * (t * 2f - 1.05f), 0f)) * broad * (0.80f + ragged * 0.55f)
  // Every tree has a trunk that reaches the ground, and no branch reaches into the place of the next one
  // In the first row of the nearest ridge, against the light, a tall and thin one is a fir too: it would look like a stick
  val thin = (row greaterThan 239.5f) and (row lessThan 240.5f) and (tall greaterThan broad * 2.8f)
  val crown =
    select((kind lessThan 0.78f) or thin, pointed, round) + 0.012f +
      0.040f * (1f - smoothstep(0.05f, 0.35f, t))
  val half = min(crown, 0.47f - abs(other - 0.5f) * 0.36f - abs(lean))
  val cover =
    (
      1f - smoothstep(
        -soft * 1.6f,
        soft * 1.6f,
        abs(from) - half,
      )
      ) * (1f - smoothstep(0.97f, 1f, t)) *
      smoothstep(-0.9f, -0.8f, t) *
      step(0.07f, seed)
  return float2(cover, clamp(from / 0.22f, -1f, 1f))
}
