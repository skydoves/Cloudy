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

import com.skydoves.cloudy.MirageShader

class CityUniforms : PlateUniforms() {
  /** What the ruins cast: `art/city_outline.py` describes its channels. */
  val shadows by texture()

  /** The sun's way around the horizon in radians, 0 straight behind the city and right positive. */
  val turn by uniform(0f)

  /** How close the sun is to the one place that joins the shadows, 0..1. */
  val home by uniform(0f)

  /** The hour: 0 is day, 0.5 sunset and 1 night. */
  val night by uniform(0f)
  val haze by uniform(0.5f)
  val lamps by uniform(0.7f)
}

val CityLight = MirageShader.imageFilter("cityLight", ::CityUniforms, CITY_KERNEL)

/** Where the sun joins the shadows. The ruins of `art/blender/city.py` stand for this direction. */
const val CITY_HOME = -0.2618f

private const val CITY_KERNEL: String = PLATE_KERNEL + """
// The camera and the layout of the ruins, from art/blender/city.py.
const float3 EYE = float3(1.1, -26.5, 12.2);
const float2 PITCH = float2(-0.28870, 0.95742);
const float LENS = 0.765957;
const float FRONT = 3.25;
const float RISE = 0.50953;
const float2 LEAN = float2(-0.26795, 0.52750);

float sandHeight(float2 p) {
    float warp = 0.60 * sin(p.x * 0.31 + 1.3) + 0.75 * sin(p.x * 0.13 + p.y * 0.21) + 0.35 * sin(p.x * 0.57 - p.y * 0.33);
    return 0.022 * sin((p.y + p.x * 0.18 + warp * 0.55) * 9.5) + 0.07 * sin(p.x * 0.35 + 0.6) * sin(p.y * 0.29 + 1.1);
}

// Skia samples a texture without a filter on some backends, so this one mixes four texels itself.
half4 shadowTexel(float2 t) {
    float2 i = floor(t - 0.5);
    float2 f = t - 0.5 - i;
    half4 a = mix(shadows.eval(i + 0.5), shadows.eval(i + float2(1.5, 0.5)), half(f.x));
    half4 b = mix(shadows.eval(i + float2(0.5, 1.5)), shadows.eval(i + 1.5), half(f.x));
    return mix(a, b, half(f.y));
}

// geometryAt without mixing in a surface that lies behind or in front, which would outline each ruin.
// Only the sky keeps the mixed edge.
half4 surfaceAt(float2 p, out float sky) {
    float2 t = clamp(plateUv(p), 0.002, 0.998) * float2(720.0, 1080.0) - 0.5;
    float2 i = floor(t);
    float2 f = t - i;
    half4 own = geometry.eval(floor(t + 0.5) + 0.5);
    half4 sum = half4(0.0);
    half4 mixed = half4(0.0);
    float total = 0.0;
    for (int k = 0; k < 4; k++) {
        float2 o = float2(mod(float(k), 2.0), floor(float(k) / 2.0));
        half4 g = geometry.eval(i + o + 0.5);
        float2 near = mix(1.0 - f, f, o);
        float share = near.x * near.y;
        float w = share * step(abs(float(g.r - own.r)), 0.02) * step(abs(float(g.b - own.b)), 0.25);
        mixed += g * half(share);
        sum += g * half(w);
        total += w;
    }
    sky = skyMask(mixed);
    // A texel that holds both the far ridge and the sky has a normal of neither.
    sky = max(sky, step(float(mixed.r), 0.05) * (1.0 - smoothstep(0.80, 1.05, float(mixed.g + mixed.b))));
    return total > 0.0 ? sum / half(total) : own;
}

// The color of the sky without its stars.
float3 skyAt(float3 ray, float3 hour, float halo) {
    float3 d = normalize(ray);
    float up = clamp((d.z + 0.02) * 2.75, 0.0, 1.0);
    float3 day = mix(float3(0.80, 0.85, 0.84), float3(0.17, 0.40, 0.64), smoothstep(-0.25, 1.0, up));
    float3 dusk = mix(float3(0.98, 0.58, 0.25), mix(float3(0.84, 0.47, 0.44), float3(0.27, 0.27, 0.47), smoothstep(0.35, 1.0, up)), smoothstep(0.0, 0.42, up));
    float3 dark = mix(float3(0.085, 0.105, 0.135), float3(0.020, 0.034, 0.062), up);
    dark += float3(0.40, 0.17, 0.08) * exp(-up * 6.5);
    float3 color = day * hour.x + dusk * hour.y + dark * hour.z;
    color += float3(1.0, 0.94, 0.82) * halo * (0.30 * hour.x + 0.22 * hour.y) + float3(0.30, 0.46, 0.50) * halo * 0.30 * hour.z;
    return color;
}

// The stars and the Milky Way, which is what the night of the desert has.
float3 starsAt(float3 ray) {
    float3 d = normalize(ray);
    float up = clamp((d.z + 0.02) * 2.75, 0.0, 1.0);
    float3 color = float3(0.0);
    float2 at = d.xz / d.y;
    float2 along = float2(at.x * 0.86 + at.y * 0.51, at.y * 0.86 - at.x * 0.51) - float2(0.0, 0.17);
    float clouds = fbm(along * float2(9.0, 15.0) + 7.0);
    float across = along.y + (noise2(along * 6.0 + 3.0) - 0.5) * 0.05;
    float band = exp(-across * across * 130.0) * (0.45 + 0.9 * clouds);
    float rift = exp(-across * across * 900.0) * smoothstep(0.40, 0.60, fbm(along * float2(12.0, 34.0) + 31.0));
    color += mix(float3(0.20, 0.21, 0.29), float3(0.52, 0.38, 0.29), band) * band * (1.0 - 0.8 * rift) * 0.75 * smoothstep(0.02, 0.30, up);
    for (int i = 0; i < 2; i++) {
        float2 q = at * (i == 0 ? 62.0 : 130.0);
        float2 cell = floor(q);
        float h = hash1(cell + float(i) * 300.0);
        float2 spot = fract(q) - 0.25 - 0.5 * float2(hash1(cell + 91.0), hash1(cell + 173.0));
        float seen = step(i == 0 ? 0.88 : 0.82 - 0.50 * band, h);
        float twinkle = 0.75 + 0.25 * sin(mirageTime * (1.0 + 3.0 * h) + h * 60.0);
        color += float3(0.95, 0.94, 0.86) * seen * smoothstep(i == 0 ? 0.11 : 0.13, 0.0, length(spot)) * twinkle
            * (i == 0 ? 0.95 : 0.45) * smoothstep(0.01, 0.12, up);
    }
    return color;
}

half4 main(float2 xy) {
    float2 p = cameraShift(xy, 1.0);
    float sky;
    half4 g = surfaceAt(p, sky);
    float2 uv = plateUv(p);
    float3 facing = plateNormal(g);
    float3 n = float3(facing.x, facing.y * PITCH.x - facing.z * PITCH.y, -facing.y * PITCH.y - facing.z * PITCH.x);

    float2 view = float2(uv.x * 2.0 - 1.0, 1.0 - uv.y * 2.0) * float2(2.0 / 3.0, 1.0) * LENS;
    float3 ray = float3(view.x, -view.y * PITCH.x + PITCH.y, view.y * PITCH.y + PITCH.x);
    float down = min(ray.z, -0.02);
    float2 ground = EYE.xy + ray.xy * (-EYE.z / down);
    ground = EYE.xy + ray.xy * ((sandHeight(ground) - EYE.z) / down);
    // The map of a stone in front of the sand is nearer than the sand behind it.
    float depth = -EYE.z / down;
    float far = (1.0 / depth - 1.0 / 260.0) / (1.0 / 11.0 - 1.0 / 260.0);
    float onSand = (1.0 - smoothstep(0.012, 0.030, float(g.r) - far)) * smoothstep(0.45, 0.75, n.z) * (1.0 - sky);

    float3 toSun = float3(tan(turn), 1.0, RISE / cos(turn));
    float shade = 0.0;
    float lamp = 0.0;
    if (onSand > 0.0 && ground.y < 11.5) {
        for (int i = 0; i < 7; i++) {
            float back = i == 0 ? 5.0 : i == 1 ? 0.4 : i == 2 ? 7.0 : i == 3 ? 1.6 : i == 4 ? 7.8 : i == 5 ? 0.0 : 5.8;
            float left = i == 0 ? -8.05 : i == 1 ? -6.9 : i == 2 ? -5.25 : i == 3 ? -2.99 : i == 4 ? -0.89 : i == 5 ? 1.3 : 3.6;
            float gap = FRONT + back - ground.y;
            float2 hit = float2(ground.x, 0.0) + toSun.xz * gap - LEAN * back;
            float2 t = float2(hit.x - left, 8.2 - max(hit.y, 0.03)) * 40.0;
            if (gap > 0.0 && t.x > 1.0 && t.x < 159.0 && t.y > 1.0) {
                half4 thrown = shadowTexel(t + float2(float(i) * 160.0, 0.0));
                float soft = 0.022 + gap * 0.0075;
                // What has fallen grows back in the shadow as the sun comes home.
                float outline = max(float(thrown.r), float(thrown.g) - (1.0 - home) * 0.62) - 0.5;
                float s = smoothstep(-soft, soft, outline * 1.2);
                shade = max(shade, s);
                lamp = max(lamp, float(thrown.b) * s * step(hash1(floor(hit * float2(1.7, 1.1)) + 7.0) * 0.55, home));
            }
        }
        shade *= onSand;
    }

    // How much of each hour there is. The moon takes the place of the sun, so the shadows never leave.
    float3 hour = float3(1.0 - smoothstep(0.0, 0.5, night), 0.0, smoothstep(0.5, 1.0, night));
    hour.y = 1.0 - hour.x - hour.z;
    float3 direct = float3(1.42, 1.20, 0.90) * hour.x + float3(1.16, 0.74, 0.44) * hour.y + float3(0.56, 0.62, 0.70) * hour.z;
    float3 ambient = float3(0.52, 0.60, 0.72) * hour.x + float3(0.40, 0.38, 0.54) * hour.y + float3(0.105, 0.140, 0.215) * hour.z;

    float lit = max(0.0, dot(n, normalize(toSun)));
    float3 base = float3(content.eval(p).rgb);
    base = mix(base, dot(base, float3(0.3, 0.5, 0.2)) * float3(0.98, 0.99, 1.06), 0.70 * hour.z);
    float3 color = base * ambient * mix(1.0, 0.86, shade) + base * direct * (lit * 1.55 + 0.05) * (1.0 - shade);

    // The sun and the moon stay above the frame. The sky around them shows where they are.
    float2 around = float2(uv.x - 0.5 - tan(turn) * 1.05, (uv.y + 0.10) * 1.2);
    float halo = exp(-dot(around, around) * 5.0);
    float dust = smoothstep(0.34, 0.03, float(g.r)) * haze;
    float3 horizon = skyAt(float3(ray.xy, 0.0), hour, halo);
    color = mix(color, horizon, min(1.0, dust * (0.75 + 0.45 * hour.y + 0.40 * hour.z)));
    if (sky > 0.0) {
        float3 above = skyAt(ray, hour, halo);
        if (hour.z > 0.0) {
            above += starsAt(ray) * hour.z;
        }
        color = mix(color, above, smoothstep(0.0, 0.45, sky));
    }

    float flicker = 0.88 + 0.12 * noise2(float2(mirageTime * 3.0, ground.x * 0.8));
    color += mix(float3(1.0, 0.42, 0.10), float3(1.0, 0.78, 0.36), lamp * lamp) * lamp * lamps * 1.35 * flicker * onSand
        * smoothstep(0.35, 0.9, night);

    float peak = max(color.r, max(color.g, color.b));
    color /= 1.0 + max(0.0, peak - 0.78) * 0.75;
    return half4(half3(clamp(color, 0.0, 1.0)), 1.0);
}
"""
