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

/** The sampler of the content, in every source and dialect. */
internal const val CONTENT_NAME = "content"

/** Holds the size of the content in a source made by [withTransparentOutside]. */
internal const val CONTENT_SIZE = "_mirageContentSize"

private const val READ_CONTENT = "_mirageReadContent"

/** What [withTransparentOutside] declares, so a shader cannot use these names. */
internal val CONTENT_EDGE_NAMES: Set<String> = setOf(CONTENT_SIZE, READ_CONTENT)

/**
 * [source] with every `content.eval` reading transparent outside the content, for the Android versions whose
 * own `content.eval` repeats the edge color there. The share of the content fades within half a pixel around
 * the edge, as it does with linear filtering on the other platforms.
 *
 * Returns `null` when [source] needs no change. Line numbers stay the same.
 */
internal fun withTransparentOutside(source: String): String? {
  val tokens = try {
    tokenizeAgsl(source)
  } catch (_: UnsupportedAgslException) {
    return null // The platform explains the mistake.
  }
  fun isContentAt(i: Int) = tokens[i].text == CONTENT_NAME

  // A parameter, a variable or a struct member before the declaration may have the same name.
  fun isDeclaredAt(i: Int) = isContentAt(i) &&
    (i downTo 0).asSequence().map { tokens[it].text }.takeWhile { it !in ";{}" }.contains("uniform")
  val declaration = tokens.indices.firstOrNull { isDeclaredAt(it) } ?: return null
  val declarationEnd =
    (declaration..tokens.lastIndex).firstOrNull { tokens[it].text == ";" } ?: return null
  val reads = (declarationEnd..tokens.lastIndex - 2).filter {
    isContentAt(it) && tokens[it + 1].text == "." && tokens[it + 2].text == "eval"
  }
  if (reads.isEmpty()) return null

  return buildString {
    var copied = tokens[declarationEnd].end
    append(source, 0, copied)
    append(
      " uniform float2 $CONTENT_SIZE; half4 $READ_CONTENT(float2 p) { " +
        "float2 c = clamp(p + 0.5, 0.0, 1.0) * clamp($CONTENT_SIZE + 0.5 - p, 0.0, 1.0); " +
        "return content.eval(p) * half(c.x * c.y); }",
    )
    for (i in reads) {
      append(source, copied, tokens[i].start)
      append(READ_CONTENT)
      // Keeps the line breaks of a call that is split over lines.
      repeat(tokens[i + 2].line - tokens[i].line) { append('\n') }
      copied = tokens[i + 2].end
    }
    append(source, copied, source.length)
  }
}
