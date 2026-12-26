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

import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageProgramCache
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldNotBe
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface
import kotlin.math.sqrt

private const val RASTER = 96

/**
 * Rasterizes [RainyWindowShader.RainyWindow] at a small and a large `mirageTime`.
 *
 * fp32 `sin()` range reduction decays on some GPUs (notably Adreno) once its argument grows, which would
 * collapse the droplet field after a long run. Raster skiko does not reproduce that decay, so this checks
 * the kernel's own invariants instead: the output is lit, keeps spatial variation, stays opaque, and
 * still animates.
 */
internal class RainyWindowRasterTest :
  FunSpec({

    val source = MirageProgramCache.obtain(RainyWindowShader.RainyWindow, Dialect.Sksl)
      .shouldNotBeNull().compiled.source

    test(
      "RainyWindow compiles and rasterizes sane pixels at a small and a large mirageTime",
    ) {
      val early = rasterizeRain(source, time = 0f)
      val late = rasterizeRain(source, time = 3599f)

      // Non-black: the blurred background dominates most pixels, so the mean luma must be well above 0.
      meanLuma(early).shouldBeGreaterThan(20.0)
      meanLuma(late).shouldBeGreaterThan(20.0)

      // Real spatial variation at both times: a collapsed/degenerate hash would flood the frame with
      // one refracted value or transparent black, killing the stddev. The content is a diagonal
      // gradient, so even the pure-blur baseline has a healthy spread; assert we keep it.
      lumaStdDev(early).shouldBeGreaterThan(15.0)
      lumaStdDev(late).shouldBeGreaterThan(15.0)

      // No NaN-ish collapse: every pixel is a finite byte in a PREMUL buffer (readPixels already yields
      // bytes, but guard the alpha channel is fully opaque so no transparent-black bled in).
      minAlpha(early) shouldNotBe 0
      minAlpha(late) shouldNotBe 0

      // The drops drift with mirageTime, so the two frames must differ. A field that collapsed at large
      // time would look frozen/degenerate and this delta would vanish or spike into pure noise; a
      // healthy animated field gives a modest, bounded delta.
      val delta = meanAbsDiff(early, late)
      delta.shouldBeGreaterThan(0.2)
      delta.shouldBeLessThan(80.0)
    }
  })

/** Rasterizes the shader's compiled [source] over a gradient at [time], with a dry (unwiped) mask. */
private fun rasterizeRain(source: String, time: Float): ByteArray {
  val builder = RuntimeShaderBuilder(RuntimeEffect.makeForShader(source))
  builder.uniform("mirageResolution", RASTER.toFloat(), RASTER.toFloat())
  builder.uniform("mirageTime", time)
  builder.uniform("maskSize", 256f)
  builder.uniform("introProgress", 1f)
  builder.uniform("rainAmount", 0.6f)
  builder.uniform("blurRadius", 9f)
  builder.uniform("fogAmount", 1f)
  builder.uniform("hazeStrength", 0.55f)
  builder.uniform("dropScale", 1f)
  builder.child("wipeMask", Shader.makeColor(0xFF000000.toInt()))
  builder.child("content", contentShader())
  return rasterize(builder.makeShader())
}

/** A deterministic opaque diagonal gradient, so the sharp/blur taps sample real spatial variation. */
private fun contentShader(): Shader = RuntimeEffect.makeForShader(
  """
  half4 main(float2 xy) {
    float2 uv = xy / float2($RASTER.0, $RASTER.0);
    return half4(half(uv.x), half(uv.y), half(1.0 - uv.x), 1.0);
  }
  """.trimIndent(),
).let { RuntimeShaderBuilder(it).makeShader() }

/** Draws [shader] over an opaque raster and returns its RGBA_8888 bytes. */
private fun rasterize(shader: Shader): ByteArray {
  val info = ImageInfo(RASTER, RASTER, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
  val surface = Surface.makeRaster(info)
  val canvas: Canvas = surface.canvas
  canvas.drawPaint(Paint().apply { this.shader = shader })

  val bitmap = Bitmap().apply { allocPixels(info) }
  surface.readPixels(bitmap, 0, 0)
  return bitmap.readPixels() ?: error("readPixels returned null")
}

private fun luma(argb: ByteArray, i: Int): Double {
  val r = argb[i].toInt() and 0xFF
  val g = argb[i + 1].toInt() and 0xFF
  val b = argb[i + 2].toInt() and 0xFF
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

private fun meanLuma(argb: ByteArray): Double {
  var sum = 0.0
  var n = 0
  var i = 0
  while (i < argb.size) {
    sum += luma(argb, i)
    n++
    i += 4
  }
  return sum / n
}

private fun lumaStdDev(argb: ByteArray): Double {
  val mean = meanLuma(argb)
  var sum = 0.0
  var n = 0
  var i = 0
  while (i < argb.size) {
    val d = luma(argb, i) - mean
    sum += d * d
    n++
    i += 4
  }
  return sqrt(sum / n)
}

private fun minAlpha(argb: ByteArray): Int {
  var m = 255
  var i = 3
  while (i < argb.size) {
    val a = argb[i].toInt() and 0xFF
    if (a < m) m = a
    i += 4
  }
  return m
}

/** Mean absolute per-byte difference between two equally sized RGBA buffers (0..255 scale). */
private fun meanAbsDiff(a: ByteArray, b: ByteArray): Double {
  require(a.size == b.size) { "buffers differ in size: ${a.size} vs ${b.size}" }
  var sum = 0L
  for (i in a.indices) sum += kotlin.math.abs((a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF))
  return sum.toDouble() / a.size
}
