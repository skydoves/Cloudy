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
@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy.edsl

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageProgramCache
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.nulls.shouldNotBeNull
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Shader
import kotlin.math.abs

private const val RASTER = 64

/**
 * Raster parity for a kernel that uses the wide end of the eDSL at once: nested helpers of one, two and
 * five parameters, helper bodies with mutable locals, four taps of a texture child, the standard
 * uniforms, and a content blur inside an [If].
 *
 * The shader was written for this test. [PANE_SKSL] states the same math by hand, so a difference in the
 * pixels is a fault in tracing or emitting, not in the look.
 */
internal class MirageEdslHelpersAndTextureTest :
  FunSpec({

    val source = MirageProgramCache.obtain(Pane, Dialect.Sksl).shouldNotBeNull().compiled.source
    val traced = rasterize(paneShader(source), RASTER)

    test("nested helpers, mutable locals and texture taps rasterize like the hand-written kernel") {
      val byHand = rasterize(paneShader(PANE_SKSL), RASTER)
      // The largest single difference, because a mean hides a fault that touches few pixels.
      traced.indices.maxOf { abs((traced[it].toInt() and 0xFF) - (byHand[it].toInt() and 0xFF)) }
        .shouldBeLessThanOrEqual(2)
    }

    test("the helpers and the texture both reach the pixels") {
      // Without this, parity could hold on a kernel whose helpers or taps cancel out.
      meanAbsDiff(traced, rasterize(paneShader(source, time = 4f), RASTER))
        .shouldBeGreaterThan(1.0)
      meanAbsDiff(traced, rasterize(paneShader(source, mask = "0.0"), RASTER))
        .shouldBeGreaterThan(1.0)
    }
  })

private class PaneUniforms : ShaderUniforms() {
  val mask by texture()
  val maskSize by uniform(16f)
  val weight by uniform(0.7f)
  val tintAmount by uniform(0.4f)
}

/** One expression, no locals. */
private val lanes by shaderFunction(Float1Type, Float3Type) { t ->
  val v = float3(t, t + 0.25f, t * 0.5f)
  fract(v * (v.yzx + 0.1f) + t)
}

private val ramp by shaderFunction(Float1Type, Float1Type, Float1Type) { edge, t ->
  smoothstep(float1(0f), edge, t) * (1f - t)
}

/** Reassigns `p` and `y` after `cell` and `before` have read them, so those two must keep the old value. */
private val bands by shaderFunction(Float2Type, Float1Type, Float2Type) { uv, t ->
  var p by local(uv * 4f)
  val cell by local(floor(p))
  p = fract(p) - 0.5f
  var y by local(p.y)
  val before by local(abs(y))
  y = y + sin(cell.x + t) * 0.2f
  y = y * 0.8f
  val lane = lanes(cell.x * 0.37f + cell.y * 0.11f)
  val d = length((float2(p.x, y) - lane.xy * 0.3f) * float2(1f, 2f).yx)
  float2(ramp(float1(0.6f), clamp(d, 0f, 1f)) * (lane.y + lane.z), sqrt(before))
}

private val field by shaderFunction(
  Float2Type,
  Float1Type,
  Float1Type,
  Float1Type,
  Float1Type,
  Float2Type,
) { uv, t, near, far, limit ->
  val one = bands(uv, t) * near
  val two = bands(uv * 1.7f, t) * far
  var sum by local(one.x + two.x)
  sum = smoothstep(float1(0f), limit, sum)
  float2(sum, max(one.y, two.y))
}

private val Pane = MirageShader.composite("pane", ::PaneUniforms) { xy ->
  val res = mirageResolution
  val uv = (xy - 0.5f * res) / max(res.y, 1f)
  val t = mod(mirageTime, 10f) * 0.9f

  val lo = float2(0.5f, 0.5f)
  val hi = float2(maskSize - 0.5f, maskSize - 0.5f)
  val at = clamp(xy / max(res, float2(1f, 1f)), 0f, 1f) * maskSize - 0.5f
  val corner = floor(at) + 0.5f
  val f = fract(at)
  val m00 = clamp(float1(mask.eval(clamp(corner, lo, hi)).r), 0f, 1f)
  val m10 = clamp(float1(mask.eval(clamp(corner + float2(1f, 0f), lo, hi)).r), 0f, 1f)
  val m01 = clamp(float1(mask.eval(clamp(corner + float2(0f, 1f), lo, hi)).r), 0f, 1f)
  val m11 = clamp(float1(mask.eval(clamp(corner + float2(1f, 1f), lo, hi)).r), 0f, 1f)
  val covered = mix(mix(m00, m10, f.x), mix(m01, m11, f.x), f.y)

  val far = weight * 0.5f
  val here = field(uv, t, weight, far, float1(0.8f))
  val below = field(uv + float2(0.02f, 0f).yx, t, weight, far, float1(0.8f))
  val raw = float2(below.x - here.x, -here.y) * res * 0.2f
  val len = length(raw)
  val shift = raw * (min(len, 9f) / max(len, 1e-3f))

  var strength by local(mix(0.2f, 0.9f, here.x))
  strength = strength * (1f - covered)

  val tap = clamp(xy + shift, lo, res - 0.5f)
  val sharp = sampleContent(tap)
  var pixel by local(sharp)
  If(strength greaterThan 0.1f) {
    val sum = sharp +
      sampleContent(clamp(tap + float2(-9f, 0f), lo, res - 0.5f)) +
      sampleContent(clamp(tap + float2(0f, 9f), lo, res - 0.5f))
    pixel = mix(sharp, sum * half(1f / 3f), half(strength))
  }
  val tinted = mix(pixel.rgb, half3(0.2f, 0.5f, 0.9f), half(strength) * half(tintAmount))
  half4(tinted, max(pixel.a, 0.5f))
}

private const val PANE_SKSL = """
uniform float2 mirageResolution;
uniform float mirageTime;
uniform shader content;
uniform shader mask;
uniform float maskSize;
uniform float weight;
uniform float tintAmount;

float3 lanes(float t) {
    float3 v = float3(t, t + 0.25, t * 0.5);
    return fract(v * (v.yzx + 0.1) + t);
}

float ramp(float edge, float t) { return smoothstep(0.0, edge, t) * (1.0 - t); }

float2 bands(float2 uv, float t) {
    float2 p = uv * 4.0;
    float2 cell = floor(p);
    p = fract(p) - 0.5;
    float y = p.y;
    float before = abs(y);
    y += sin(cell.x + t) * 0.2;
    y *= 0.8;
    float3 lane = lanes(cell.x * 0.37 + cell.y * 0.11);
    float d = length((float2(p.x, y) - lane.xy * 0.3) * float2(2.0, 1.0));
    return float2(ramp(0.6, clamp(d, 0.0, 1.0)) * (lane.y + lane.z), sqrt(before));
}

float2 field(float2 uv, float t, float near, float far, float limit) {
    float2 one = bands(uv, t) * near;
    float2 two = bands(uv * 1.7, t) * far;
    return float2(smoothstep(0.0, limit, one.x + two.x), max(one.y, two.y));
}

float maskAt(float2 texel) {
    return clamp(float(mask.eval(clamp(texel, float2(0.5), float2(maskSize - 0.5))).r), 0.0, 1.0);
}

half4 main(float2 xy) {
    float2 res = mirageResolution;
    float2 uv = (xy - 0.5 * res) / max(res.y, 1.0);
    float t = mod(mirageTime, 10.0) * 0.9;

    float2 at = clamp(xy / max(res, float2(1.0)), 0.0, 1.0) * maskSize - 0.5;
    float2 corner = floor(at) + 0.5;
    float2 f = fract(at);
    float top = mix(maskAt(corner), maskAt(corner + float2(1.0, 0.0)), f.x);
    float bottom = mix(maskAt(corner + float2(0.0, 1.0)), maskAt(corner + float2(1.0, 1.0)), f.x);
    float covered = mix(top, bottom, f.y);

    float2 here = field(uv, t, weight, weight * 0.5, 0.8);
    float2 below = field(uv + float2(0.0, 0.02), t, weight, weight * 0.5, 0.8);
    float2 shift = float2(below.x - here.x, -here.y) * res * 0.2;
    float len = length(shift);
    shift *= min(len, 9.0) / max(len, 1e-3);

    float strength = mix(0.2, 0.9, here.x) * (1.0 - covered);

    float2 tap = clamp(xy + shift, float2(0.5), res - 0.5);
    half4 sharp = content.eval(tap);
    half4 pixel = sharp;
    if (strength > 0.1) {
        half4 sum = sharp;
        sum += content.eval(clamp(tap + float2(-9.0, 0.0), float2(0.5), res - 0.5));
        sum += content.eval(clamp(tap + float2(0.0, 9.0), float2(0.5), res - 0.5));
        pixel = mix(sharp, sum / 3.0, half(strength));
    }
    pixel.rgb = mix(pixel.rgb, half3(0.2, 0.5, 0.9), half(strength * tintAmount));
    return half4(pixel.rgb, max(pixel.a, 0.5));
}
"""

/** Binds [source] over a gradient. [mask] is the SkSL expression each mask texel takes. */
private fun paneShader(
  source: String,
  time: Float = 1.75f,
  mask: String = "step(20.0, xy.x + xy.y)",
): Shader = RuntimeShaderBuilder(RuntimeEffect.makeForShader(source)).apply {
  uniform("mirageResolution", RASTER.toFloat(), RASTER.toFloat())
  uniform("mirageTime", time)
  uniform("maskSize", 16f)
  uniform("weight", 0.7f)
  uniform("tintAmount", 0.4f)
  child(
    "content",
    childShader(
      "half4(half(xy.x / $RASTER.0), half(xy.y / $RASTER.0), half(1.0 - xy.x / $RASTER.0), 1.0)",
    ),
  )
  child("mask", childShader("half4(half($mask))"))
}.makeShader()

private fun childShader(color: String): Shader = RuntimeShaderBuilder(
  RuntimeEffect.makeForShader("half4 main(float2 xy) { return $color; }"),
).makeShader()
