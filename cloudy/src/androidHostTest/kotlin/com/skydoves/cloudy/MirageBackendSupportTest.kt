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

import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.MiragePipelineBuilder
import com.skydoves.cloudy.internal.MirageProgramCache
import com.skydoves.cloudy.internal.createBackendProgram
import com.skydoves.cloudy.internal.pipelineRenders
import com.skydoves.cloudy.internal.skippedStages
import com.skydoves.cloudy.internal.warnSkippedStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/** Which shaders the bands without a runtime shader accept. Declined ones pass the content through. */
@RunWith(RobolectricTestRunner::class)
internal class MirageBackendSupportTest {

  private class OverlayContent : ShaderUniforms() {
    @Suppress("unused")
    val content by texture()
  }

  @Test
  @Config(sdk = [30])
  fun `an overlay with a child named content cannot borrow an image filter backend`() {
    val body = "half4 main(float2 p) { return half4(0.125, 0, 0, 1); }"
    val filter = MirageShader.imageFilter("filter", { object : ShaderUniforms() {} }, body)
    val overlay = MirageShader.generate("overlay", ::OverlayContent, body)
    val generated = MirageCompiler.compile(filter, Dialect.GlslEs)
    val other = MirageCompiler.compile(overlay, Dialect.GlslEs)
    assertEquals(generated.source, other.source)
    assertFalse(generated.isRaw)
    assertFalse(other.isRaw)
    assertNull(MirageProgramCache.obtain(overlay, Dialect.GlslEs))
    assertNotNull(MirageProgramCache.obtain(filter, Dialect.GlslEs))
    assertNull(MirageProgramCache.obtain(overlay, Dialect.GlslEs))
  }

  private class MaskUniforms : ShaderUniforms() {
    @Suppress("unused")
    val mask by texture()
  }

  private fun <P : ShaderUniforms> kernel(uniforms: () -> P, kernel: String) =
    MirageShader.colorFilter("test", uniforms, agsl = kernel, sksl = kernel)

  private fun programOf(shader: MirageShader<*>) =
    createBackendProgram(MirageCompiler.compile(shader, Dialect.Agsl))

  @Test
  @Config(sdk = [30])
  fun `GLES declines a shader with a texture child`() {
    val masked = "half4 kernel(float2 p, half4 src) { return src * mask.eval(p).a; }"
    assertNull(programOf(kernel(::MaskUniforms, masked)))
    assertNotNull(programOf(TestShaders.Duotone))
  }

  @Test
  @Config(sdk = [30])
  fun `a cached image filter cannot enable its raw copy on GLES`() {
    val shader = MirageShader.imageFilter(
      "original",
      ::DuotoneTestUniforms,
      "half4 main(float2 p) { return content.eval(p); }",
    )
    val source = MirageCompiler.compile(shader, Dialect.Agsl).source
    val raw = MirageShader.raw("copy", ::DuotoneTestUniforms, source)
    assertNull(MirageProgramCache.obtain(raw, Dialect.Agsl))
    assertNotNull(MirageProgramCache.obtain(shader, Dialect.Agsl))
    assertNull(MirageProgramCache.obtain(raw, Dialect.Agsl))
  }

  /** The matrix runs without a program, so another shader with the same kernel cannot pick it up. */
  @Test
  @Config(sdk = [28, 30])
  fun `only a shader with a color matrix draws the content in place`() {
    fun drawsContent(shader: FilterShader<*>) =
      pipelineRenders(MiragePipelineBuilder().apply { filter(shader) }.stages)

    val invert = "half4 kernel(float2 p, half4 src) { return half4(src.a - src.rgb, src.a); }"
    assertTrue(drawsContent(TestShaders.Duotone))
    assertFalse(drawsContent(kernel(::DuotoneTestUniforms, invert)))
    assertFalse(drawsContent(kernel(::DuotoneTestUniforms, TestShaders.Duotone.agsl)))
    assertFalse(drawsContent(TestShaders.ThinFilm))
  }

  /** Attaches a node with [shaders] and returns what it logged about the ones with [name] in it. */
  private fun warningsOf(name: String, overSky: Boolean, vararg shaders: FilterShader<*>): Int {
    fun count() = ShadowLog.getLogsForTag("Mirage").count { "'$name'" in it.msg }
    val before = count()
    val stages = MiragePipelineBuilder().apply { shaders.forEach { filter(it) } }.stages
    repeat(2) { skippedStages(stages, overSky).forEach { warnSkippedStage(it, overSky) } }
    return count() - before
  }

  private fun named(name: String) = MirageShader.colorFilter(
    name,
    ::DuotoneTestUniforms,
    agsl = "half4 kernel(float2 p, half4 src) { return src; }",
  )

  @Test
  @Config(sdk = [28])
  fun `Android 9 warns once about a filter without a color matrix`() {
    assertEquals(1, warningsOf("a", overSky = true, named("a"), TestShaders.Duotone))
    assertEquals(0, warningsOf("duotone", overSky = false, TestShaders.Duotone))
  }

  @Test
  @Config(sdk = [30])
  fun `Android 11 warns once about every filter after the first over a sky`() {
    assertEquals(0, warningsOf("b", overSky = true, named("b"), named("c")))
    assertEquals(1, warningsOf("e", overSky = true, named("d"), named("e")))
  }

  @Test
  @Config(sdk = [30])
  fun `Android 11 warns once about a filter that cannot draw the content`() {
    assertEquals(1, warningsOf("f", overSky = false, named("f"), TestShaders.Duotone))
  }

  @Test
  @Config(sdk = [34])
  fun `Android 14 skips nothing`() {
    assertEquals(0, warningsOf("g", overSky = true, named("g"), named("h")))
  }
}
