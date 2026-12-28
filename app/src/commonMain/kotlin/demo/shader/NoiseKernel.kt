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
 * Kernel text for noise. `hash1` gives each whole-numbered cell a value in 0..1, `noise2` blends the
 * cells into a smooth field, and `fbm` adds four octaves of it.
 *
 * `hash1` works on remainders of a prime. Cubing shuffles the remainders without merging any when
 * the prime leaves 2 after division by 3, and below 4096 every product stays under 2^24, where
 * 32-bit floats hold whole numbers exactly. That keeps the values even at large coordinates, at the
 * cost of repeating after 2039 cells. The offsets keep cell 0 away from remainder 0, which cubing
 * leaves in place.
 *
 * `wrap` takes the remainder nearest to zero, so the sum of two still fits and needs no `wrap` of its
 * own. It multiplies by the inverse because a division can cost much more.
 *
 * Each octave of `fbm` turns by 22.5 degrees, so that four of them spread evenly over the quarter
 * turn after which a square grid looks the same. It also shrinks the pattern by 1.9 and moves it, so
 * the octaves do not share a center.
 */
internal const val NOISE_KERNEL: String = """
const float PRIME = 2039.0;

float wrap(float n) {
    return n - PRIME * floor(n * (1.0 / PRIME) + 0.5);
}

float shuffle(float n) {
    return wrap(n * wrap(n * n));
}

float hash1(float2 cell) {
    float column = wrap(cell.x + 823.0);
    float row = wrap(cell.y + 1291.0);
    float n = shuffle(column);
    n = shuffle(n + row);
    n = shuffle(n + column);
    return fract(n * (1.0 / PRIME));
}

float noise2(float2 p) {
    float2 i = floor(p);
    float2 f = p - i;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash1(i), hash1(i + float2(1.0, 0.0)), f.x),
               mix(hash1(i + float2(0.0, 1.0)), hash1(i + float2(1.0, 1.0)), f.x), f.y);
}

float fbm(float2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise2(p);
        p = float2(p.x * 1.755 - p.y * 0.727, p.x * 0.727 + p.y * 1.755) + float2(19.0, 47.0);
        a *= 0.5;
    }
    return v;
}
"""
