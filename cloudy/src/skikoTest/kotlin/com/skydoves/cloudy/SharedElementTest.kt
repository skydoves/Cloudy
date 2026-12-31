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

import com.skydoves.cloudy.corpus.drawOverCorpusContent
import com.skydoves.cloudy.internal.Stage
import com.skydoves.cloudy.internal.bindUniforms
import com.skydoves.cloudy.internal.mirageElement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

private class Shade(initial: Float = 0f) : ShaderUniforms() {
  val intensity by uniform(initial)
}

internal class SharedElementTest {
  @Test
  fun libraryHandlesAreIndependentDuringNestedBinding() {
    var value = 1f
    var reads = 0
    var nested: (() -> Unit)? = null
    val shared = mirageElement(null, MirageClock.Paused, true) {
      imageFilter {
        uniformArray(1) {
          reads++
          floatArrayOf(value)
        }
        uniformArray(1) {
          nested?.invoke()
          floatArrayOf(value)
        }
        content(xy)
      }
    }
    fun stage() = shared.create().stages.single() as Stage.ProgramFilter
    val a = stage()
    val b = stage()
    assertEquals(0, reads)
    nested = {
      nested = null
      value = 0f
      checkNotNull(b.uniformsBlock).invoke(b.uniforms)
    }
    checkNotNull(a.uniformsBlock).invoke(a.uniforms)
    assertEquals(2, reads)
    assertEquals(1f, (a.uniforms.handles[0] as UniformFloatArray).value[0])
    assertEquals(0f, (b.uniforms.handles[0] as UniformFloatArray).value[0])
  }

  @Test
  fun createKeepsDeclaredDefault() = checkDefaults(false)

  @Test
  fun updateKeepsDeclaredDefault() = checkDefaults(true)

  private fun checkDefaults(update: Boolean) {
    var input = 0f
    val body = "half4 main(float2 p) { return half4(intensity, 0, 0, 1); }"
    val shader = MirageShader.imageFilter("defaults", { Shade(input) }, body)
    fun element() = mirageElement(null, MirageClock.Paused, true) { filter(shader) }
    val shared = element()
    val other = element()
    input = 1f
    assertEquals(other, shared)
    repeat(2) {
      val node = if (update) element().create().also { shared.update(it) } else shared.create()
      val stage = node.stages.single() as Stage.ProgramFilter
      val program = checkNotNull(stage.program)
      bindUniforms(program, stage.uniforms, null, 32f, 32f, 1f, 0f)
      val bitmap = drawOverCorpusContent(program.backend.builder)
      try {
        assertEquals(0xFF000000.toInt(), bitmap.getColor(0, 0))
      } finally {
        bitmap.close()
      }
    }
  }

  @Test
  fun updatingWithTheSameDeclarationReusesTheBuilder() {
    val body = "half4 main(float2 p) { return half4(intensity, 0, 0, 1); }"
    val shader = MirageShader.imageFilter("same", { Shade() }, body)
    val shared = mirageElement(null, MirageClock.Paused, true) { filter(shader) }
    val node = shared.create()
    fun builder() =
      checkNotNull((node.stages.single() as Stage.ProgramFilter).program).backend.builder
    val first = builder()
    repeat(500) {
      shared.update(node)
      assertSame(first, builder())
    }
  }

  @Test
  fun createTwoNodes() = verifySharedElement(false)

  @Test
  fun updateTwoNodes() = verifySharedElement(true)
}

internal fun verifySharedElement(update: Boolean) {
  val body = "half4 main(float2 p) { return half4(intensity, 0, 0, 1); }"
  var calls = 0
  val shader = MirageShader.imageFilter("shade", {
    calls++
    Shade()
  }, body)
  var value = 0f
  val element = mirageElement(null, MirageClock.Paused, true) {
    filter(shader) { intensity(value) }
  }
  fun stage(): Stage.ProgramFilter {
    val node = element.create()
    if (update) element.update(node)
    return node.stages.single() as Stage.ProgramFilter
  }
  val a = stage()
  val b = stage()
  for (s in listOf(a, b)) {
    bindUniforms(checkNotNull(s.program), s.uniforms, s.uniformsBlock, 32f, 32f, 1f, 0f)
    value = 1f
  }
  fun pixel(s: Stage.ProgramFilter): Int {
    val bitmap = drawOverCorpusContent(checkNotNull(s.program).backend.builder)
    return try {
      bitmap.getColor(0, 0)
    } finally {
      bitmap.close()
    }
  }
  assertEquals(0xFF000000.toInt(), pixel(a))
  assertEquals(0xFFFF0000.toInt(), pixel(b))
  assertSame(a.uniforms, b.uniforms)
  assertNotSame(a.program, b.program)
  assertEquals(1, calls)
}
