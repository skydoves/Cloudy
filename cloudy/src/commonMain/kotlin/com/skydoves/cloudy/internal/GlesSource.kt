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
package com.skydoves.cloudy.internal

/**
 * The GLSL ES fragment shader of [compiled], which [MirageGlslEs.whyUnsupported] has nothing against.
 *
 * @throws UnsupportedAgslException for a source that [translateAgsl] does not know, with the line in the
 *   shader's own source, or 0 for a mistake in the uniforms declared before it.
 */
internal fun glesSourceOf(compiled: CompiledProgram): String {
  val lines = compiled.linesBeforeKernel
  return try {
    translateAgsl(compiled.source).fragmentShader(lines)
  } catch (e: UnsupportedAgslException) {
    throw UnsupportedAgslException(e.construct, maxOf(0, e.line - lines))
  }
}

/** Makes a compiler count the lines of [source] from the one after the first [lines]. */
internal fun countLinesAfter(lines: Int, source: String): String {
  var start = 0
  repeat(lines) { start = source.indexOf('\n', start) + 1 }
  return source.substring(0, start) + "#line 1\n" + source.substring(start)
}
