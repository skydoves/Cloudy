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

package com.skydoves.cloudy

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageProgramCache
import com.skydoves.cloudy.internal.mirageElement
import com.skydoves.cloudy.internal.resetToDefaults
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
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
import kotlin.math.abs
import kotlin.math.roundToInt

private const val RASTER = 64

/**
 * Proves that the color matrix of Duotone reproduces its shader *exactly*.
 *
 * Android below API 33 draws the matrix where it cannot run the kernel. This test applies it numerically to each content
 * pixel, then compares against the *actual Duotone SKSL kernel* rasterized over the same content. If
 * the affine expansion drifted from the kernel, the per-pixel diff would blow past the rounding floor.
 *
 * The kernel runs through skiko exactly as the skiko backend does at draw time (same source, same
 * schema-default uniforms) — the only difference from the Android grade is sRGB rounding to 8-bit,
 * which is why the tolerance is 1 unit, not 0.
 */
internal class MirageColorGradeRasterTest :
  FunSpec({

    // Build a Duotone uniforms reset to defaults; the .apply receiver is the public DuotoneTestUniforms (its
    // type is never named to avoid the same-package private DuotoneTestUniforms in the compiler test).
    fun duotoneUniforms() = TestShaders.Duotone.uniformsFactory()
      .apply { resetToDefaults(this, duotoneCompiled().schema) }

    test(
      "the Duotone color matrix (schema defaults) reproduces the Duotone kernel pixel-for-pixel",
    ) {
      val uniforms = duotoneUniforms()
      val kernelPixels = renderDuotoneKernel(uniforms)
      val gradePixels =
        applyMatrix(duotoneMatrixOf(uniforms), contentPixels())

      // Max per-channel abs diff over the whole raster. Both paths operate on the same sRGB-encoded
      // 0..1 values; the only slack is the final round-to-byte, so <= 1 unit is exact reproduction.
      maxAbsDiff(kernelPixels, gradePixels).shouldBeLessThan(2)
    }

    test(
      "a per-draw uniforms override is honored (matrix tracks the current values, not defaults)",
    ) {
      // filter(Duotone){ shadow=Red; amount=0.5 } must change the grade. Render the kernel and the matrix with the SAME override and compare.
      val uniforms = duotoneUniforms().apply {
        shadow(Color.Red)
        highlight(Color.Green)
        amount(0.5f)
      }
      val kernelPixels = renderDuotoneKernel(uniforms)
      val matrix = duotoneMatrixOf(uniforms)
      maxAbsDiff(kernelPixels, applyMatrix(matrix, contentPixels())).shouldBeLessThan(2)

      // And it must differ from the default grade — proving the override actually took effect.
      val defaultGrade =
        applyMatrix(duotoneMatrixOf(duotoneUniforms()), contentPixels())
      meanAbsDiff(applyMatrix(matrix, contentPixels()), defaultGrade).shouldBeGreaterThan(1.0)
    }

    test("shaders with one kernel and different matrices are different shaders") {
      val identity: ShaderUniforms.() -> ColorMatrix = { ColorMatrix() }
      val gray: ShaderUniforms.() -> ColorMatrix = { ColorMatrix().apply { setToSaturation(0f) } }
      fun shader(matrix: ShaderUniforms.() -> ColorMatrix) =
        MirageShader.colorFilter("same", ::DuotoneTestUniforms, colorMatrix = matrix) { it }

      shader(identity) shouldBe shader(identity)
      shader(identity) shouldNotBe shader(gray)
      mirageElement(null, MirageClock.Auto, true) { filter(shader(identity)) } shouldNotBe
        mirageElement(null, MirageClock.Auto, true) { filter(shader(gray)) }
    }

    test("the matrix actually changes the content (not an accidental identity)") {
      val graded =
        applyMatrix(duotoneMatrixOf(duotoneUniforms()), contentPixels())
      meanAbsDiff(graded, contentPixels()).shouldBeGreaterThan(1.0)
    }
  })

/** The matrix that Duotone draws with for the current values of [uniforms]. */
@OptIn(ExperimentalMirage::class)
private fun duotoneMatrixOf(uniforms: DuotoneTestUniforms): FloatArray =
  TestShaders.Duotone.colorMatrix!!(uniforms).values

/** The compiled Duotone program (skiko dialect). */
@OptIn(ExperimentalMirage::class)
private fun duotoneCompiled() =
  MirageProgramCache.obtain(TestShaders.Duotone, Dialect.Sksl)!!.compiled

/** Deterministic diagonal-gradient content, opaque — the same shape the thin-film raster test uses. */
private fun contentShader(): Shader = RuntimeEffect.makeForShader(
  """
  half4 main(float2 xy) {
    float2 uv = xy / float2($RASTER.0, $RASTER.0);
    return half4(half(uv.x), half(uv.y), half(1.0 - uv.x), 1.0);
  }
  """.trimIndent(),
).let { RuntimeShaderBuilder(it).makeShader() }

/** The raw content bytes (RGBA_8888), the input both the kernel and the matrix transform. */
private fun contentPixels(): ByteArray = rasterize(contentShader())

/**
 * Rasterizes the compiled Duotone SKSL over the content binding [uniforms]'s current handle values
 * exactly as the node does — the reference the per-draw matrix must match.
 */
@OptIn(ExperimentalMirage::class)
private fun renderDuotoneKernel(uniforms: ShaderUniforms): ByteArray {
  val compiled = duotoneCompiled()
  val builder = RuntimeShaderBuilder(RuntimeEffect.makeForShader(compiled.source))
  val entries = compiled.schema.entries
  for (handle in uniforms.handles) {
    val name = entries[handle.slot].name
    when (handle) {
      is UniformColor -> {
        val c = handle.value
        builder.uniform(name, c.red, c.green, c.blue, c.alpha)
      }

      is UniformFloat -> builder.uniform(name, handle.value)

      else -> error("unexpected Duotone handle: $handle")
    }
  }
  builder.child("content", contentShader())
  return rasterize(builder.makeShader())
}

/**
 * Applies a 4x5 android-layout color matrix to RGBA_8888 [src] bytes, mirroring
 * `ColorMatrixColorFilter`: rows R,G,B,A; cols R,G,B,A,offset (offset in 0..255). Channels are read as
 * 0..255, transformed, clamped, rounded — the same arithmetic the framework filter performs.
 */
private fun applyMatrix(m: FloatArray, src: ByteArray): ByteArray {
  val out = ByteArray(src.size)
  var i = 0
  while (i < src.size) {
    val r = (src[i].toInt() and 0xFF).toFloat()
    val g = (src[i + 1].toInt() and 0xFF).toFloat()
    val b = (src[i + 2].toInt() and 0xFF).toFloat()
    val a = (src[i + 3].toInt() and 0xFF).toFloat()
    for (c in 0 until 4) {
      val row = c * 5
      val v = m[row] * r + m[row + 1] * g + m[row + 2] * b + m[row + 3] * a + m[row + 4]
      out[i + c] = v.roundToInt().coerceIn(0, 255).toByte()
    }
    i += 4
  }
  return out
}

private fun rasterize(shader: Shader): ByteArray {
  val info = ImageInfo(RASTER, RASTER, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
  val surface = Surface.makeRaster(info)
  val canvas: Canvas = surface.canvas
  canvas.drawPaint(Paint().apply { this.shader = shader })
  val bitmap = Bitmap().apply { allocPixels(info) }
  surface.readPixels(bitmap, 0, 0)
  return bitmap.readPixels() ?: error("readPixels returned null")
}

private fun maxAbsDiff(a: ByteArray, b: ByteArray): Int {
  require(a.size == b.size)
  var max = 0
  for (i in a.indices) {
    val d = abs((a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF))
    if (d > max) max = d
  }
  return max
}

private fun meanAbsDiff(a: ByteArray, b: ByteArray): Double {
  require(a.size == b.size)
  var sum = 0L
  for (i in a.indices) sum += abs((a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF))
  return sum.toDouble() / a.size
}
