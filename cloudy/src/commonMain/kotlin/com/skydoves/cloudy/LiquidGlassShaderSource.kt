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
package com.skydoves.cloudy

/**
 * Cloudy's Liquid Glass shader implementation for creating realistic glass lens distortion effects.
 *
 * This GPU shader provides an interactive liquid glass visualization featuring:
 * - Smooth-cornered rectangular lens geometry with configurable radius
 * - Physically-inspired light bending through curved glass surfaces
 * - RGB wavelength separation for prismatic color fringing
 * - Real-time color manipulation (vibrancy, intensity, overlay)
 * - Specular rim highlights with directional illumination
 * - Sub-pixel edge smoothing for crisp boundaries
 *
 * Pair with [Modifier.cloudy] for combined blur + glass aesthetics.
 *
 * Supports AGSL (Android 13+) and SKSL (Skia-based platforms).
 */
public object LiquidGlassShaderSource {

  /**
   * AGSL shader for Android RuntimeShader (API 33+).
   */
  public const val AGSL: String = """
uniform float2 resolution;
uniform float2 lensCenter;
uniform float2 lensSize;
uniform float cornerRadius;
uniform float refraction;     // refractionHeight: band width (fraction of minHalf)
uniform float zoom;
uniform float curve;          // refractionAmount: edge displacement (fraction of minHalf)
uniform float dispersion;
uniform float saturation;
uniform float contrast;
uniform float4 tint;
uniform float edge;           // 0 turns the specular highlight off
uniform float2 lightDir;
uniform float specStrength;
uniform float specPower;
uniform float specRimMix;     // body<->rim crossfade
uniform float specWidthPx;    // rimWidth: rim band width (px)
uniform float specLightZ;
uniform float specDomeFrac;
uniform float specBodyPower;
uniform float specBodyGain;
uniform float specFocalK;      // focal-pool offset toward light (fraction of minHalf)
uniform float specPoolFrac;    // focal-pool radius (fraction of minHalf)
uniform float specPoolGain;    // focal-pool peak scale
uniform shader content;

const float SMOOTH_EDGE_PX = 1.5;

// Signed distance to a box with rounded corners
// Negative = inside, Positive = outside, Zero = on boundary
float boxRoundedSDF(float2 p, float2 halfDim, float r) {
    float2 d = abs(p) - halfDim + float2(r);
    float exterior = length(max(d, 0.0));
    float interior = min(max(d.x, d.y), 0.0);
    return exterior + interior - r;
}

// Outward-facing direction for an effect that fades out `band` px inward from the lens edge.
// The SDF gradient flips where two edges are equally near. Rounding the corners by at least `band`
// moves that crease to where the effect has faded out. Past the center it cannot move, so the
// direction shrinks to zero there instead.
float2 lensNormalDirection(float2 p, float2 halfDim, float r, float band) {
    float minHalf = min(halfDim.x, halfDim.y);
    float2 s = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
    float2 d = max(abs(p) - halfDim + float2(min(max(r, band), minHalf)), 0.0);
    return s * d / max(length(d), clamp(band - minHalf, 1.0e-4, minHalf));
}

// Refraction direction scaled by its strength: 1 at the lens edge, 0 from `band` px inward.
float2 refractionBend(float2 p, float2 halfDim, float r, float sdf, float band) {
    float curvature = 1.0 - clamp(-sdf / band, 0.0, 1.0);
    float bend = 1.0 - sqrt(1.0 - curvature * curvature);
    float2 rounded = bend * lensNormalDirection(p, halfDim, r, band);
    if (r >= band) {
        return rounded;
    }

    // Around a sharper corner that direction squeezes the content into a wedge, so approach bending
    // each axis on its own as the corner gets square.
    float2 curvatures = 1.0 - clamp((halfDim - abs(p)) / band, 0.0, 1.0);
    float2 square = p / max(abs(p), clamp(float2(band) - halfDim, float2(1.0e-4), halfDim))
        * (1.0 - sqrt(1.0 - curvatures * curvatures));
    return mix(square, rounded, r / band);
}

// Perceptual brightness (ITU-R BT.709 standard)
float toBrightness(half3 c) {
    return dot(c, half3(0.2126, 0.7152, 0.0722));
}

// Color processing: vibrancy, intensity adjustment, and color overlay
half3 processColor(half3 src, float vibrancy, float intensity, float4 overlay) {
    float mono = toBrightness(src);
    half3 vibrant = half3(clamp(mix(half3(mono), src, vibrancy), 0.0, 1.0));
    half3 adjusted = half3(clamp((vibrant - 0.5) * intensity + 0.5, 0.0, 1.0));
    return mix(adjusted, half3(overlay.rgb), overlay.a);
}

// Transform sample coordinates only; SDF, normals, and lighting stay in lens space.
float2 zoomSample(float2 xy) {
    return zoom == 1.0 ? xy : lensCenter + (xy - lensCenter) / zoom;
}

half4 main(float2 xy) {
    float2 halfDim = lensSize * 0.5;
    float r = min(cornerRadius, min(halfDim.x, halfDim.y));

    float2 p = xy - lensCenter;
    float sdf = boxRoundedSDF(p, halfDim, r);

    // Skip pixels outside the lens boundary
    if (sdf > SMOOTH_EDGE_PX) {
        return content.eval(xy);
    }

    // Compute refracted sample position
    float2 sampleXY = xy;
    if (refraction > 0.0 && curve > 0.0) {
        float minDim = min(halfDim.x, halfDim.y);
        sampleXY = xy - curve * minDim * refractionBend(p, halfDim, r, sdf, minDim * refraction);
    }

    // RGB channel separation for prismatic effect
    half4 pixel;
    if (dispersion > 0.0) {
        float2 normP = p / halfDim;
        float2 shift = dispersion * normP * normP * normP * min(halfDim.x, halfDim.y) * 0.1;

        float2 xyR = zoomSample(sampleXY - shift);
        float2 xyG = zoomSample(sampleXY);
        float2 xyB = zoomSample(sampleXY + shift);

        float sdfR = boxRoundedSDF(xyR - lensCenter, halfDim, r);
        float sdfB = boxRoundedSDF(xyB - lensCenter, halfDim, r);

        half4 gVal = content.eval(xyG);
        half4 rVal = (sdfR <= 0.0) ? content.eval(xyR) : gVal;
        half4 bVal = (sdfB <= 0.0) ? content.eval(xyB) : gVal;

        pixel = half4(rVal.r, gVal.g, bVal.b, gVal.a);
    } else {
        pixel = content.eval(zoomSample(sampleXY));
    }

    // Preserve the legacy transparent-sample fallback only when magnification is off.
    if (zoom == 1.0 && pixel.a <= 0.0) {
        pixel = content.eval(xy);
    }

    pixel.rgb = processColor(pixel.rgb, saturation, contrast, tint);

    // Specular highlight: 4 terms — focal pool (dual-axis moving hotspot) + body sheen + Blinn rim
    // glint + back-rim fill. The gate also tests specStrength, so NoSpecular is bit-exact off.
    if (edge > 0.0 && specStrength > 0.0) {
        float2 lightVec = normalize(lightDir);

        // Fake-3D surface normal from the rounded-rect bevel, for the rim terms only.
        float minHalf = min(halfDim.x, halfDim.y);
        float bevelPx = max(minHalf * specDomeFrac, 1.0);
        float depthIn = max(-sdf, 0.0);
        float t       = clamp(depthIn / bevelPx, 0.0, 1.0);
        float n_cos   = 1.0 - t;
        float n_sin   = sqrt(max(1.0 - n_cos * n_cos, 0.0));      // float, not half: cancellation near n_cos~1
        float2 rimDir = lensNormalDirection(p, halfDim, r, specWidthPx);
        float3 N      = normalize(float3(rimDir * n_cos, n_sin + 1.0e-3));

        // The body covers the center, so its normal comes from a smooth dome instead of the SDF. The
        // exponents give both axes the same slope at the edge and keep the middle of a long lens flat.
        float2 q     = abs(p) / halfDim;
        float2 s     = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
        float2 slope = s * float2(pow(q.x, halfDim.x / minHalf), pow(q.y, halfDim.y / minHalf));
        float3 bodyN = normalize(float3(slope / max(specDomeFrac, 1.0e-2), 1.0));

        float3 L = normalize(float3(lightVec, specLightZ));
        float3 V = float3(0.0, 0.0, 1.0);

        // Moving focal hotspot: offset toward lightVec so the bright pool tracks tilt on both axes
        // (pitch=vertical, roll=horizontal). inside masks it off past the rim.
        float2 focal     = lightVec * (minHalf * specFocalK);
        float  poolR     = max(minHalf * specPoolFrac, 1.0);      // guard against zero-width smoothstep
        float  poolD     = length(p - focal);
        float  pool      = 1.0 - smoothstep(0.0, poolR, poolD);   // 1 at focal, 0 at rim
        float  inside    = 1.0 - smoothstep(-6.0, 0.0, sdf);
        float  focalPool = pool * pool * specStrength * specPoolGain * inside; // pool^2 = tighter core

        // Broad body sheen (gentle modeling fill). float, not half: pow bands in fp16 (applies below too).
        float ndl       = max(dot(bodyN, L), 0.0);
        float bodySheen = pow(ndl, specBodyPower) * specStrength * specBodyGain;

        // Tight Blinn rim glint, confined to the rim band. max(specWidthPx, 1.0) guards the
        // zero-width (implementation-defined hard-step) smoothstep.
        float3 H       = normalize(L + V);
        // Below 1px the band fades out instead, so a width of 0 draws no rim.
        float  rimBand = smoothstep(-max(specWidthPx, 1.0), 0.0, sdf) * clamp(specWidthPx, 0.0, 1.0);
        float  glint   = pow(max(dot(N, H), 0.0), specPower) * specStrength;
        float  rim     = glint * rimBand;

        // Back-rim fill (opposite light, rim-locked, 1/4 weight).
        float3 Lb   = normalize(float3(-lightVec, specLightZ));
        float  back  = pow(max(dot(N, Lb), 0.0), specPower) * specStrength * rimBand * 0.25;

        // Ordered dither to break 8-bit Mach banding on the body ramp. fract-bound the coord before
        // sin so the sin argument can't blow up on large lenses.
        float2 hp = fract((p / minHalf) * 0.5 + 0.5);             // bounded ~[0,1)
        float  dn = fract(sin(dot(hp, float2(12.9898, 78.233))) * 43758.5453) - 0.5;

        // Linear body<->rim crossfade: rimMix=0 pure focal pool, rimMix=1 pure rim glint (legacy look).
        float body      = focalPool + bodySheen + dn * (1.0 / 255.0) * specStrength;
        float rimMix    = clamp(specRimMix, 0.0, 1.0);
        float highlight = body * (1.0 - rimMix) + (rim + back) * rimMix;

        // Screen blend, clamped to [0,1] so it survives bright backgrounds and never exceeds 1.0.
        pixel.rgb += half3((1.0 - pixel.rgb) * clamp(highlight, 0.0, 1.0));
    }

    // Anti-aliased edge transition
    float alpha = 1.0 - smoothstep(-SMOOTH_EDGE_PX * 0.5, SMOOTH_EDGE_PX * 0.5, sdf);
    half4 bg = content.eval(xy);
    return mix(bg, pixel, alpha);
}
"""

  /**
   * SKSL shader for Skia RuntimeEffect (iOS, macOS, Desktop, WASM). The shader stays within the
   * subset both languages accept, so it is the same source as [AGSL].
   */
  public const val SKSL: String = AGSL
}
