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

import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.GLES30
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.GlEnv
import com.skydoves.cloudy.internal.GlProgram
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.UniformSink
import com.skydoves.cloudy.internal.glesSourceOf
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** How [GlProgram] and its shared GL thread behave with overlapping, odd or failing renders. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
internal class GlProgramRenderTest {

  private class NoUniforms : ShaderUniforms()

  private class ArrayUniforms(size: Int) : ShaderUniforms() {
    val weights by uniform(FloatArray(size))
  }

  private class VectorUniforms : ShaderUniforms() {
    val three by uniform3(FloatArray(3))
    val four by uniform4(FloatArray(4))
  }

  /** Names that are fine in AGSL and that a GLSL ES translation could plausibly claim for itself. */
  private class PlainNameUniforms : ShaderUniforms() {
    val uResolution by uniform(0f)
    val sampleContent by uniform(0f)

    @Suppress("ktlint:standard:backing-property-naming")
    val _fragColor by uniform(0f)
  }

  /** A keyword, a reserved word and a built-in function of GLSL ES, and a name the translation adds. */
  @Suppress("ktlint:standard:backing-property-naming")
  private class GlslWordUniforms : ShaderUniforms() {
    val filter by uniform(0f)
    val smooth by uniform(0f)
    val texture by uniform3(FloatArray(3))
    val _glesResolution by uniform(0f)
  }

  private fun <P : ShaderUniforms> programOf(uniforms: () -> P, kernel: String): GlProgram {
    val shader = MirageShader.colorFilter("test", uniforms, agsl = kernel, sksl = kernel)
    val compiled = MirageCompiler.compile(shader, Dialect.GlslEs)
    return GlProgram(compiled.name, glesSourceOf(compiled))
  }

  /** Writes to a uniform, which the translation does not look for. */
  private fun programTheDriverRefuses(): GlProgram = programOf(
    ::PlainNameUniforms,
    "half4 kernel(float2 p, half4 src) { uResolution = 0.5; return src; }",
  )

  private fun GlProgram.renderBlocking(
    content: Bitmap = solid(8, 8, Color.WHITE),
    bind: UniformSink.() -> Unit = {},
  ): Bitmap? {
    val (sink, writes) = uniformSink()
    sink.bind()
    return runBlocking { render(content, writes) }
  }

  private fun passthrough() =
    programOf(::NoUniforms, "half4 kernel(float2 p, half4 src) { return src; }")

  @Test
  fun overlappingRendersOfOneSizeKeepTheirOwnResult() = assertOwnResults { 32 }

  @Test
  fun overlappingRendersOfDifferentSizesKeepTheirOwnResult() = assertOwnResults {
    16 + 8 * (it % 3)
  }

  private fun assertOwnResults(sizeOf: (Int) -> Int) {
    val program = passthrough()
    val colors = List(RENDERS) { Color.rgb(it * 4, 255 - it * 4, 128) }
    val results = runBlocking(Dispatchers.Default) {
      // Time spent queued counts against a render's timeout, so a slow machine needs short queues.
      colors.withIndex().chunked(OVERLAP).flatMap { batch ->
        batch.map { (i, color) ->
          async { program.render(solid(sizeOf(i), sizeOf(i), color), emptyList()) }
        }.awaitAll()
      }
    }
    val actual = results.map { bitmap ->
      bitmap?.let { "${it.width}:${Integer.toHexString(it.getPixel(it.width / 2, it.height / 2))}" }
    }
    val expected = colors.mapIndexed { i, color -> "${sizeOf(i)}:${Integer.toHexString(color)}" }
    val wrong = expected.indices.filter { actual[it] != expected[it] }
    assertEquals(
      "${wrong.size} of $RENDERS wrong, ${actual.count { it == null }} of them missing",
      expected,
      actual,
    )
  }

  @Test
  fun bindsShortFloatArrays() {
    for (size in 1..5) {
      val last = size - 1
      val program = programOf(
        { ArrayUniforms(size) },
        "half4 kernel(float2 p, half4 src) { return half4(weights[0], weights[$last], 0.0, 1.0); }",
      )
      val values = FloatArray(size).also {
        it[0] = 1f
        it[last] = 1f
      }
      val out = program.renderBlocking { floatArray("weights", values) }
      assertPixel("float[$size]", Color.rgb(255, 255, 0), out)
    }
  }

  @Test
  fun bindsVectors() {
    val program = programOf(
      ::VectorUniforms,
      "half4 kernel(float2 p, half4 src) { return half4(three.x, three.z, four.w, 1.0); }",
    )
    val out = program.renderBlocking {
      floatArray("three", floatArrayOf(1f, 0f, 1f))
      floatArray("four", floatArrayOf(0f, 0f, 0f, 1f))
    }
    assertPixel("float3 + float4", Color.WHITE, out)
  }

  @Test
  fun aUniformNameNeverClashesWithTheTranslation() {
    val program = programOf(
      ::PlainNameUniforms,
      "half4 kernel(float2 p, half4 src) { " +
        "return half4(uResolution, sampleContent, _fragColor, 1.0); }",
    )
    val out = program.renderBlocking {
      float("uResolution", 1f)
      float("sampleContent", 0f)
      float("_fragColor", 1f)
    }
    assertPixel("plain names", Color.MAGENTA, out)
  }

  @Test
  fun bindsUniformsNamedLikeGlslEsWords() {
    val program = programOf(
      ::GlslWordUniforms,
      "half4 kernel(float2 p, half4 src) { return half4(filter, smooth, texture[0], _glesResolution); }",
    )
    val out = program.renderBlocking {
      float("filter", 1f)
      float("smooth", 0f)
      floatArray("texture", floatArrayOf(1f, 0f, 0f))
      float("_glesResolution", 1f)
    }
    assertPixel("GLSL ES words", Color.MAGENTA, out)
  }

  @Test
  fun aFailedRenderLeavesTheNextOneWorking() {
    val good = passthrough()
    assertPixel("before", Color.WHITE, good.renderBlocking())

    val broken = programTheDriverRefuses()
    repeat(3) { assertNull(broken.renderBlocking()) }
    assertTrue(broken.isRefused)
    // A render that asks the driver suspends to reach the GL thread.
    runBlocking {
      val again = async(start = CoroutineStart.UNDISPATCHED) {
        broken.render(solid(8, 8, Color.WHITE), emptyList())
      }
      assertTrue("the driver is asked again", again.isCompleted)
    }
    assertPixel("after a compile failure", Color.WHITE, good.renderBlocking())

    // Larger than any GPU surface, so the render target itself cannot be used.
    val oversized = solid(1, 100_000, Color.WHITE)
    runBlocking { good.render(oversized, emptyList()) }
    assertPixel("after an unusable target", Color.WHITE, good.renderBlocking())

    val fresh = passthrough()
    runBlocking { fresh.render(oversized, emptyList()) }
    assertPixel("first tried on an unusable target", Color.WHITE, fresh.renderBlocking())
  }

  @Test
  fun aFailedCompileLeavesNoGlObjectsBehind() {
    fun renderBroken() = programTheDriverRefuses().renderBlocking()
    renderBroken()
    val before = liveShaderObjects()
    repeat(5) { renderBroken() }
    assertEquals(before, liveShaderObjects())
  }

  /** Counts the shaders and programs alive in the shared context. */
  private fun liveShaderObjects(): Int {
    var count = 0
    val probe = runBlocking {
      GlEnv.render(1, 1) {
        count = (1..MAX_GL_NAME).count { GLES30.glIsShader(it) || GLES30.glIsProgram(it) }
      }
    }
    assertNotNull("the counting render failed", probe)
    return count
  }

  /** Compose rasterizes a layer into a hardware bitmap from API 28 on, so this is what a backdrop is. */
  @Test
  fun samplesAHardwareBitmap() {
    val content = solid(8, 8, Color.GREEN).copy(Bitmap.Config.HARDWARE, false)
    assertPixel("hardware", Color.GREEN, passthrough().renderBlocking(content))
  }

  private fun assertPixel(label: String, expected: Int, actual: Bitmap?) {
    assertNotNull("$label: no result", actual)
    assertEquals(label, Integer.toHexString(expected), Integer.toHexString(actual!!.getPixel(4, 4)))
  }

  private fun solid(width: Int, height: Int, color: Int): Bitmap =
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

  private companion object {
    const val RENDERS = 48
    const val OVERLAP = 12
    const val MAX_GL_NAME = 2_000
  }
}
