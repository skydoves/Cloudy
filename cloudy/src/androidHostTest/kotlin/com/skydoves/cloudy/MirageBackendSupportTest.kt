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
import com.skydoves.cloudy.internal.createBackendProgram
import com.skydoves.cloudy.internal.pipelineRenders
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Which shaders the bands without a runtime shader accept. Declined ones pass the content through. */
@RunWith(RobolectricTestRunner::class)
internal class MirageBackendSupportTest {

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
}
