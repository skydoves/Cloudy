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

package com.skydoves.cloudy.corpus

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.FilterShader
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.UniformFloatArray
import com.skydoves.cloudy.edsl.Bool
import com.skydoves.cloudy.edsl.ContentScope
import com.skydoves.cloudy.edsl.Else
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.If
import com.skydoves.cloudy.edsl.LoopIndex
import com.skydoves.cloudy.edsl.ShaderLocal
import com.skydoves.cloudy.edsl.When
import com.skydoves.cloudy.edsl.and
import com.skydoves.cloudy.edsl.branch
import com.skydoves.cloudy.edsl.float1
import com.skydoves.cloudy.edsl.float2
import com.skydoves.cloudy.edsl.get
import com.skydoves.cloudy.edsl.greaterThan
import com.skydoves.cloudy.edsl.guard
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.local
import com.skydoves.cloudy.edsl.loop
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.not
import com.skydoves.cloudy.edsl.r
import com.skydoves.cloudy.edsl.select
import com.skydoves.cloudy.edsl.shaderFunction
import com.skydoves.cloudy.edsl.unaryMinus
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.edsl.y
import kotlin.reflect.KProperty

/** A number in a shader body. */
internal sealed interface Value {
  data class Number(val value: Float) : Value

  /** Reads local [index]. */
  data class Local(val index: Int) : Value

  /** The Kotlin `val` that is [back] declarations ago. */
  data class Kept(val back: Int) : Value

  data class Minus(val a: Value, val b: Value) : Value

  data class Negative(val of: Value) : Value

  data class Sample(val at: Value) : Value

  data class Pick(val condition: Condition, val a: Value, val b: Value) : Value

  /** Calls the shader function of the body. */
  data class Call(val a: Value, val b: Value) : Value

  /** The element of an array for the innermost loop. */
  data object Element : Value
}

internal sealed interface Condition {
  data class Above(val value: Value, val limit: Float) : Condition

  data class Both(val a: Condition, val b: Condition) : Condition

  data class Not(val of: Condition) : Condition
}

internal sealed interface Statement {
  data class Write(val local: Int, val value: Value) : Statement

  data class Keep(val value: Value) : Statement

  /** Declares a local in this block. */
  data class Declare(val value: Value) : Statement

  data class IfElse(
    val condition: Condition,
    val first: List<Statement>,
    val second: List<Statement>?,
  ) : Statement

  data class Loop(val count: Value, val max: Int, val body: List<Statement>) : Statement

  /** Ends the function early. Only the body has one. */
  data class Guard(val condition: Condition, val body: List<Statement>, val value: Value) :
    Statement

  /** A Kotlin `val` with the value of a `branch`, or of a `When` when there is not one case. */
  data class KeepChoice(val cases: List<Case>, val otherwise: Case) : Statement

  /** The condition of an `otherwise` is `null`. */
  data class Case(val condition: Condition?, val body: List<Statement>, val value: Value)
}

/**
 * A shader body as data: [shader] records it with the DSL, and [colorOf] says what it means. The meaning is that of
 * Kotlin code with the same words, where `If` is `if` and a `local` is a `var`.
 *
 * Every body starts with two locals. The color shows all locals that are left at the end. It shows the Kotlin values
 * only when it [showsKept], because a value that is used at the end cannot be lost before that.
 */
internal data class ShaderBody(
  val statements: List<Statement>,
  val function: ShaderFunctionBody,
  val showsKept: Boolean,
) {

  val shader: FilterShader<*>
    get() = MirageShader.imageFilter("body", ::BodyUniforms) { content, xy ->
      val calls = function.record(content, weights)
      val recorder = Recorder(content, weights, calls)
      val scope = Recorder.Scope()
      scope.locals += local(xy.x)
      scope.locals += local(xy.y)
      recorder.record(statements, scope)
      recorder.color(scope, showsKept)
    }

  fun colorOf(terms: Terms, paths: Paths): Term {
    val xy = terms.of("xy")
    val meaning = Meaning(terms, paths, function)
    val scope = Meaning.Scope()
    scope.locals += Meaning.Local(terms.of(".x", xy))
    scope.locals += Meaning.Local(terms.of(".y", xy))
    return meaning.run(statements, scope) ?: meaning.color(scope, showsKept)
  }
}

/** A function of two numbers. Its locals start with the arguments. */
internal data class ShaderFunctionBody(val statements: List<Statement>, val value: Value) {
  fun record(content: ContentScope, weights: UniformFloatArray): (Float1, Float1) -> Float1 {
    // The shader calls the function by the name of a property, and any one does.
    val name = ::statements
    return shaderFunction(Float1, Float1, Float1) { a, b ->
      val recorder = Recorder(content, weights) { _, _ -> error("a function that calls itself") }
      val scope = Recorder.Scope()
      scope.locals += local(a)
      scope.locals += local(b)
      recorder.record(statements, scope)
      with(recorder) { value.record(scope) }
    }.provideDelegate(null, name).let { delegate ->
      { a, b -> delegate.getValue(null, name)(a, b) }
    }
  }
}

internal class BodyUniforms : ShaderUniforms() {
  val weights by uniform(FloatArray(4) { it * 0.25f })
}

/** Runs the DSL. */
private class Recorder(
  private val content: ContentScope,
  private val weights: UniformFloatArray,
  private val function: (Float1, Float1) -> Float1,
) {
  class Scope(outer: Scope? = null) {
    val locals: MutableList<ShaderLocal<Float1>> = outer?.locals.orEmpty().toMutableList()
    val kept: MutableList<Float1> = outer?.kept.orEmpty().toMutableList()
    var index: LoopIndex? = outer?.index
  }

  private val property: KProperty<*> = Scope::kept

  fun record(statements: List<Statement>, scope: Scope) {
    for (statement in statements) {
      when (statement) {
        is Statement.Write ->
          scope.locals[statement.local].setValue(null, property, statement.value.record(scope))

        is Statement.Keep -> scope.kept += statement.value.record(scope)

        is Statement.Declare -> scope.locals += local(statement.value.record(scope))

        is Statement.IfElse -> {
          val first =
            If(statement.condition.record(scope)) { record(statement.first, Scope(scope)) }
          if (statement.second != null) first Else { record(statement.second, Scope(scope)) }
        }

        is Statement.Loop -> loop(statement.count.record(scope), statement.max) { index ->
          record(statement.body, Scope(scope).also { it.index = index })
        }

        is Statement.Guard -> guard(statement.condition.record(scope)) {
          val inner = Scope(scope)
          record(statement.body, inner)
          half4(statement.value.record(inner))
        }

        is Statement.KeepChoice -> scope.kept += choose(statement, scope)
      }
    }
  }

  private fun choose(choice: Statement.KeepChoice, scope: Scope): Float1 {
    fun Statement.Case.arm(): Float1 {
      val inner = Scope(scope)
      record(body, inner)
      return value.record(inner)
    }
    choice.cases.singleOrNull()?.let { case ->
      return branch(case.condition!!.record(scope)) { case.arm() } Else { choice.otherwise.arm() }
    }
    return When {
      for (case in choice.cases) case.condition!!.record(scope) then { case.arm() }
      otherwise { choice.otherwise.arm() }
    }
  }

  fun color(scope: Scope, showsKept: Boolean): Half4 {
    val kept = if (showsKept) scope.kept else emptyList()
    val shown = scope.locals.map { it.getValue(null, property) } + kept
    return shown.drop(1).fold(half4(shown[0])) { color, value -> color - half4(value) }
  }

  fun Value.record(scope: Scope): Float1 = when (this) {
    is Value.Number -> float1(value)
    is Value.Local -> scope.locals[index].getValue(null, property)
    is Value.Kept -> scope.kept[scope.kept.size - back]
    is Value.Minus -> a.record(scope) - b.record(scope)
    is Value.Negative -> -of.record(scope)
    is Value.Sample -> at.record(scope).let { float1(content.eval(float2(it, it)).r) }
    is Value.Pick -> select(condition.record(scope), a.record(scope), b.record(scope))
    is Value.Call -> function(a.record(scope), b.record(scope))
    is Value.Element -> weights[scope.index!!]
  }

  private fun Condition.record(scope: Scope): Bool = when (this) {
    is Condition.Above -> value.record(scope) greaterThan limit
    is Condition.Both -> a.record(scope) and b.record(scope)
    is Condition.Not -> !of.record(scope)
  }
}

/** Computes the same code with ordinary Kotlin control flow. */
private class Meaning(
  private val terms: Terms,
  private val paths: Paths,
  private val function: ShaderFunctionBody,
) {
  class Local(var value: Term)

  class Scope(outer: Scope? = null) {
    val locals: MutableList<Local> = outer?.locals.orEmpty().toMutableList()
    val kept: MutableList<Term> = outer?.kept.orEmpty().toMutableList()
    var index: Int? = outer?.index
  }

  /** The color of the guard that ends the function in [statements], if one does. */
  fun run(statements: List<Statement>, scope: Scope): Term? {
    for (statement in statements) {
      when (statement) {
        is Statement.Write -> scope.locals[statement.local].value = statement.value.compute(scope)

        is Statement.Keep -> scope.kept += statement.value.compute(scope)

        is Statement.Declare -> scope.locals += Local(statement.value.compute(scope))

        is Statement.IfElse -> {
          val taken = if (statement.condition.holds(scope)) statement.first else statement.second
          run(taken.orEmpty(), Scope(scope))?.let { return it }
        }

        is Statement.Loop -> {
          val count = statement.count.compute(scope)
          for (i in 0 until statement.max) {
            if (paths.holds(terms.of(">=", terms.of(i.toFloat()), count))) break
            run(statement.body, Scope(scope).also { it.index = i })?.let { return it }
          }
        }

        is Statement.Guard -> if (statement.condition.holds(scope)) {
          val inner = Scope(scope)
          return run(statement.body, inner) ?: terms.of("vector4", statement.value.compute(inner))
        }

        is Statement.KeepChoice -> {
          // The body computes every condition before the choice, from the values of that moment.
          val conditions = statement.cases.map { it.condition!!.compute(scope) }
          val taken = conditions.indexOfFirst { paths.holds(it) }
          val case = statement.cases.getOrNull(taken) ?: statement.otherwise
          val inner = Scope(scope)
          run(case.body, inner)?.let { return it }
          scope.kept += case.value.compute(inner)
        }
      }
    }
    return null
  }

  fun color(scope: Scope, showsKept: Boolean): Term {
    val kept = if (showsKept) scope.kept else emptyList()
    return (scope.locals.map { it.value } + kept).map { terms.of("vector4", it) }
      .reduce { color, value -> terms.of("-", color, value) }
  }

  private fun Value.compute(scope: Scope): Term = when (this) {
    is Value.Number -> terms.of(value)

    is Value.Local -> scope.locals[index].value

    is Value.Kept -> scope.kept[scope.kept.size - back]

    is Value.Minus -> terms.of("-", a.compute(scope), b.compute(scope))

    is Value.Negative -> terms.of("-", of.compute(scope))

    is Value.Sample ->
      at.compute(scope).let { terms.of(".x", terms.of("content", terms.of("vector2", it, it))) }

    is Value.Pick -> if (condition.holds(scope)) a.compute(scope) else b.compute(scope)

    is Value.Call -> {
      val inner = Scope()
      inner.locals += Local(a.compute(scope))
      inner.locals += Local(b.compute(scope))
      check(run(function.statements, inner) == null) { "a guard in a function" }
      function.value.compute(inner)
    }

    is Value.Element -> terms.of("[${scope.index}]", terms.of("weights"))
  }

  private fun Condition.compute(scope: Scope): Term = when (this) {
    is Condition.Above -> terms.of(">", value.compute(scope), terms.of(limit))
    is Condition.Both -> terms.of("&&", a.compute(scope), b.compute(scope))
    is Condition.Not -> terms.of("!", of.compute(scope))
  }

  private fun Condition.holds(scope: Scope): Boolean = paths.holds(compute(scope))
}
