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

import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.MirageShaderException
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.edsl.y
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** In common code, because the hash map of Kotlin/Native also compares values with different hashes. */
internal class ShaderValueCollectionsTest {

  private class TwoUniforms : ShaderUniforms() {
    val a by uniform(1f)
    val b by uniform(2f)
  }

  @Test
  fun aBodyCanCollectTheSameValueTwice() {
    MirageShader.generate("collections", ::TwoUniforms) { xy ->
      val x = xy.x
      assertEquals(3, listOf(x, a, b, a, x).distinct().size)
      assertEquals(3, listOf(x, a, b, a, x).toSet().size)
      val weights = mutableMapOf<Float1, Int>()
      weights[x] = 1
      weights[x] = 2
      assertEquals(2, weights[x])
      assertTrue(x in setOf(x) && a in listOf(a, b))
      half4(half(x))
    }
  }

  @Test
  fun aBodyCanCollectManyValues() {
    MirageShader.generate("collections", ::TwoUniforms) { xy ->
      val values = List(100) { xy.x + it.toFloat() }
      assertEquals(100, values.toSet().size)
      half4(half(xy.x))
    }
  }

  @Test
  fun printingAValueDoesNotHideAMistakenComparison() {
    assertFailsWith<MirageShaderException> {
      MirageShader.generate("printed", ::TwoUniforms) { xy ->
        assertEquals("a Float1 of a shader, a Float1 of a shader", "${xy.x}, $a")
        half4(half(if (xy.x == xy.y) a else b))
      }
    }
  }
}
