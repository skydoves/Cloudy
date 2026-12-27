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

/**
 * Shared kernel text for the painted worlds. Each world is a 2:3 color plate plus a geometry map:
 * R is nearness, G and B are the camera-space normal. The declaring uniforms must include a texture
 * named `geometry` and an offset named `tilt`.
 */
internal const val PLATE_KERNEL: String = NOISE_KERNEL + """
const float OVERSCAN = 0.93;

float plateScale() {
    return max(mirageResolution.x / 2.0, mirageResolution.y / 3.0);
}

float2 plateUv(float2 p) {
    return (p - mirageResolution * 0.5) / (float2(2.0, 3.0) * plateScale()) + 0.5;
}

// The sampler is nearest-neighbour on some backends, which makes depth parallax shimmer.
half4 geometryAt(float2 p) {
    float2 t = clamp(plateUv(p), 0.002, 0.998) * float2(720.0, 1080.0) - 0.5;
    float2 i = floor(t);
    float2 f = t - i;
    half4 a = mix(geometry.eval(i + 0.5), geometry.eval(i + float2(1.5, 0.5)), half(f.x));
    half4 b = mix(geometry.eval(i + float2(0.5, 1.5)), geometry.eval(i + 1.5), half(f.x));
    return mix(a, b, half(f.y));
}

float3 plateNormal(half4 g) {
    float2 n = float2(g.g, 1.0 - g.b) * 2.0 - 1.0;
    return float3(n, sqrt(max(0.02, 1.0 - dot(n, n))));
}

float skyMask(half4 g) {
    return 1.0 - smoothstep(0.0, 0.10, float(g.g + g.b));
}

// Screen position -> plate position, shifted by nearness so close layers slide past far ones.
float2 cameraShift(float2 p, float amount) {
    float2 c = mirageResolution * 0.5;
    float2 q = c + (p - c) * OVERSCAN;
    float2 travel = -tilt * amount * plateScale() * 0.03;
    float2 s = q;
    for (int i = 0; i < 3; i++) {
        s = q + travel * (float(geometryAt(s).r) - 0.12);
    }
    return s;
}
"""
