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
 * The GLSL ES fragment shader of a program.
 *
 * @property rejection what the parser does not know in the source. [fragment] then comes from the older
 *   translation by text replacement, so that no effect disappears because of a gap in the parser.
 */
internal class GlesSource(val fragment: String, val rejection: String?)

/** Translates [compiled], which [MirageGlslEs.whyUnsupported] has nothing against. */
internal fun glesSourceOf(compiled: CompiledProgram): GlesSource {
  val lines = compiled.linesBeforeKernel
  return try {
    GlesSource(translateAgsl(compiled.source).fragmentShader(lines), rejection = null)
  } catch (e: UnsupportedAgslException) {
    val place = if (e.line > lines) "in line ${e.line - lines}" else "among its uniforms"
    GlesSource(
      MirageGlslEs.translate(countLinesAfter(lines, compiled.source)),
      rejection = "${e.construct} $place",
    )
  }
}

/** Makes a compiler count the lines of [source] from the one after the first [lines]. */
internal fun countLinesAfter(lines: Int, source: String): String {
  var start = 0
  repeat(lines) { start = source.indexOf('\n', start) + 1 }
  return source.substring(0, start) + "#line 1\n" + source.substring(start)
}
