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

// title: Noon at the shore
// by: l2hyunwoo
// about: A beach from straight above. Each wave wets the sand, and the sun draws a net on the ground.
// controls: The finger moves the tide.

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
import landscape.cells
import landscape.film
import landscape.hash
import landscape.noise
import landscape.turned
import landscape.web

@Composable
fun NoonAtTheShore(scene: Scene) =
  Box(Modifier.fillMaxSize().noonAtTheShore(SceneSeconds(scene)) { scene.finger })

/** One unit is the height of the picture, about 8 meters. Colors are amounts of light until [film]. */
fun Modifier.noonAtTheShore(seconds: () -> Float, tide: () -> Offset) = mirage(Paused) {
  overlay {
    val time = Motion(this, seconds)
    val p = xy / resolution.y
    val wide = resolution.x / resolution.y
    val sun = float3(-0.5f, -0.46f, 0.73f)
    val sunlight = float3(2.9f, 2.65f, 2.25f)
    val skylight = float3(0.34f, 0.47f, 0.66f)

    // Meters of ground below the still water, with the sea at the upper left
    val along = dot(p, float2(0.86f, 0.51f))
    val rough = noise(p * 2.6f + 4f) - 0.5f
    val out =
      0.6f + wide * 0.13f - uniform(tide).x * 0.24f - dot(p - 0.1f, float2(0.51f, 0.86f)) * 0.95f +
        0.07f * sin(along * 2.6f + 0.8f) + rough * 0.06f

    // A wave runs up fast and flows back slowly, each time in other tongues
    val beat = time.shift(1.0 / 6.5)
    val turn = fract(beat)
    val tongues =
      mix(tongues(along, floor(beat) - 1f), tongues(along, floor(beat)), smoothstep(0f, 0.3f, turn))
    val run = smoothstep(0f, 0.34f, turn) * (1f - smoothstep(0.34f, 1f, turn))
    val reach = 0.06f + tongues * 0.12f
    val deep =
      out - 0.03f + run * reach + (noise(float2(along * 38f, time.shift(0.5))) - 0.5f) * 0.006f
    val water = smoothstep(0f, 0.004f, deep)
    val meters = max(deep, 0f) * (2.3f + rough) + 0.012f

    // Sand: wind ripples, footprints and grains, all lit by their slope
    val soft = bumps(p * 6f + 2f)
    val broad = bumps(p * 2.1f + 30f)
    val trodden = bumps(p * 19f + soft.x * 2f)
    val ripple = bumps(float2(p.x * 13f + p.y * 9f, p.y * 47f - p.x * 26f) + soft.x * 1.6f)
    // Turned, so that the grains do not line up with the picture
    val grain = turned(p * 150f, 0.8f, 0.6f)
    val clump = turned(p * 71f + 3f, 0.6f, -0.8f)
    val fine = turned(p * 390f + 9f, 0.28f, 0.96f)
    val wet = smoothstep(-0.075f, 0.05f, out + reach * 0.75f + (ripple.x - 0.5f) * 0.03f)
    val print = footprints(p, float2(wide - 0.51f, 0.69f)) * (1f - wet)
    val dry = 1f - wet * 0.85f
    val slope =
      float2(soft.y, soft.z) * 0.13f + float2(broad.y, broad.z) * 0.1f +
        float2(
          trodden.y,
          trodden.z,
        ) * 0.2f * smoothstep(0.35f, 0.75f, broad.x) * (1f - wet * 0.8f) +
        float2(print.x, print.y) +
        (
          float2(ripple.y * 13f - ripple.z * 26f, ripple.y * 9f + ripple.z * 47f) * 0.0065f *
            (1f - smoothstep(0.4f, 0.75f, broad.x)) +
            float2(grain.y, grain.z) * 0.15f +
            float2(clump.y, clump.z) * 0.1f * smoothstep(0.3f, 0.7f, soft.x) +
            float2(fine.y, fine.z) * 0.27f
          ) *
        dry
    val facing = max(dot(normalize(float3(-slope.x, -slope.y, 1f)), sun), 0f)
    var sand =
      float3(0.50f, 0.345f, 0.205f) *
        (
          0.70f + broad.x * 0.16f + soft.x * 0.12f + trodden.x * 0.1f + grain.x * 0.14f +
            fine.x * 0.26f
          )
    sand = sand * (1f - print.z * 0.13f)
    // Few dark grains, more of them in some places
    val stone = pebbles(p * 46f)
    val some = smoothstep(0.35f, 0.8f, noise(p * 7f + 70f))
    val behindStone = max(pebbles(p * 46f - float2(0.06f, 0.055f)) - stone, 0f)
    sand = sand * (1f - some * (behindStone * 0.6f + pebbles(p * 97f + 13f) * 0.4f))
    sand = mix(sand, float3(0.36f, 0.29f, 0.22f) * (0.6f + fine.x * 0.7f), stone * some * 0.8f)

    // The shadow of the umbrella gets softer with the height of the cloth above the sand
    val umbrella = float2(wide - 0.36f, 0.72f)
    val shadow = 1f - smoothstep(-0.02f, 0.017f, canopy(p - umbrella - float2(0.072f, 0.074f)))
    val under = 1f - smoothstep(-0.1f, 0.06f, canopy(p - umbrella - float2(0.03f, 0.028f)))
    val direct = sunlight * (1f - shadow)
    // The lit sand around it also lights the shade
    val ambient = skylight * (1f - under * 0.45f) + float3(0.17f, 0.115f, 0.06f) * shadow

    // Water between the grains takes the light, and a film on top mirrors the sky
    val soaked = pow(sand, float3(1.25f, 1.33f, 1.4f)) * 0.72f
    val film = wet * smoothstep(-0.03f, 0.03f, out + reach * 0.55f) * (1f - shadow)
    var ground = mix(sand, soaked, wet) * (direct * facing + ambient) + skylight * film * 0.16f

    // Waves bend the view of the ground
    val swell = bumps(p * 5f + float2(time.shift(0.22), time.shift(0.3)))
    val chop = bumps(p * 14f + float2(time.shift(0.5), -time.shift(0.22)) + swell.x)
    val glitter = bumps(p * 44f + float2(-time.shift(0.7), time.shift(0.9)) + chop.x * 1.4f)
    val tilt =
      float2(swell.y, swell.z) * 0.10f + float2(chop.y, chop.z) * 0.10f +
        float2(glitter.y, glitter.z) * 0.085f
    val tiny = bumps(p * 118f + float2(time.shift(1.6), time.shift(1.1)) + glitter.x * 2f)
    val spark = bumps(p * 235f + float2(-time.shift(2.0), time.shift(2.4)))
    val skin =
      tilt + (float2(tiny.y, tiny.z) * 0.1f + float2(spark.y, spark.z) * 0.13f) * (0.4f + swell.x)
    val seen = p + tilt * min(meters, 1.2f) * 0.055f
    val bed =
      float3(0.56f, 0.47f, 0.34f) *
        (
          0.72f + noise(seen * 9f) * 0.2f +
            noise(float2(seen.x * 24f + seen.y * 16f, seen.y * 60f - seen.x * 34f)) * 0.24f
          )
    val focus = smoothstep(0.05f, 0.6f, meters) * (1f - smoothstep(0.9f, 2.4f, meters) * 0.85f)
    val drift =
      float2(noise(seen * 5f + time.shift(0.15)), noise(seen * 5f + 20f - time.shift(0.13))) *
        1.1f
    val net =
      pow(cells(seen * 11f + drift, time.shift(1.1, 2 * kotlin.math.PI)), 5f) * 1.5f +
        pow(cells(seen * 19f - drift + 7f, time.shift(1.4, 2 * kotlin.math.PI)), 5f) * 0.8f
    val lit = sunlight * (0.62f + (min(net, 1.6f) * 1.3f - 0.3f) * focus) * 0.74f + skylight * 0.8f
    // Water takes red light first, then green
    val through = exp(-meters * float3(1.6f, 0.36f, 0.19f) * 1.35f)
    val haze = float3(0.010f, 0.235f, 0.40f) * (1f - exp(-meters * 0.6f))
    var sea = mix(ground, bed * lit * through + haze, smoothstep(0.012f, 0.12f, meters))

    // Two or three breakers on their way in, steep at the front
    val front =
      out * 2.5f + time.shift(0.075) + (noise(float2(along * 2.2f, 8f)) - 0.5f) * 0.75f +
        (noise(float2(along * 7f, time.shift(0.12))) - 0.5f) * 0.2f +
        (noise(float2(along * 31f, time.shift(0.4))) - 0.5f) * 0.07f +
        (noise(p * 60f + time.shift(0.5)) - 0.5f) * 0.018f
    val behind = fract(front)
    val strong =
      smoothstep(0.03f, 0.14f, out) * (1f - smoothstep(0.5f, 0.85f, out)) *
        breaks(along, floor(front))
    val next =
      smoothstep(0.03f, 0.14f, out) * (1f - smoothstep(0.5f, 0.85f, out)) *
        breaks(along, floor(front) + 1f)
    val back = exp(-behind * 7f)
    val face = smoothstep(0.86f, 1f, behind)
    sea =
      sea * (1f + strong * back * 0.22f - next * face * 0.34f) +
      float3(0.0f, 0.05f, 0.05f) * next * smoothstep(0.8f, 0.92f, behind) * (1f - face)

    // Most of the sky passes from above. The sun flashes where a wave has the right tilt
    val normal = normalize(float3(-skin.x * 1.5f, -skin.y * 1.5f, 1f))
    val graze = 0.02f + 0.5f * pow(1f - normal.z, 1.5f)
    val flash = pow(max(dot(normal, normalize(sun + float3(0f, 0f, 1f))), 0f), 900f)
    // Small waves that lean to the sun are lighter than those that lean away
    sea =
      sea * (1f - (skin.x + skin.y) * 0.28f) + skylight * graze * 1.1f +
      sunlight * flash * 1.6f * smoothstep(0.05f, 0.4f, meters)

    // Foam is thick where water falls, and tears into a web as it ages
    val lace = 1f - smoothstep(0.004f, 0.026f + tongues * 0.03f, deep)
    val sheet =
      (1f - smoothstep(0.02f, 0.05f + reach * 0.9f, deep)) *
        (0.42f + 0.3f * smoothstep(0f, 0.25f, turn) * (1f - turn))
    val crash = strong * (exp(-behind * 7.5f) * 1.35f + exp(-behind * 2.6f) * 0.5f)
    // Splashes in front of the breaker
    val thrown =
      next *
        max(
          smoothstep(0.972f, 1f, behind) * 1.5f,
          smoothstep(
            0.975f,
            1.035f,
            behind +
              0.05f * noise(float2(along * 26f, time.shift(0.5))) *
              noise(float2(along * 71f, time.shift(0.8) + 9f)) *
              1.6f,
          ) *
            0.75f *
            smoothstep(0.25f, 0.6f, noise(p * 60f + 3f)),
        )
    val old =
      0.36f * smoothstep(0.02f, 0.1f, out) * (1f - smoothstep(0.2f, 0.62f, out)) *
        smoothstep(0.35f, 0.7f, noise(p * 4f - time.shift(0.03)))
    val amount = clamp(max(max(lace * 1.1f, sheet), max(max(crash, thrown), old)), 0f, 1f)
    val warp =
      p +
        (
          float2(noise(p * 13f + time.shift(0.12)), noise(p * 13f + 40f - time.shift(0.1))) -
            0.5f
          ) *
        0.05f +
        tilt * 0.008f
    val holes =
      web(warp * 21f) * 0.52f + web(warp * 55f + 11f) * 0.33f + noise(warp * 130f) * 0.09f +
        noise(warp * 290f) * 0.12f
    val foam =
      smoothstep(1f - amount, 1.4f - amount * 0.8f, holes + (fine.x - 0.5f) * 0.12f) *
        smoothstep(0.02f, 0.15f, amount)
    val froth = bumps(warp * 60f) + bumps(warp * 170f) * 0.6f
    val white =
      float3(0.93f, 0.95f, 0.96f) *
        (
          sunlight *
            (
              0.27f +
                max(dot(normalize(float3(-froth.y * 0.62f, -froth.z * 0.62f, 1f)), sun), 0f) * 0.78f
              ) +
            skylight * 0.7f
          )
    // Small bubbles under and around it make the water milky
    val milk =
      amount * (0.16f + 0.3f * smoothstep(0.35f, 0.9f, holes)) * smoothstep(0.02f, 0.2f, amount)
    sea = mix(sea * (1f - 0.12f * foam), white * float3(0.72f, 0.86f, 0.88f), milk)
    sea =
      mix(sea, white * (0.8f + 0.2f * smoothstep(0f, 1f, foam)), foam * (0.55f + amount * 0.45f))
    ground = mix(ground, sea, water)

    // The umbrella: cloth that hangs between eight ribs
    val at = p - umbrella
    val far = length(at)
    val rim = canopy(at)
    val sector = atan(at.y, at.x) / 6.2832f * 8f + 0.3f
    val panel = floor(sector)
    val sag = (sector - panel - 0.5f) * 2f
    val outward = at / max(far, 0.001f)
    val sideways = float2(-outward.y, outward.x)
    val fold = bumps(float2(sag * 2.4f + panel * 9f, far * 17f - abs(sag) * 2.2f))
    val crease = bumps(float2(sag * 6f + panel * 5f, far * 9f + abs(sag) * 1.6f))
    val rise =
      outward * (0.16f + far * 3.1f) +
        sideways *
        (
          sag * (0.16f + 0.2f * sag * sag) * smoothstep(0f, 0.13f, far) + fold.y * 0.15f +
            crease.y * 0.05f
          ) +
        outward * (fold.z * 0.08f)
    val cloth = normalize(float3(rise.x, rise.y, 1f))
    val seam = (0.5f - abs(sector - panel - 0.5f)) * 0.785f * far * resolution.y
    val stripe = mix(float1(0.5f), step(0.25f, fract(panel * 0.5f)), clamp(seam + 0.1f, 0f, 1f))
    val weave =
      0.9f + 0.08f * noise(at * 19f + 7f) + 0.05f * sin(at.x * 1500f) * sin(at.y * 1500f) +
        (fold.x - 0.5f) * 0.08f
    val dye = mix(float3(0.80f, 0.10f, 0.025f), float3(0.80f, 0.75f, 0.64f), stripe) * weave
    // The sun also shines through the cloth, more where nothing is behind it
    var shade = max(dot(cloth, sun), 0f) * 0.85f + 0.1f * smoothstep(0.02f, 0.15f, far)
    shade =
      shade *
      (
        1f -
          0.3f * smoothstep(1f - 0.0016f / max(far, 0.01f), 1f, abs(sag)) *
          smoothstep(0.01f, 0.05f, far)
        ) *
      (0.9f + 0.1f * (1f - smoothstep(0.55f, 1f, abs(sag)))) *
      (1f - 0.22f * smoothstep(-0.009f, -0.006f, rim))
    // A second small roof lets the wind out
    val cap = 1f - smoothstep(0.036f, 0.0375f, far)
    val capShadow =
      (1f - smoothstep(0.034f, 0.047f, length(at - float2(0.009f, 0.008f)))) * (1f - cap)
    var top = dye * (sunlight * shade * (1f - capShadow * 0.6f) + skylight * 0.62f)
    top =
      mix(
        top,
        float3(0.62f, 0.60f, 0.56f) * (sunlight * 0.62f + skylight),
        1f - smoothstep(0.0045f, 0.006f, far),
      )
    val color = mix(ground, top, 1f - smoothstep(-0.0015f, 0.0015f, rim))

    val corner = length(p - float2(wide * 0.5f, 0.5f))
    half4(half3(film(color * (1.02f - corner * corner * 0.22f) * 0.66f)), 1f)
  }
}

/** How strongly a [wave] breaks, which is not the same everywhere. */
private fun ShaderScope.breaks(along: Float1, wave: Float1): Float1 =
  smoothstep(0.2f, 0.5f, noise(float2(along * 1.7f, wave * 5f)))

/** How far the water of a [wave] runs up the sand, from 0 to 1. */
private fun ShaderScope.tongues(along: Float1, wave: Float1): Float1 =
  noise(float2(along * 3.4f, wave * 7f)) * 0.7f + noise(float2(along * 11f, wave * 5f + 2f)) * 0.3f

/** The distance to the edge of the umbrella, which the ribs pull outward. */
private fun ShaderScope.canopy(at: Float2): Float1 {
  val sag = fract(atan(at.y, at.x) / 6.2832f * 8f + 0.3f) * 2f - 1f
  return length(at) - 0.156f * (0.905f + 0.095f * sag * sag)
}

/** Footprints that lead from [start] to the water: their slope, and in `z` how deep the place is. */
private fun ShaderScope.footprints(p: Float2, start: Float2): Float3 {
  val ahead = float2(-0.62f, -0.785f)
  val aside = float2(-ahead.y, ahead.x)
  val near = p + (float2(noise(p * 90f), noise(p * 90f + 33f)) - 0.5f) * 0.006f
  val way = dot(near - start, ahead)
  val step = floor(way / 0.074f)
  val foot = mod(step, 2f) * 2f - 1f
  val x = (way - (step + 0.5f) * 0.074f - (hash(float2(step + 40f, 5f)) - 0.5f) * 0.014f) / 0.0245f
  // A foot is wide at the toes and narrow in the middle
  val broad = 0.0108f * (1f + 0.2f * x) * (1f - 0.24f * exp(-(x + 0.1f) * (x + 0.1f) * 9f))
  val y =
    (
      dot(near - start, aside) - 0.012f * sin(way * 8f) - foot * (0.0145f + x * 0.0015f) -
        x * (hash(float2(step + 9f, 2f)) - 0.5f) * 0.007f
      ) /
      broad
  val round = length(float2(x, y))
  val there = smoothstep(0f, 0.01f, way) * (1f - smoothstep(0.42f, 0.6f, way))
  val wall = smoothstep(0.55f, 0.85f, round) * (1f - smoothstep(0.85f, 1.15f, round))
  val heap = smoothstep(1f, 1.2f, round) * (1f - smoothstep(1.2f, 1.7f, round))
  val lean =
    (ahead * x + aside * y) / max(round, 0.01f) * (wall * 0.72f - heap * 0.4f) * there *
      (0.6f + 0.6f * hash(float2(step + 3f, 8f)))
  return float3(lean.x, lean.y, (1f - smoothstep(0.6f, 1f, round)) * there)
}

/** Round dark spots of many sizes, in few of the places. */
private fun ShaderScope.pebbles(p: Float2): Float1 {
  val cell = floor(p)
  val place = float2(hash(cell + 3f), hash(cell + 51f)) * 0.6f + 0.2f
  val size = (hash(cell + 77f) - 0.8f) * 1.1f
  return 1f - smoothstep(size * 0.6f, max(size, 0.001f), length(p - cell - place))
}
