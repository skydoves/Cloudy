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
 * The source uses [construct], which the GLSL ES translation does not know. [line] counts from 1, and is 0
 * for the uniforms that the library declares.
 */
internal class UnsupportedAgslException(val construct: String, val line: Int) :
  IllegalArgumentException((if (line > 0) "line $line" else "among its uniforms") + ": $construct")

/** One token of an AGSL source. Whitespace and comments have none: they are the gaps in between. */
internal class AgslToken(val kind: Kind, val text: String, val start: Int, val line: Int) {
  enum class Kind { Name, Integer, Real, Symbol, End }

  val end: Int get() = start + text.length
}

/** Splits [source] into tokens, closed by one [AgslToken.Kind.End]. */
internal fun tokenizeAgsl(source: String): List<AgslToken> = AgslScanner(source).run()

private class AgslScanner(private val source: String) {
  private val tokens = ArrayList<AgslToken>()
  private var at = 0
  private var line = 1

  fun run(): List<AgslToken> {
    while (true) {
      skipGap()
      if (at >= source.length) break
      val c = source[at]
      when {
        c.isNamePart() && !c.isAsciiDigit() -> take(AgslToken.Kind.Name, nameEnd(at))

        // A swizzle may start with a constant, as in `.0r1`.
        c.isAsciiDigit() && followsMemberDot() -> take(AgslToken.Kind.Name, nameEnd(at))

        c.isAsciiDigit() ||
          (c == '.' && source.getOrElse(at + 1) { ' ' }.isAsciiDigit() && !endsValue()) ->
          takeNumber()

        else -> takeSymbol()
      }
    }
    tokens += AgslToken(AgslToken.Kind.End, "", source.length, line)
    return tokens
  }

  private fun skipGap() {
    while (at < source.length) {
      when {
        source[at].isWhitespace() -> advance(at + 1)

        source.startsWith("//", at) -> {
          val end = source.indexOf('\n', at)
          advance(if (end < 0) source.length else end)
        }

        source.startsWith("/*", at) -> {
          val end = source.indexOf("*/", at + 2)
          if (end < 0) throw UnsupportedAgslException("a comment without its end", line)
          advance(end + 2)
        }

        else -> return
      }
    }
  }

  private fun advance(end: Int) {
    for (i in at until end) if (source[i] == '\n') line++
    at = end
  }

  private fun take(kind: AgslToken.Kind, end: Int) {
    tokens += AgslToken(kind, source.substring(at, end), at, line)
    at = end
  }

  private fun takeNumber() {
    if (source.startsWith("0x", at, ignoreCase = true)) {
      return take(AgslToken.Kind.Integer, nameEnd(at))
    }
    var end = digitsEnd(at)
    val whole = end
    if (source.startsWith(".", end)) end = digitsEnd(end + 1)
    if (source.startsWith("e", end, ignoreCase = true)) {
      val sign = source.getOrElse(end + 1) { ' ' }
      end = digitsEnd(if (sign == '+' || sign == '-') end + 2 else end + 1)
    }
    take(if (end == whole) AgslToken.Kind.Integer else AgslToken.Kind.Real, end)
  }

  private fun digitsEnd(start: Int): Int {
    var end = start
    while (end < source.length && source[end].isAsciiDigit()) end++
    return end
  }

  private fun takeSymbol() {
    val symbol = LONG_SYMBOLS.firstOrNull { source.startsWith(it, at) }
    take(AgslToken.Kind.Symbol, at + (symbol?.length ?: 1))
  }

  private fun nameEnd(start: Int): Int {
    var end = start
    while (end < source.length && source[end].isNamePart()) end++
    return end
  }

  private fun followsMemberDot() =
    tokens.lastOrNull()?.let { it.text == "." && it.end == at } == true

  /** Whether the previous token closes a value, so that a `.` after it reads a member. */
  private fun endsValue(): Boolean {
    val previous = tokens.lastOrNull() ?: return false
    if (previous.kind == AgslToken.Kind.Name) return previous.text !in BEFORE_VALUE
    return previous.text == ")" || previous.text == "]"
  }
}

/** Not `isDigit`, which accepts the digits of every script. */
private fun Char.isAsciiDigit() = this in '0'..'9'

private fun Char.isNamePart() =
  this in 'a'..'z' || this in 'A'..'Z' || isAsciiDigit() || this == '_'

/** Keywords that a value may follow. */
private val BEFORE_VALUE = setOf("return", "case", "else")

private val LONG_SYMBOLS =
  listOf("<=", ">=", "==", "!=", "&&", "||", "^^", "+=", "-=", "*=", "/=", "++", "--")

/**
 * Rewrites single tokens of a source and leaves everything between them alone, so comments and line numbers
 * survive.
 */
internal class AgslTokenEdits(private val source: String, private val tokens: List<AgslToken>) {
  private val before = HashMap<Int, String>()
  private val after = HashMap<Int, String>()
  private val replaced = HashMap<Int, String>()

  fun replace(token: Int, text: String) {
    replaced[token] = text
  }

  fun remove(tokens: IntRange) {
    for (token in tokens) replace(token, "")
  }

  fun insertAfter(token: Int, text: String) {
    after[token] = after[token].orEmpty() + text
  }

  /** Puts [open] and [close] around [tokens]. An enclosing range must be wrapped after an inner one. */
  fun wrap(tokens: IntRange, open: String, close: String) {
    before[tokens.first] = open + before[tokens.first].orEmpty()
    insertAfter(tokens.last, close)
  }

  fun apply(): String = buildString {
    var copied = 0
    tokens.forEachIndexed { i, token ->
      // GLSL ES joins the next line to one that ends in a backslash, even in a comment.
      append(source.substring(copied, token.start).replace('\\', ' '))
      val text = before[i].orEmpty() + (replaced[i] ?: token.text) + after[i].orEmpty()
      // `return.5` needs no space until the number is wrapped in a call.
      if (lastOrNull()?.isNamePart() == true &&
        text.firstOrNull()?.isNamePart() == true
      ) {
        append(' ')
      }
      append(text)
      copied = token.end
    }
  }
}
