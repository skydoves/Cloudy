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
import com.skydoves.cloudy.ImageFilterShader
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Kotlin/Native side of the desktop test with the same name. */
internal class MirageConcurrentTraceTest {

  private class NoUniforms : ShaderUniforms()

  private fun shifted(steps: Int, whileTracing: () -> Unit = {}): ImageFilterShader<NoUniforms> =
    MirageShader.imageFilter("shifted", ::NoUniforms) { content, xy ->
      var p by local(xy)
      whileTracing()
      repeat(steps) { p = p + float2(1f, 0f) }
      content.eval(p)
    }

  @Test
  fun aShaderBuiltOnAnotherThreadDuringATraceLeavesBothIntact() {
    lateinit var inner: ImageFilterShader<NoUniforms>
    val outer = shifted(steps = 2) {
      inner = runBlocking { async(Dispatchers.Default) { shifted(steps = 5) }.await() }
    }

    assertEquals(shifted(steps = 2).agsl, outer.agsl)
    assertEquals(shifted(steps = 5).agsl, inner.agsl)
  }

  @Test
  fun aShaderBuiltInsideAnothersBodyLeavesBothIntact() {
    lateinit var inner: ImageFilterShader<NoUniforms>
    val outer = shifted(steps = 2) { inner = shifted(steps = 5) }

    assertEquals(shifted(steps = 2).agsl, outer.agsl)
    assertEquals(shifted(steps = 5).agsl, inner.agsl)
  }
}
