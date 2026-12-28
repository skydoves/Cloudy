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

/**
 * A value that a shader computes, written as the formula that gives it: `(xy.x * 0.5) + gain`. An operation is only
 * known to give the same result for the same operands. So two equal terms are equal for every input. A compiler that
 * rewrites formulas, such as `a - 0.0` to `a`, needs a rule for that in [Terms].
 *
 * Terms come from one [Terms], which has only one term for each formula. Compare them with `===`.
 */
internal class Term(val operation: String, val operands: List<Term>, val number: Float?) {
  /** The formula down to a few levels, because a term that is used often makes the whole formula huge. */
  override fun toString(): String = text(levels = 5)

  /** The innermost pair of terms that holds every difference, or a part of it that reads differently. */
  fun differenceFrom(other: Term): String {
    val isSameOperation = operation == other.operation && operands.size == other.operands.size
    val different = operands.zip(other.operands).filter { (a, b) -> a !== b }
    val goesDeeper = different.size == 1 || "$this" == "$other"
    if (!isSameOperation || different.isEmpty() || !goesDeeper) return "$this instead of $other"
    return different.first().let { (a, b) -> a.differenceFrom(b) }
  }

  private fun text(levels: Int): String = when {
    number != null -> "$number"
    operands.isEmpty() -> operation
    levels == 0 -> "..."
    else -> operands.joinToString(", ", "$operation(", ")") { it.text(levels - 1) }
  }
}

internal class Terms {
  private val known = HashMap<List<Any>, Term>()

  fun of(operation: String, vararg operands: Term): Term {
    val number = operands.singleOrNull()?.number
    // Changing the sign of a number is exact.
    if (operation == "-" && number != null) return of(-number)
    val key = ArrayList<Any>(operands.size + 1)
    key += operation
    operands.mapTo(key) { Same(it) }
    return known.getOrPut(key) { Term(operation, operands.toList(), null) }
  }

  // Shaders do not tell -0 from 0 reliably, and the emitter writes both as 0.0.
  fun of(number: Float): Term = (number + 0f).let { value ->
    known.getOrPut(listOf(value)) { Term("number", emptyList(), value) }
  }

  private class Same(private val term: Term) {
    override fun equals(other: Any?): Boolean = other is Same && term === other.term

    override fun hashCode(): Int = System.identityHashCode(term)
  }
}

/** Every way that the conditions of a shader can turn out, one after the other. */
internal class Paths(private val terms: Terms, private val limit: Int) {
  private val chosen = LinkedHashMap<Term, Boolean>()

  private var count = 0

  /** Whether [condition] holds on this path. A comparison may do so or not, but always gives the same answer. */
  fun holds(condition: Term): Boolean = when (condition.operation) {
    "true" -> true
    "false" -> false
    "!" -> !holds(condition.operands[0])
    "&&" -> holds(condition.operands[0]) && holds(condition.operands[1])
    "||" -> holds(condition.operands[0]) || holds(condition.operands[1])
    in COMPARISONS -> compareNumbers(condition) ?: chosen.getOrPut(condition) { false }
    else -> error("not a condition: $condition")
  }

  private fun compareNumbers(condition: Term): Boolean? {
    val (a, b) = condition.operands.map { it.number ?: return null }
    return when (condition.operation) {
      "<" -> a < b
      "<=" -> a <= b
      ">" -> a > b
      ">=" -> a >= b
      "==" -> a == b
      else -> a != b
    }
  }

  /** Runs [check] on every path until it returns a problem. Returns `null` when there is none on any path. */
  fun forEach(check: () -> String?): String? {
    chosen.clear()
    while (true) {
      check()?.let { problem -> return "$problem, when ${chosen.ifEmpty { "always" }}" }
      if (++count > limit) throw TooManyPaths()
      // The answers count up like a binary number. The first conditions do not depend on the later ones.
      while (chosen.isNotEmpty() && chosen.values.last()) chosen.remove(chosen.keys.last())
      chosen[chosen.keys.lastOrNull() ?: return null] = true
    }
  }

  class TooManyPaths : Exception("too many paths")

  companion object {
    val COMPARISONS = setOf("<", "<=", ">", ">=", "==", "!=")
  }
}
