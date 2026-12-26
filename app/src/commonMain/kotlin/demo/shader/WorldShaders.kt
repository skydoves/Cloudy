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
package demo.shader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms

/** Most lights (fireworks) and ripples a kernel evaluates at once. */
const val MAX_BURSTS = 4
const val MAX_RIPPLES = 8
const val MAX_BUBBLES = 3

open class PlateUniforms : ShaderUniforms() {
  val geometry by texture()
  val tilt by uniform(Offset.Zero)
}

/** Depth parallax only. */
val DepthPlate = MirageShader.composite("depthPlate", ::PlateUniforms, DEPTH_KERNEL, DEPTH_KERNEL)

private const val DEPTH_KERNEL: String = PLATE_KERNEL + """
half4 main(float2 xy) {
    return content.eval(cameraShift(xy, 1.0));
}
"""

/** `bursts` holds x, y, energy, spare per light; `tints` holds r, g, b per light. */
class CastleUniforms : PlateUniforms() {
  val bursts by uniform(FloatArray(MAX_BURSTS * 4))
  val tints by uniform(FloatArray(MAX_BURSTS * 3))
  val glow by uniform(1f)
  val mist by uniform(0.5f)
}

/** Relights the castle from every firework and streaks the same light across the lake. */
val FireworkLight = MirageShader.composite(
  "fireworkLight",
  ::CastleUniforms,
  CASTLE_KERNEL,
  CASTLE_KERNEL,
)

private const val CASTLE_KERNEL: String = PLATE_KERNEL + """
half4 main(float2 xy) {
    float2 p = cameraShift(xy, 1.0);
    half4 g = geometryAt(p);
    float2 uv = plateUv(p);
    float sky = skyMask(g);
    float3 n = plateNormal(g);
    float water = smoothstep(0.757, 0.775, uv.y);

    float2 wave = float2(noise2(float2(p.x * 0.018, p.y * 0.11 - mirageTime * 1.3)) - 0.5, 0.0);
    half3 base = content.eval(p + wave * water * 15.0).rgb;

    float star = smoothstep(0.24, 0.42, float(min(base.r, base.g))) * sky * step(uv.y, 0.40);
    base *= half(1.0 - star * 0.75 * noise2(p * 0.045 + mirageTime * 2.2));

    float unit = plateScale();
    float3 light = float3(0.0);
    for (int i = 0; i < 4; i++) {
        float energy = bursts[i * 4 + 2];
        float3 tint = float3(tints[i * 3], tints[i * 3 + 1], tints[i * 3 + 2]);
        float2 d = (float2(bursts[i * 4], bursts[i * 4 + 1]) - p) / unit;
        float dist = dot(d, d);
        float facing = max(0.0, dot(n, normalize(float3(d, 0.34))));
        float land = (0.06 + facing * 0.62) / (0.42 + dist * 1.9);
        float halo = 0.055 / (0.10 + dist * 1.7);
        float shimmer = 0.45 + 0.9 * noise2(float2(p.x * 0.03, p.y * 0.16 - mirageTime * 2.0));
        float streak = exp(-d.x * d.x * 11.0) * shimmer * 0.62;
        float amount = mix(mix(land, halo, sky), streak, water);
        light += tint * energy * amount;
    }
    light *= glow;

    half3 color = base + (base * 1.25 + 0.03) * half3(light);
    float peak = float(max(color.r, max(color.g, color.b)));
    color /= half(1.0 + max(0.0, peak - 0.80) * 0.85);
    float bank = smoothstep(0.52, 0.735, uv.y) * smoothstep(0.86, 0.765, uv.y);
    float drift = fbm(float2(uv.x * 4.0 + mirageTime * 0.045, uv.y * 13.0 - mirageTime * 0.02));
    float veil = bank * smoothstep(0.30, 0.78, drift) * mist * (1.15 - float(g.r) * 0.6);
    color = mix(color, half3(0.30, 0.35, 0.56) + half3(light) * 0.22, half(clamp(veil, 0.0, 0.8)));
    return half4(clamp(color, 0.0, 1.0), 1.0);
}
"""

class FrostUniforms : ShaderUniforms() {
  val frost by texture()
  val growth by uniform(1f)
  val sun by uniform(Offset(0.5f, 0.4f))
}

/**
 * Ice on the inside of the window. The incoming layer carries the blurred view in its color and how
 * much of the pane is still frozen in its alpha, so wiping only has to erase alpha.
 */
val FrostPane = MirageShader.composite("frostPane", ::FrostUniforms, FROST_KERNEL, FROST_KERNEL)

private const val FROST_KERNEL: String = """
half4 ice(float2 p) {
    float s = max(mirageResolution.x / 2.0, mirageResolution.y / 3.0);
    float2 t = ((p - mirageResolution * 0.5) / (float2(2.0, 3.0) * s) + 0.5) * float2(720.0, 1080.0) - 0.5;
    float2 i = floor(t);
    float2 f = t - i;
    half4 a = mix(frost.eval(i + 0.5), frost.eval(i + float2(1.5, 0.5)), half(f.x));
    half4 b = mix(frost.eval(i + float2(0.5, 1.5)), frost.eval(i + 1.5), half(f.x));
    return mix(a, b, half(f.y));
}

half4 viewAt(float2 p) {
    return content.eval(clamp(p, float2(1.0), mirageResolution - 1.0));
}

half4 main(float2 xy) {
    half4 crystal = ice(xy);
    float density = float(crystal.r);
    float2 slope = float2(crystal.gb) * 2.0 - 1.0;
    float2 uv = xy / mirageResolution;

    float frozen = float(viewAt(xy).a);
    float rim = max(abs(uv.x - 0.5), abs(uv.y - 0.5) * 0.92) * 2.0;
    float reach = growth * 1.30 - 0.42 + rim * 0.34;
    float cover = smoothstep(0.0, 0.34, frozen * (reach + density * 0.72) - 0.30);
    if (cover < 0.004) {
        return half4(0.0);
    }

    half4 view = viewAt(xy + slope * 26.0);
    half3 behind = view.rgb / max(view.a, half(0.05));
    float2 toSun = normalize(sun * mirageResolution - xy + 0.001);
    float glint = pow(max(0.0, dot(slope, toSun)), 1.4);
    half3 pane = mix(behind, half3(0.66, 0.82, 1.0), half(0.10 + density * 0.46));
    pane += half3(0.86, 0.95, 1.0) * half(glint * 0.85);
    float lip = cover * (1.0 - cover) * 4.0;
    pane += half3(0.60, 0.86, 1.0) * half(lip * 0.34);
    return half4(clamp(pane, 0.0, 1.0), 1.0) * half(cover);
}
"""

/** `ripples` holds x, y, age in seconds, and strength per ripple. */
class ReefUniforms : PlateUniforms() {
  val ripples by uniform(FloatArray(MAX_RIPPLES * 4))
  val caustics by uniform(0.7f)
  val swell by uniform(0.5f)
}

/** Refracts the reef through touch ripples and paints moving caustics on whatever faces up. */
val ReefWater = MirageShader.composite("reefWater", ::ReefUniforms, REEF_KERNEL, REEF_KERNEL)

private const val REEF_KERNEL: String = PLATE_KERNEL + """
// Sunlight focused by a wavy surface. The surface is a sum of six plane waves. Refraction moves the
// light that enters at q to q + DEPTH * gradient(q) on the floor. Two fixed-point steps approximate
// the q whose light reaches p. Its brightness is how much the surface around q shrinks on the way
// down: one over the determinant of that mapping's Jacobian.
const float DEPTH = 0.32;

float focusedLight(float2 p, float t) {
    float2 q = p;
    float3 bend = float3(0.0);
    for (int pass = 0; pass < 3; pass++) {
        float2 slope = float2(0.0);
        float2 dir = float2(0.765, 0.644);
        float k = 1.35;
        float phase = 0.0;
        for (int n = 0; n < 6; n++) {
            float a = k * dot(dir, q) + sqrt(k) * t + phase;
            if (pass < 2) {
                slope += dir * cos(a) / k;
            } else {
                bend -= float3(dir * dir, dir.x * dir.y) * sin(a);
            }
            dir = float2(-0.737 * dir.x - 0.675 * dir.y, 0.675 * dir.x - 0.737 * dir.y);
            k *= 1.25;
            phase += 1.9;
        }
        if (pass < 2) {
            q = p - DEPTH * slope;
        }
    }
    float area = (1.0 + DEPTH * bend.x) * (1.0 + DEPTH * bend.y) - DEPTH * DEPTH * bend.z * bend.z;
    float gathered = 1.0 / (abs(area) + 0.2);
    return clamp(0.34 * pow(max(0.0, gathered - 0.4), 1.2), 0.0, 1.0);
}

half4 main(float2 xy) {
    float unit = plateScale();
    float2 bend = float2(0.0);
    float crest = 0.0;
    for (int i = 0; i < 8; i++) {
        float strength = ripples[i * 4 + 3];
        float age = ripples[i * 4 + 2];
        float2 d = (xy - float2(ripples[i * 4], ripples[i * 4 + 1])) / unit;
        float dist = length(d) + 0.0001;
        float ring = dist - age * 0.62;
        float wave = sin(ring * 46.0) * exp(-ring * ring * 60.0) * strength * exp(-age * 1.5);
        bend += d / dist * wave;
        crest += wave;
    }
    float t = mirageTime;
    float2 roll = float2(sin(xy.y / unit * 7.0 + t * 1.1) + sin(xy.y / unit * 17.0 - t * 1.7) * 0.4,
                         cos(xy.x / unit * 6.0 + t * 0.9)) * swell * 0.0042;
    float2 p = cameraShift(xy + (bend * 0.055 + roll) * unit, 1.0);
    half4 g = geometryAt(p);
    float3 n = plateNormal(g);
    float2 uv = plateUv(p);

    float2 split = bend * unit * 0.010;
    half3 color = half3(content.eval(p + split).r, content.eval(p).g, content.eval(p - split).b);

    float near = float(g.r);
    float2 ground = float2(uv.x - 0.5, (uv.y - 0.8) * 1.8) * mix(56.0, 24.0, near);
    float net = focusedLight(ground + 20.0, t * 0.55);
    float up = smoothstep(0.05, 0.85, -n.y) * (1.0 - skyMask(g));
    color += (color * 1.4 + 0.05) * half3(0.75, 1.0, 0.92) * half(net * up * caustics * 0.95);

    float2 fromSun = uv - float2(0.56, -0.16);
    float angle = fromSun.x / max(0.05, fromSun.y);
    float shafts = noise2(float2(angle * 15.0 + t * 0.10, t * 0.16)) * noise2(float2(angle * 34.0 - t * 0.13, 4.0));
    float reach = smoothstep(1.0, 0.05, uv.y) * smoothstep(0.62, 0.10, abs(angle)) * (1.0 - near * 0.75);
    color += half3(0.55, 1.0, 0.95) * half(shafts * reach * 0.62);
    color += half3(0.80, 1.0, 1.0) * half(max(0.0, crest) * 0.30);
    return half4(clamp(color, 0.0, 1.0), 1.0);
}
"""

/** `bubbles` holds x, y, radius, spare per bubble. */
class BubbleUniforms : ShaderUniforms() {
  val bubbles by uniform(FloatArray(MAX_BUBBLES * 4))
}

/** The soap film over the refracting bubbles: thin-film bands that drain downward, rim, and window glint. */
val BubbleFilm = MirageShader.composite(
  "bubbleFilm",
  ::BubbleUniforms,
  BUBBLE_KERNEL,
  BUBBLE_KERNEL,
)

private const val BUBBLE_KERNEL: String = """
half4 main(float2 xy) {
    half4 src = content.eval(xy);
    float3 color = float3(src.rgb);
    for (int i = 0; i < 3; i++) {
        float radius = bubbles[i * 4 + 2];
        float2 q = (xy - float2(bubbles[i * 4], bubbles[i * 4 + 1])) / max(radius, 1.0);
        float r = length(q);
        float inside = 1.0 - smoothstep(1.0 - 2.0 / max(radius, 2.0), 1.0, r);
        float z = sqrt(max(0.0, 1.0 - r * r));
        float rim = pow(1.0 - z, 1.9);
        float swirl = sin(q.x * 3.1 + mirageTime * 0.7 + float(i)) * 0.16 + sin(q.y * 4.3 - mirageTime * 0.5) * 0.10;
        float thickness = q.y * 0.9 + swirl + r * r * 1.4;
        float3 film = 0.5 + 0.5 * cos(6.2831 * (thickness * float3(1.0, 1.22, 1.48) + float3(0.0, 0.12, 0.3)));
        float2 g = q - float2(-0.42, -0.50);
        float glint = smoothstep(0.17, 0.04, length(float2(g.x * 0.75 + g.y * 0.65, (g.y * 0.75 - g.x * 0.65) * 2.1)));
        float2 b = q - float2(0.46, 0.55);
        float bounce = smoothstep(0.13, 0.0, length(float2(b.x * 0.7 - b.y * 0.7, (b.x * 0.7 + b.y * 0.7) * 2.6)));
        float3 lit = color * (1.0 - rim * 0.22) + film * (0.045 + rim * 0.52) + glint * 0.62 + bounce * 0.26;
        color = mix(color, lit, inside);
    }
    return half4(half3(clamp(color, 0.0, 1.0)), src.a);
}
"""

class TreasureUniforms : PlateUniforms() {
  val flame by uniform(Offset.Zero)
  val energy by uniform(1f)
  val reach by uniform(0.5f)
  val glitter by uniform(0.6f)
  val magic by uniform(0f)
}

/** Lights the hoard from the flame at the visitor's finger, with shadows marched through the depth map. */
val FlameLight = MirageShader.composite(
  "flameLight",
  ::TreasureUniforms,
  TREASURE_KERNEL,
  TREASURE_KERNEL,
)

private const val TREASURE_KERNEL: String = PLATE_KERNEL + """
half4 main(float2 xy) {
    float unit = plateScale();
    float2 p = cameraShift(xy, 1.0);
    half4 g = geometryAt(p);
    float3 n = plateNormal(g);
    float near = float(g.r);
    half3 base = content.eval(p).rgb;

    float2 d = (flame - xy) / unit;
    float dist = length(d);
    float3 l = normalize(float3(d, 0.30));
    float falloff = energy / (1.0 + dist * dist * mix(16.0, 2.6, reach));

    float shade = 0.0;
    float lampNear = 0.80;
    for (int i = 1; i <= 7; i++) {
        float f = float(i) / 8.0;
        float height = float(geometry.eval(clamp(plateUv(p + d * unit * f), 0.002, 0.998) * float2(720.0, 1080.0)).r);
        shade += smoothstep(0.02, 0.12, height - mix(near, lampNear, f)) * (1.0 - f);
    }
    float open = 1.0 / (1.0 + shade * 1.5);

    float diffuse = max(0.0, dot(n, l)) * 0.85 + 0.15;
    float3 h = normalize(l + float3(0.0, 0.0, 1.0));
    float facing = max(0.0, dot(n, h));
    float metal = smoothstep(0.06, 0.34, float(base.r - base.b));
    float shine = pow(facing, 26.0) * metal;

    float2 cell = floor(p / (unit * 0.0052));
    float seed = hash1(cell);
    float angle = fract(seed * 7.0 + dot(d, float2(1.7, 2.3)) + tilt.x * 0.55 + mirageTime * 0.05);
    float2 inCell = fract(p / (unit * 0.0052)) - 0.5;
    float spark = smoothstep(0.05, 0.0, abs(angle - 0.5)) * step(1.0 - glitter * 0.34, hash1(cell + 19.0));
    spark *= smoothstep(0.5, 0.05, length(inCell)) * metal;

    float3 warm = float3(1.0, 0.66, 0.30);
    float flicker = 0.90 + 0.10 * noise2(float2(mirageTime * 9.0, 2.0));
    float power = falloff * open * flicker;
    float3 color = float3(base) * (0.30 + 0.10 * near);
    color += float3(base) * warm * diffuse * power * 3.1;
    color += warm * shine * power * 0.95;
    color += float3(1.0, 0.90, 0.66) * spark * (0.10 + power) * 1.7;
    color += float3(0.34, 0.16, 0.62) * float3(base.r) * magic * 0.8 * (0.4 + 0.6 * -n.y);
    color = color / (1.0 + max(0.0, max(color.r, max(color.g, color.b)) - 0.75) * 0.7);
    return half4(half3(clamp(color, 0.0, 1.0)), 1.0);
}
"""

class FlameUniforms : ShaderUniforms() {
  val flame by uniform(Offset.Zero)
  val lean by uniform(Offset.Zero)
  val energy by uniform(1f)
}

/** The flame itself, drawn additively over the lit scene. */
val FlameSprite = MirageShader.generate("flameSprite", ::FlameUniforms, FLAME_KERNEL, FLAME_KERNEL)

private const val VALUE_NOISE: String = """
float hash1(float2 p) {
    float3 q = fract(float3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}
float noise2(float2 p) {
    float2 i = floor(p);
    float2 f = p - i;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash1(i), hash1(i + float2(1.0, 0.0)), f.x),
               mix(hash1(i + float2(0.0, 1.0)), hash1(i + float2(1.0, 1.0)), f.x), f.y);
}
"""

private const val FLAME_KERNEL: String = VALUE_NOISE + """
half4 main(float2 xy) {
    float unit = max(mirageResolution.x / 2.0, mirageResolution.y / 3.0);
    float2 p = (xy - flame) / unit;
    if (dot(p, p) > 0.9) {
        return half4(0.0);
    }
    float up = -p.y / 0.26;
    float sway = (noise2(float2(up * 2.2 - mirageTime * 3.4, 3.0)) - 0.5) * 0.075 * clamp(up, 0.0, 1.0);
    float x = p.x + sway + lean.x * up * up * 0.05;
    float width = 0.050 * smoothstep(-0.20, 0.16, up) * pow(max(0.0, 1.0 - up), 0.72);
    float body = smoothstep(width, width * 0.12, abs(x)) * step(-0.2, up) * step(up, 1.0);
    float core = smoothstep(width * 0.55, 0.0, abs(x)) * smoothstep(0.62, 0.05, up) * step(-0.12, up);
    float halo = 0.0085 / (0.012 + dot(p, p) * 1.4) * smoothstep(0.9, 0.0, dot(p, p));
    float3 color = float3(1.0, 0.42, 0.10) * body + float3(0.55, 0.50, 0.34) * core + float3(1.0, 0.50, 0.18) * halo * 0.42;
    float a = clamp(max(color.r, max(color.g, color.b)) * energy, 0.0, 1.0);
    return half4(half3(clamp(color * energy, 0.0, 1.0)), half(a));
}
"""

class GenieUniforms : ShaderUniforms() {
  val source by uniform(Offset.Zero)
  val amount by uniform(0f)
  val hueA by uniformColor(Color(0xFF35D6FF))
  val hueB by uniformColor(Color(0xFFB44CFF))
}

/** Smoke that pours out of the lamp's spout and opens toward the top of the screen. */
val GenieSmoke = MirageShader.generate("genieSmoke", ::GenieUniforms, GENIE_KERNEL, GENIE_KERNEL)

private const val GENIE_KERNEL: String = VALUE_NOISE + """
float fbm(float2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise2(p);
        p = float2(p.x * 1.6 - p.y * 1.2, p.x * 1.2 + p.y * 1.6) + 7.3;
        a *= 0.5;
    }
    return v;
}

half4 main(float2 xy) {
    float unit = max(mirageResolution.x / 2.0, mirageResolution.y / 3.0);
    float2 p = (xy - source) / unit;
    float up = -p.y;
    float tall = 1.75 * amount;
    if (amount < 0.004 || up < -0.03 || up > tall + 0.2) {
        return half4(0.0);
    }
    float t = mirageTime;
    float spine = sin(up * 5.2 - t * 1.5) * 0.15 * smoothstep(0.0, 0.7, up) - up * 0.16;
    float width = 0.022 + 0.62 * pow(clamp(up / 1.45, 0.0, 1.0), 1.15);
    float2 q = float2((p.x - spine) / width, up * 3.1 - t * 0.85);
    float2 warp = float2(fbm(q * 1.3 + 3.0), fbm(q * 1.3 + 11.0)) - 0.5;
    float body = fbm(q * 1.7 + warp * 2.6);
    float fold = 1.0 - abs(body * 2.0 - 1.0);
    float edge = smoothstep(1.15, 0.10, abs(q.x + warp.x * 1.5));
    float head = smoothstep(tall + 0.2, tall - 0.30, up + warp.y * 0.4);
    float density = edge * head * smoothstep(0.10, 0.58, body + 0.14) * min(1.0, amount * 1.6);
    float3 color = mix(float3(hueA.rgb), float3(hueB.rgb), clamp(body * 1.5 - 0.25 + up * 0.22, 0.0, 1.0));
    color = color * (0.30 + 0.95 * pow(fold, 2.4)) + float3(1.0, 0.90, 0.75) * pow(fold, 9.0) * 0.55;
    float2 grain = float2((p.x - spine) * 46.0, up * 46.0 - t * 9.0);
    float dust = step(0.955, hash1(floor(grain))) * smoothstep(0.30, 0.0, length(fract(grain) - 0.5)) * edge * head;
    color += float3(1.0, 0.86, 0.55) * dust;
    float a = clamp(density * 0.90 + dust * 0.7, 0.0, 1.0);
    return half4(half3(clamp(color, 0.0, 1.0) * a), half(a));
}
"""
