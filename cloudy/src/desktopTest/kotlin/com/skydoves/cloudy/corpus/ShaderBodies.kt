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

import com.skydoves.cloudy.corpus.Condition.Above
import com.skydoves.cloudy.corpus.Condition.Both
import com.skydoves.cloudy.corpus.Condition.Not
import com.skydoves.cloudy.corpus.Statement.Case
import com.skydoves.cloudy.corpus.Statement.Declare
import com.skydoves.cloudy.corpus.Statement.Guard
import com.skydoves.cloudy.corpus.Statement.IfElse
import com.skydoves.cloudy.corpus.Statement.Keep
import com.skydoves.cloudy.corpus.Statement.KeepChoice
import com.skydoves.cloudy.corpus.Statement.Loop
import com.skydoves.cloudy.corpus.Statement.Write
import com.skydoves.cloudy.corpus.Value.Call
import com.skydoves.cloudy.corpus.Value.Element
import com.skydoves.cloudy.corpus.Value.Kept
import com.skydoves.cloudy.corpus.Value.Local
import com.skydoves.cloudy.corpus.Value.Minus
import com.skydoves.cloudy.corpus.Value.Negative
import com.skydoves.cloudy.corpus.Value.Number
import com.skydoves.cloudy.corpus.Value.Pick
import com.skydoves.cloudy.corpus.Value.Sample
import kotlin.random.Random

/** A random body, the same for the same [seed]. Small ones find most mistakes, and some need a large one. */
internal fun randomBody(seed: Int): ShaderBody {
  val random = Random(seed)
  val size = 5 + seed % 10
  val function = BodyWriter(random, size / 3, isFunction = true).body()
  return ShaderBody(
    BodyWriter(random, size).body(),
    ShaderFunctionBody(function, Local(0)),
    showsKept = random.nextBoolean(),
  )
}

private class BodyWriter(
  private val random: Random,
  /** How many statements and operations it may still write. */
  private var left: Int,
  private val isFunction: Boolean = false,
) {
  private val written = ArrayList<Value>()

  private class Scope(val locals: Int = 2, val kept: Int = 0, val isInLoop: Boolean = false)

  fun body(): List<Statement> = block(Scope(), isBody = true).first

  private fun <T> oneOf(vararg options: () -> T): T = options[random.nextInt(options.size)]()

  /**
   * The body goes on until nothing is left. Another block ends anywhere after a statement with an effect, because the
   * DSL refuses a block without one.
   */
  private fun block(start: Scope, isBody: Boolean = false): Pair<List<Statement>, Scope> {
    var scope = start
    var hasEffect = false
    val statements = ArrayList<Statement>()
    while ((!isBody && !hasEffect) || (left > 0 && (isBody || random.nextBoolean()))) {
      if (left > 0) left--
      val statement = if (left == 0 && !isBody && !hasEffect) {
        Write(random.nextInt(OUTER_LOCALS), value(scope))
      } else {
        statement(scope)
      }
      hasEffect = hasEffect || statement is IfElse || statement is Loop || statement is Guard ||
        (statement is Write && statement.local < OUTER_LOCALS)
      statements += statement
      scope = when (statement) {
        is Keep, is KeepChoice -> Scope(scope.locals, scope.kept + 1, scope.isInLoop)
        is Declare -> Scope(scope.locals + 1, scope.kept, scope.isInLoop)
        else -> scope
      }
    }
    return statements to scope
  }

  private fun statement(scope: Scope): Statement {
    val simple = arrayOf<() -> Statement>(
      { Write(random.nextInt(scope.locals), value(scope)) },
      { Keep(value(scope)) },
      { Keep(Local(random.nextInt(scope.locals))) },
    )
    if (left == 0) return oneOf(*simple)
    val nested = arrayOf<() -> Statement>(
      { ifElse(scope) },
      { Loop(leaf(scope), 2 + random.nextInt(2), block(inLoop(scope)).first) },
      { choice(scope) },
      { Declare(value(scope)) },
    )
    // Twice, so that about half of the statements are simple.
    if (isFunction) return oneOf(*simple, *simple, *nested)
    return oneOf(*simple, *simple, *nested, { guard(scope) })
  }

  private fun guard(scope: Scope): Statement {
    val condition = condition(scope)
    val (body, inner) = if (random.nextBoolean()) emptyList<Statement>() to scope else block(scope)
    return Guard(condition, body, value(inner))
  }

  private fun inLoop(scope: Scope) = Scope(scope.locals, scope.kept, isInLoop = true)

  private fun ifElse(scope: Scope): Statement {
    val condition = condition(scope)
    val first = block(scope).first
    if (random.nextInt(3) == 0) {
      // The same code with and without a write before it. A compiler must not compute it once for both.
      return IfElse(
        condition,
        listOf(Write(random.nextInt(OUTER_LOCALS), leaf(scope))) + first,
        first,
      )
    }
    val second = if (left > 0 && random.nextBoolean()) block(scope).first else null
    return IfElse(condition, first, second)
  }

  private fun choice(scope: Scope): Statement {
    fun case(condition: Condition?): Case {
      val (body, inner) =
        if (left > 0 && random.nextBoolean()) block(scope) else emptyList<Statement>() to scope
      return Case(condition, body, value(inner))
    }
    val count = 1 + random.nextInt(6)
    return KeepChoice(List(count) { case(condition(scope)) }, case(null))
  }

  private fun condition(scope: Scope): Condition {
    val limit = 0.25f + 0.25f * random.nextInt(3)
    return oneOf(
      { Above(value(scope), limit) },
      { Above(leaf(scope), limit) },
      { Not(Above(leaf(scope), limit)) },
      { Both(Above(leaf(scope), limit), Above(leaf(scope), limit)) },
    )
  }

  private fun leaf(scope: Scope): Value {
    val options = ArrayList<Value>()
    for (i in 0 until scope.locals) options += Local(i)
    for (i in 1..scope.kept) options += Kept(i)
    if (scope.isInLoop) options += Element
    options += Number(NUMBERS.random(random))
    // The value that a write has just changed is the one that a compiler can lose.
    if (scope.kept > 0 && random.nextInt(3) == 0) return Kept(1)
    return options.random(random)
  }

  /** An operation, or a leaf when nothing is left. A random body often writes an operation again. */
  private fun value(scope: Scope): Value {
    if (left == 0 || random.nextBoolean()) return leaf(scope)
    left--
    val again = written.filter { it.isIn(scope) }
    if (again.isNotEmpty() && random.nextBoolean()) return again.random(random)
    return operation(scope).also { written += it }
  }

  /** Whether everything that the value reads is in [scope]. */
  private fun Value.isIn(scope: Scope): Boolean = when (this) {
    is Number -> true
    is Local -> index < scope.locals
    is Kept -> back <= scope.kept
    is Element -> scope.isInLoop
    is Minus -> a.isIn(scope) && b.isIn(scope)
    is Negative -> of.isIn(scope)
    is Sample -> at.isIn(scope)
    is Pick -> condition.isIn(scope) && a.isIn(scope) && b.isIn(scope)
    is Call -> a.isIn(scope) && b.isIn(scope)
  }

  private fun Condition.isIn(scope: Scope): Boolean = when (this) {
    is Above -> value.isIn(scope)
    is Both -> a.isIn(scope) && b.isIn(scope)
    is Not -> of.isIn(scope)
  }

  private fun operation(scope: Scope): Value {
    // A function cannot call itself.
    val calls: List<() -> Value> = if (isFunction) {
      emptyList()
    } else {
      listOf({ Call(leaf(scope), value(scope)) }, { Call(value(scope), leaf(scope)) })
    }
    return oneOf(
      *calls.toTypedArray(),
      { Sample(value(scope)) },
      { Minus(value(scope), value(scope)) },
      { Negative(value(scope)) },
      { Pick(condition(scope), value(scope), value(scope)) },
    )
  }

  private companion object {
    /** The locals that a function starts with. A write to one of them is an effect in every block. */
    const val OUTER_LOCALS = 2
    val NUMBERS = listOf(0f, 1f, -0.5f, 0.1f, 1e-7f, 3e9f)
  }
}
