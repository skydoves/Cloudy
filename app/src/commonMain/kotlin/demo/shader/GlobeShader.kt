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

/**
 * Turns a full-bleed plate into a snow globe. `opening` runs 0..1: the sphere grows past the screen
 * while its optics relax to identity, so the last frame matches the open world exactly.
 */
class GlobeUniforms : ShaderUniforms() {
  val geometry by texture()
  val tilt by uniform(Offset.Zero)
  val center by uniform(Offset.Zero)
  val radius by uniform(1f)
  val opening by uniform(0f)
  val focus by uniform(Offset(0.5f, 0.4f))
  val span by uniform(0.8f)
  val swirl by uniform(0f)
  val flurry by uniform(0.4f)
  val rise by uniform(1f)
  val dust by uniformColor(Color.White)
}

val SnowGlobe = MirageShader.imageFilter("snowGlobe", ::GlobeUniforms, GLOBE_KERNEL, GLOBE_KERNEL)

private const val GLOBE_KERNEL: String = PLATE_KERNEL + """
float2 turn(float2 p, float a) {
    float c = cos(a);
    float s = sin(a);
    return float2(c * p.x - s * p.y, s * p.x + c * p.y);
}

float flakes(float2 q, float seed, float cells, float speed) {
    float2 p = turn(q, swirl * (0.7 + seed * 0.25)) * cells;
    p.y -= rise * mirageTime * speed;
    p.x += sin(p.y * 0.8 + seed * 9.0 + mirageTime * 0.5) * 0.35;
    float2 id = floor(p);
    float h = hash1(id + seed * 71.0);
    float2 at = float2(0.25 + 0.5 * hash1(id + 500.0), 0.25 + 0.5 * hash1(id + 1000.0));
    float d = length(p - id - at);
    return smoothstep(0.05 + 0.11 * h, 0.0, d) * step(1.0 - flurry, h);
}

float softbox(float3 n, float3 dir, float2 size) {
    float3 u = normalize(cross(float3(0.0, 1.0, 0.0), dir));
    float3 v = cross(dir, u);
    float2 p = abs(float2(dot(n, u), dot(n, v)));
    float2 e = smoothstep(size, size * 0.78, p);
    return e.x * e.y * step(0.0, dot(n, dir));
}

half4 main(float2 xy) {
    float2 q = (xy - center) / radius;
    float r = length(q);
    float edge = 1.5 / radius;
    if (r > 1.0 + edge) {
        return half4(0.0);
    }
    float glass = 1.0 - smoothstep(0.35, 1.0, opening);
    float z = sqrt(max(0.0, 1.0 - r * r));

    float2 focusPoint = mirageResolution * 0.5 + (focus - 0.5) * float2(2.0, 3.0) * plateScale();
    float bulge = 0.80 + 0.30 * pow(r, 4.0);
    float2 inside = focusPoint + q * span * plateScale() * bulge;
    float travel = smoothstep(0.0, 1.0, opening);
    float2 base = mix(inside, xy, travel);
    // Mirrored at the plate's border: clamping would smear the last column across the rim.
    float2 limit = mirageResolution - 1.0;
    float2 s = cameraShift(limit - abs(limit - abs(base)), 1.0 + glass * 0.8);

    float2 fringe = q * pow(r, 5.0) * glass * 9.0;
    half3 color = half3(content.eval(s + fringe).r, content.eval(s).g, content.eval(s - fringe).b);

    float near = float(geometryAt(s).r);
    float storm = flakes(q, 1.0, 9.0, 0.9) * 0.9
                + flakes(q, 2.0, 14.0, 1.1) * 0.7
                + flakes(q, 3.0, 22.0, 1.3) * 0.5 * step(near, 0.85);
    color += dust.rgb * half(storm * glass * (0.35 + 0.65 * z));

    float3 n = float3(q, z);
    float3 key = normalize(float3(-0.52 - tilt.x * 0.16, -0.62 - tilt.y * 0.16, 0.58));
    float rim = pow(1.0 - z, 2.6);
    half3 film = half3(0.5 + 0.5 * cos(6.2831 * (float3(0.0, 0.33, 0.67) + r * 2.2 + q.x * 0.35 - q.y * 0.25 + mirageTime * 0.03)));

    half3 lit = color * half(1.0 - 0.62 * smoothstep(0.62, 0.985, r));
    lit += half3(0.50, 0.64, 0.95) * half(rim * 0.42);
    lit += film * half(rim * 0.36);
    lit += half3(1.0, 0.97, 0.90) * half(softbox(n, key, float2(0.20, 0.27)) * 0.50 * (0.55 - q.y * 0.6));
    lit += half3(0.72, 0.82, 1.0) * half(softbox(n, normalize(float3(0.70, 0.46, 0.50)), float2(0.07, 0.22)) * 0.26);
    lit += half3(1.0, 0.85, 0.62) * half(pow(max(0.0, dot(normalize(float3(q.x, q.y, 0.35)), normalize(float3(0.1, 1.0, 0.2)))), 14.0) * rim * 0.9);
    color = mix(color, lit, half(glass));

    float cover = 1.0 - smoothstep(1.0 - edge, 1.0 + edge, r);
    return half4(clamp(color, 0.0, 1.0), 1.0) * half(cover);
}
"""
