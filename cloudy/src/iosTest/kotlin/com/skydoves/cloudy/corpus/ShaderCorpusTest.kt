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
package com.skydoves.cloudy.corpus

import kotlin.test.Test
import kotlin.test.assertEquals

/** Draws the shader corpus with Skia on Kotlin/Native. The desktop test covers it on the JVM. */
internal class ShaderCorpusTest {

  @Test
  fun drawsTheHandWrittenCases() = assertDrawn(agslCases)

  @Test
  fun drawsTheEdgeCases() = assertDrawn(edgeCases)

  @Test
  fun drawsTheTracedCases() = assertDrawn(tracedCases)

  @Test
  fun drawsTheScopedCases() = assertDrawn(scopedCases)

  private fun assertDrawn(cases: List<ShaderCase>) =
    assertEquals(emptyList(), checkCorpus(cases, SKIKO_DEFECTS, ::renderWithSkiko))
}
