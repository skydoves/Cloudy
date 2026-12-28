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
  val haze by uniform(0.5f)
  val lamps by uniform(0.7f)
}

val CityLight = MirageShader.imageFilter("cityLight", ::CityUniforms, CITY_KERNEL)

/** Where the sun joins the shadows. The ruins of `art/blender/city.py` stand for this direction. */
const val CITY_HOME = -0.2618f

private const val CITY_KERNEL: String = PLATE_KERNEL + """
// The camera and the layout of the ruins, from art/blender/city.py.
const float3 EYE = float3(0.9, -26.5, 12.2);
const float2 PITCH = float2(-0.28870, 0.95742);
const float LENS = 0.72;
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
    return total > 0.0 ? sum / half(total) : own;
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

    float low = smoothstep(0.0, 0.9, abs(turn));
    float3 warm = mix(float3(1.0, 0.70, 0.38), float3(1.0, 0.46, 0.22), low);
    float lit = max(0.0, dot(n, normalize(toSun)));
    float3 base = float3(content.eval(p).rgb);
    float3 color = base * float3(0.50, 0.54, 0.80) * mix(1.0, 0.88, shade);
    color += base * warm * (lit * 1.30 + 0.05) * (1.0 - shade);

    // The sun stays above the frame. The sky around it and the dust of the far dunes show where.
    float2 around = float2(uv.x - 0.5 - tan(turn) * 1.05, (uv.y + 0.10) * 1.2);
    float halo = exp(-dot(around, around) * 5.0);
    float dust = smoothstep(0.34, 0.03, float(g.r)) * haze;
    color = mix(color, float3(1.0, 0.60, 0.30) * (0.66 + 0.30 * halo), dust * 1.2);
    float horizon = exp(-pow(max(0.0, 0.31 - uv.y) * 9.0, 2.0));
    color = mix(color, base * (1.0 + 0.20 * halo) + warm * (halo * 0.24 + horizon * 0.20), sky);

    float flicker = 0.88 + 0.12 * noise2(float2(mirageTime * 3.0, ground.x * 0.8));
    color += mix(float3(1.0, 0.42, 0.10), float3(1.0, 0.78, 0.36), lamp * lamp) * lamp * lamps * 1.15 * flicker * onSand;

    float peak = max(color.r, max(color.g, color.b));
    color /= 1.0 + max(0.0, peak - 0.78) * 0.75;
    return half4(half3(clamp(color, 0.0, 1.0)), 1.0);
}
"""
