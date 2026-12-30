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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class ArrayDeclarationTest {
  private class Weights(val input: FloatArray) : ShaderUniforms() {
    val weights by uniform(input)
    val alias = weights
    val scratch = FloatArray(input.size)

    init {
      require(alias.size == input.size)
    }
  }

  @Test fun lengthErrorKeepsThePreviousValueAndExplainsMigration() {
    val h = Weights(floatArrayOf(0f, 1f)).alias
    for (size in listOf(1, 3)) {
      val failure = assertFailsWith<IllegalArgumentException> { h(FloatArray(size)) }
      val message = checkNotNull(failure.message)
      assertTrue("size 2, was $size" in message)
      assertTrue("snapshotUniforms" in message)
      assertContentEquals(floatArrayOf(0f, 1f), h.value)
    }
  }

  @Test fun reuseDoesNotReadNewConstructorInput() {
    for (update in listOf(false, true)) {
      var input = floatArrayOf(0f, 0f)
      var calls = 0
      val shader = MirageShader.imageFilter(
        "legacy",
        {
          check(++calls == 1)
          Weights(input).also { input.copyInto(it.scratch) }
        },
        "half4 main(float2 p){return half4(weights[1],0,0,1);}",
      )
      val shared = mirageElement(null, MirageClock.Paused, true) {
        filter(shader) { alias(scratch) }
      }
      val blank = mirageElement(null, MirageClock.Paused, true) {}
      for (length in listOf(2, 3, 1)) {
        input = FloatArray(length) { 1f }
        val node = if (update) blank.create().also { shared.update(it) } else shared.create()
        val stage = node.stages.single() as Stage.ProgramFilter
        val program = checkNotNull(stage.program)
        bindUniforms(program, stage.uniforms, stage.uniformsBlock, 1f, 1f, 1f, 0f)
        val bitmap = drawOverCorpusContent(program.backend.builder)
        try {
          assertEquals(0xFF000000.toInt(), bitmap.getColor(0, 0))
        } finally {
          bitmap.close()
        }
      }
      assertEquals(1, calls)
    }
  }

  @Test fun rejectsEmptyInput() {
    assertFailsWith<IllegalArgumentException> { snapshotUniforms(floatArrayOf(), ::Weights) }
  }

  @Test fun longerFactoryArray() = verify(2, 3)

  @Test fun shorterFactoryArray() = verify(3, 2)

  @Test fun changedFactoryValues() = verify(2, 2)

  private fun verify(initial: Int, later: Int) {
    for (update in listOf(false, true)) {
      val declared = FloatArray(initial) { it.toFloat() }
      var input = declared.copyOf()
      val make = snapshotUniforms(input, ::Weights)
      input.fill(-1f)
      make().input.fill(-2f)
      val shader = MirageShader.imageFilter(
        "weights",
        make,
        "half4 main(float2 p){return half4(weights[${initial - 1}],0,0,1);}",
      )
      fun element() = mirageElement(null, MirageClock.Paused, true) { filter(shader) }
      val shared = element()
      input = FloatArray(later) { 1f }
      val next = snapshotUniforms(input, ::Weights)
      assertContentEquals(input, next().weights.value)
      assertEquals(initial, make().weights.size)
      fun stage(): Stage.ProgramFilter {
        val node = if (update) element().create().also { shared.update(it) } else shared.create()
        return node.stages.single() as Stage.ProgramFilter
      }
      val a = stage()
      val b = stage()
      fun handle(s: Stage.ProgramFilter) = (s.uniforms as Weights).weights
      val first = a.uniforms as Weights
      val second = b.uniforms as Weights
      assertNotSame(first.input, second.input)
      assertNotSame(first.scratch, second.scratch)
      assertNotSame(handle(a), handle(b))
      assertEquals(checkNotNull(a.program).compiled.source, checkNotNull(b.program).compiled.source)
      for (s in listOf(a, b)) {
        val u = s.uniforms as Weights
        assertContentEquals(declared, u.input)
        assertSame(u.alias, u.weights)
        val h = handle(s)
        assertSame(h, s.uniforms.handles.single())
        assertEquals(initial, h.size)
        assertContentEquals(declared, h.value)
        assertFailsWith<IllegalArgumentException> { h(FloatArray(initial + 1)) }
        assertFailsWith<IllegalArgumentException> { h.value = FloatArray(initial - 1) }
      }
      fun bind(s: Stage.ProgramFilter, red: Float) {
        bindUniforms(checkNotNull(s.program), s.uniforms, {
          val h = (this as Weights).weights
          assertContentEquals(declared, h.value)
          scratch.fill(red)
          alias(if (red == 1f) FloatArray(initial) { red } else scratch)
        }, 1f, 1f, 1f, 0f)
      }
      fun pixel(s: Stage.ProgramFilter): Int {
        val bitmap = drawOverCorpusContent(checkNotNull(s.program).backend.builder)
        try {
          return bitmap.getColor(0, 0)
        } finally {
          bitmap.close()
        }
      }
      bind(a, 1f)
      bind(b, 0f)
      assertEquals(0xFFFF0000.toInt(), pixel(a))
      assertEquals(0xFF000000.toInt(), pixel(b))
      bind(a, 0f)
      assertEquals(0xFF000000.toInt(), pixel(a))
    }
  }
}
