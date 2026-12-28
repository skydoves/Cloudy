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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.FilterShader
import com.skydoves.cloudy.ImageFilterScope
import com.skydoves.cloudy.MirageFilter
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.Binary
import com.skydoves.cloudy.edsl.Bool
import com.skydoves.cloudy.edsl.Call
import com.skydoves.cloudy.edsl.Comparison
import com.skydoves.cloudy.edsl.ContentScope
import com.skydoves.cloudy.edsl.Else
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Float3
import com.skydoves.cloudy.edsl.Float4
import com.skydoves.cloudy.edsl.Half1
import com.skydoves.cloudy.edsl.Half3
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.If
import com.skydoves.cloudy.edsl.Literal
import com.skydoves.cloudy.edsl.LoopIndex
import com.skydoves.cloudy.edsl.Select
import com.skydoves.cloudy.edsl.ShaderLocal
import com.skydoves.cloudy.edsl.ShaderType
import com.skydoves.cloudy.edsl.ShaderValue
import com.skydoves.cloudy.edsl.ShaderValueType
import com.skydoves.cloudy.edsl.Swizzle
import com.skydoves.cloudy.edsl.Unary
import com.skydoves.cloudy.edsl.When
import com.skydoves.cloudy.edsl.abs
import com.skydoves.cloudy.edsl.branch
import com.skydoves.cloudy.edsl.clamp
import com.skydoves.cloudy.edsl.get
import com.skydoves.cloudy.edsl.guard
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.local
import com.skydoves.cloudy.edsl.loop
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.sdRoundedBox
import com.skydoves.cloudy.edsl.shaderFunction
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.toFloat1
import com.skydoves.cloudy.edsl.unroll
import com.skydoves.cloudy.edsl.wrapNode
import com.skydoves.cloudy.edsl.x
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random
import kotlin.reflect.KProperty

/** The components of a value. A condition has one, which is not 0 when it is true. */
private typealias Components = FloatArray

private interface Uniforms {
  val gain: Float1
  val shift: Float2
  val tint: Half4
  val scale: Float3
  val four: Float4
  val count: Float1
  fun weight(index: Int): Float1
  fun weight(index: LoopIndex): Float1
}

/** The uniforms of a lambda, which has none for three or four numbers. */
private class ScopeValues(scope: ImageFilterScope) : Uniforms {
  private val weights = scope.uniformArray(4) { floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f) }
  override val gain = scope.uniform { 0.5f }
  override val shift = scope.uniform(Offset(0.5f, 0.75f))
  override val tint = scope.uniform { Color(255, 128, 64) }
  override val scale = scope.run { float3(uniform { 0.25f }, uniform(0.5f), 1f) }
  override val four = scope.run { float4(uniform(Size(0.25f, 0.5f)), 0.75f, 1f) }
  override val count = scope.uniform { 3 }
  override fun weight(index: Int) = weights[index]
  override fun weight(index: LoopIndex) = weights[index]
}

private class ClassValues(private val uniforms: RandomUniforms) : Uniforms {
  override val gain get() = uniforms.gain
  override val shift get() = uniforms.shift
  override val tint get() = uniforms.tint
  override val scale get() = uniforms.scale
  override val four get() = uniforms.four
  override val count get() = uniforms.count.toFloat1()
  override fun weight(index: Int) = uniforms.weights[index]
  override fun weight(index: LoopIndex) = uniforms.weights[index]
}

private class RandomUniforms : ShaderUniforms() {
  val gain by uniform(0.5f)
  val shift by uniform(Offset(0.5f, 0.75f))

  // A color keeps 8 bits per channel, so not every fraction.
  val tint by uniformColor(Color(255, 128, 64))
  val weights by uniform(floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f))
  val scale by uniform3(floatArrayOf(0.25f, 0.5f, 1f))
  val four by uniform4(floatArrayOf(0.25f, 0.5f, 0.75f, 1f))
  val count by uniform(3)
}

/**
 * What a shader body refers to by the number that the generator gave it.
 *
 * @property change what each number in the body is off by.
 */
private class Body(
  val uniforms: Uniforms,
  val content: ContentScope,
  val xy: Float2,
  val change: Float = 0f,
) {
  val values = HashMap<Int, ShaderValue>()
  val locals = HashMap<Int, ShaderLocal<ShaderValue>>()
  val functions = HashMap<Int, (List<ShaderValue>) -> ShaderValue>()
}

/** The same for one call of the Kotlin function that the body stands for. */
private class Run(val x: Float, val y: Float) {
  val values = HashMap<Int, Components>()
  var guarded: Components? = null
}

/** A piece of a body: [trace] records it, and [run] computes it for one pixel. */
private class Expr(
  val type: ShaderType,
  val trace: Body.() -> ShaderValue,
  val run: Run.() -> Components,
)

private class Step(val trace: Body.() -> Unit, val run: Run.() -> Unit)

/** What a block can use. A nested block sees more than the one around it. */
private class Scope(
  val locals: List<Pair<Int, ShaderType>> = emptyList(),
  val values: List<Pair<Int, ShaderType>> = emptyList(),
  val loops: List<Int> = emptyList(),
  val returnsColor: Boolean = true,
  val isFunction: Boolean = false,
) {
  fun with(
    local: Pair<Int, ShaderType>? = null,
    value: Pair<Int, ShaderType>? = null,
    loop: Int? = null,
  ) = Scope(
    locals + listOfNotNull(local),
    values + listOfNotNull(value),
    loops + listOfNotNull(loop),
    returnsColor,
    isFunction,
  )
}

/**
 * A random shader body, and the color that Kotlin gives for the same code. The two can only differ when the
 * library records, orders or prints the body wrongly, or when the renderer computes it wrongly.
 *
 * It leaves out what is not defined for every input, such as divisions.
 */
internal class RandomShader(seed: Int) {
  private val random = Random(seed)
  private var ids = 0
  private var steps = 0

  /** Skia keeps the old value of a local once a body branches, which hides some mistakes. */
  private val isStraight = random.nextInt(4) == 0

  private class Function(
    val id: Int,
    val parameters: List<ShaderType>,
    val result: ShaderType,
    val run: (List<Components>) -> Components,
  )

  private val functions = ArrayList<Function>()

  private val body: List<Step>
  private val result: Expr

  init {
    val declarations = List(random.nextInt(4)) { function() }
    val (steps, scope) = block(Scope(), 4 + random.nextInt(5))
    body = declarations + steps
    result = observed(scope)
  }

  val shader: FilterShader<*> =
    MirageShader.imageFilter("random$seed", ::RandomUniforms) { content, xy ->
      Body(ClassValues(this), content, xy).record()
    }

  /** The same body as a lambda. It was recorded with other numbers before, so all of them are uniforms. */
  val filter: MirageFilter = listOf(0.125f, 0f).map { change ->
    MirageShader.imageFilter { Body(ScopeValues(this), content, xy, change).record() }
  }.last()

  private fun Body.record(): Half4 {
    for (step in body) step.trace(this)
    return opaque(result.trace(this) as Half4)
  }

  fun colorAt(x: Int, y: Int): Rgb {
    val run = Run(x + 0.5f, y + 0.5f)
    for (step in body) step.run(run)
    // The last expression can have a guard as well.
    val last = result.run(run)
    val color = run.guarded ?: last
    return Rgb(abs(color[0]), abs(color[1]), abs(color[2]))
  }

  private fun opaque(color: Half4) = half4(clamp(abs(color.rgb), 0f, 1f), half(1f))

  // Statements

  /** [count] statements, and what is in scope after them. */
  private fun block(scope: Scope, count: Int): Pair<List<Step>, Scope> {
    var inner = scope
    val steps = List(count) { statement(inner) { inner = it } }
    return steps to inner
  }

  private fun statement(scope: Scope, declare: (Scope) -> Unit): Step {
    val kind = if (steps++ > MAX_STEPS) 1 else random.nextInt(if (isStraight) 7 else 14)
    return when {
      kind == 0 || (scope.locals.isEmpty() && kind > 2) -> {
        val value = bounded(TYPES.random(random), 3, scope)
        val id = ids++
        declare(scope.with(local = id to value.type))
        Step(
          { locals[id] = declareLocal(value.trace(this)) },
          { values[id] = value.run(this) },
        )
      }

      kind <= 2 -> {
        val value = bounded(TYPES.random(random), 3, scope)
        val id = ids++
        declare(scope.with(value = id to value.type))
        Step({ values[id] = value.trace(this) }, { values[id] = value.run(this) })
      }

      kind <= 6 -> write(scope)

      kind <= 8 -> {
        val condition = condition(2, scope)
        val (first, _) = block(scope, 1 + random.nextInt(2))
        val (second, _) = block(scope, 1)
        val whenTrue = first + write(scope)
        val whenFalse = if (random.nextBoolean()) second + write(scope) else null
        Step(
          {
            val statement =
              If(condition.trace(this) as Bool) { whenTrue.forEach { it.trace(this) } }
            if (whenFalse != null) statement Else { whenFalse.forEach { it.trace(this) } }
          },
          {
            val steps = if (isTrue(condition.run(this))) whenTrue else whenFalse.orEmpty()
            steps.forEach { it.run(this) }
          },
        )
      }

      kind <= 10 -> {
        val count = expression(ShaderType.Float1, 1, scope)
        val max = 1 + random.nextInt(4)
        val id = ids++
        val inner = scope.with(value = id to ShaderType.Float1, loop = id)
        val steps = block(inner, 1 + random.nextInt(2)).first + write(scope)
        Step(
          {
            // Never a whole number, so that rounding cannot add an iteration.
            loop((count.trace(this) as Float1) * 1.37f, max) { index ->
              values[id] = index
              steps.forEach { it.trace(this) }
            }
          },
          {
            val limit = count.run(this)[0] * 1.37f
            for (i in 0 until max) {
              if (i >= limit) break
              values[id] = floatArrayOf(i.toFloat())
              steps.forEach { it.run(this) }
            }
          },
        )
      }

      kind == 11 -> {
        val times = random.nextInt(3)
        val (steps, _) = block(scope, 1)
        Step(
          { unroll(times) { steps.forEach { it.trace(this) } } },
          { repeat(times) { steps.forEach { it.run(this) } } },
        )
      }

      kind == 12 && scope.returnsColor -> {
        val condition = condition(2, scope)
        val (steps, inner) = block(scope, random.nextInt(3))
        val color = if (scope.isFunction) {
          expression(
            ShaderType.Half4,
            2,
            inner,
          )
        } else {
          observed(inner)
        }
        Step(
          {
            guard(condition.trace(this) as Bool) {
              steps.forEach { it.trace(this) }
              if (scope.isFunction) {
                color.trace(
                  this,
                ) as Half4
              } else {
                opaque(color.trace(this) as Half4)
              }
            }
          },
          {
            if (guarded == null && isTrue(condition.run(this))) {
              steps.forEach { it.run(this) }
              val last = color.run(this)
              if (guarded == null) guarded = last
            }
          },
        )
      }

      else -> write(scope)
    }
  }

  private fun write(scope: Scope): Step {
    val (id, type) = scope.locals.random(random)
    val value = if (type.components > 1 && random.nextInt(3) == 0) {
      rearranged(readLocal(id, type))
    } else {
      bounded(type, 3, scope)
    }
    return Step(
      { locals.getValue(id).setValue(null, ::steps, value.trace(this)) },
      { values[id] = value.run(this) },
    )
  }

  /** The components of [value] in another order, or numbers in their place. */
  private fun rearranged(value: Expr): Expr {
    val type = value.type
    val names = (if (type.isHalf) "rgba" else "xyzw").take(type.components)
    var rest = type.components
    val parts = ArrayList<Expr>()
    while (rest > 0) {
      val part = TYPES.filter {
        it != ShaderType.Bool && it.isHalf == type.isHalf && it.components <= rest
      }.random(random)
      rest -= part.components
      parts += if (random.nextInt(4) == 0) {
        val number = NUMBERS.random(random)
        constant(part, *FloatArray(part.components) { number }) {
          call(part.name.lowercase().removeSuffix("1"), part, number(number))
        }
      } else {
        swizzle(value, List(part.components) { names.random(random) }.joinToString(""), part)
      }
    }
    if (parts.size == 1) return parts.single()
    return Expr(
      type,
      { call(type.name.lowercase(), type, *parts.map { it.trace(this) }.toTypedArray()) },
      { parts.map { it.run(this) }.reduce(Components::plus) },
    )
  }

  private fun function(): Step {
    val id = ids++
    // Few types, so that a function often fits into its own arguments.
    val parameters = List(3) { ids++ to FUNCTION_TYPES.random(random) }
    val result = FUNCTION_TYPES.random(random)
    val scope = Scope(
      values = parameters,
      returnsColor = result == ShaderType.Half4,
      isFunction = true,
    )
    val (steps, inner) = block(scope, 1 + random.nextInt(3))
    val value = bounded(result, 2, inner)
    // Every argument shows in the result.
    val last = parameters.fold(value) { sum, (id, type) ->
      average(sum, asFloat(readValue(id, type)))
    }
    val name = NAMES[functions.size]
    functions += Function(id, parameters.map { it.second }, result) { arguments ->
      val run = Run(0f, 0f)
      parameters.zip(arguments) { (id, _), argument -> run.values[id] = argument }
      steps.forEach { it.run(run) }
      val returned = last.run(run)
      run.guarded ?: returned
    }
    return Step({
      val (a, b, c) = parameters.map { tokenOf(it.second) }
      val declared = shaderFunction(a, b, c, tokenOf(result)) { x, y, z ->
        parameters.zip(listOf(x, y, z)) { (id, _), argument -> values[id] = argument }
        steps.forEach { it.trace(this) }
        last.trace(this)
      }.provideDelegate(null, name).getValue(null, name)
      functions[id] = { (x, y, z) -> declared(x, y, z) }
    }, {})
  }

  // Expressions

  /** A color that shows every local and value in [scope], so that none of them can be wrong unnoticed. */
  private fun observed(scope: Scope): Expr {
    val parts = scope.locals.map { (id, type) -> readLocal(id, type) } +
      scope.values.map { (id, type) -> readValue(id, type) }
    val at = Expr(ShaderType.Float2, { xy * (1f / 64f) }, { floatArrayOf(x / 64f, y / 64f) })
    val channels = mutableListOf(
      asFloat(expression(ShaderType.Half4, 3, scope)),
      swizzle(at, "x", ShaderType.Float1),
      swizzle(at, "y", ShaderType.Float1),
    )
    parts.forEachIndexed { i, part -> channels[i % 3] = average(channels[i % 3], asFloat(part)) }
    return Expr(
      ShaderType.Half4,
      {
        // The channels are from -2 to 2, and a color from 0 to 1.
        val (r, g, b) = channels.map { (it.trace(this) as Float1) * 0.25f + 0.5f }
        half4(r, g, b, 1f)
      },
      { channels.map { it.run(this)[0] * 0.25f + 0.5f }.toFloatArray() + 1f },
    )
  }

  private fun average(value: Expr, scalar: Expr) = Expr(
    value.type,
    {
      val sum = Binary("+", value.trace(this).e, scalar.trace(this).e, value.type)
      wrapNode(value.type, Binary("*", sum, Literal(0.5f), value.type))
    },
    {
      val a = value.run(this)
      val b = scalar.run(this)[0]
      a.each { (it + b) * 0.5f }
    },
  )

  /** One component of [value], or a condition as `0` or `1`. */
  private fun asFloat(value: Expr): Expr {
    val float = ShaderType.Float1
    if (value.type == ShaderType.Bool) {
      return Expr(
        float,
        { wrapNode(float, Select(value.trace(this).e, Literal(1f), Literal(0f), float)) },
        { value.run(this) },
      )
    }
    val scalar = if (value.type.isHalf) ShaderType.Half1 else float
    val part = if (value.type ==
      scalar
    ) {
      value
    } else {
      swizzle(value, if (value.type.isHalf) "g" else "y", scalar)
    }
    return Expr(float, { call("float", float, part.trace(this)) }, { part.run(this) })
  }

  private fun readLocal(id: Int, type: ShaderType) =
    Expr(type, { locals.getValue(id).getValue(null, ::steps) }, { values.getValue(id) })

  private fun readValue(id: Int, type: ShaderType) =
    Expr(type, { values.getValue(id) }, { values.getValue(id) })

  /** Keeps the values of a loop from growing until rounding decides the picture. */
  private fun bounded(type: ShaderType, depth: Int, scope: Scope): Expr {
    val value = expression(type, depth, scope)
    if (type == ShaderType.Bool) return value
    return Expr(
      type,
      { call("clamp", type, value.trace(this), number(-2f), number(2f)) },
      { value.run(this).each { it.coerceIn(-2f, 2f) } },
    )
  }

  private fun expression(type: ShaderType, depth: Int, scope: Scope): Expr {
    if (depth <= 0) return leaf(type, scope)
    if (type == ShaderType.Bool) return condition(depth, scope)
    fun part(type: ShaderType) = expression(type, depth - 1, scope)

    val callable = functions.filter { it.result == type }
    if (callable.isNotEmpty() && random.nextInt(3) == 0) {
      val function = callable.random(random)
      val arguments = function.parameters.map(::part)
      return Expr(
        type,
        { functions.getValue(function.id)(arguments.map { it.trace(this) }) },
        { function.run(arguments.map { it.run(this) }) },
      )
    }
    return when (random.nextInt(13)) {
      0, 1, 2 -> {
        val operator = OPERATORS.random(random)
        val scalar = if (type.isHalf &&
          random.nextBoolean()
        ) {
          ShaderType.Half1
        } else {
          ShaderType.Float1
        }
        val scalarSide = random.nextInt(3)
        val left = part(if (scalarSide == 0) scalar else type)
        val right = part(if (scalarSide == 1) scalar else type)
        Expr(
          type,
          { wrapNode(type, Binary(operator, left.trace(this).e, right.trace(this).e, type)) },
          {
            val a = left.run(this)
            val b = right.run(this)
            Components(type.components) { i ->
              val x = a[min(i, a.lastIndex)]
              val y = b[min(i, b.lastIndex)]
              when (operator) {
                "+" -> x + y
                "-" -> x - y
                else -> x * y
              }
            }
          },
        )
      }

      3 -> part(type).let { value ->
        Expr(
          type,
          { wrapNode(type, Unary("-", value.trace(this).e, type)) },
          { value.run(this).each { -it } },
        )
      }

      4 -> part(type).let { value ->
        Expr(type, { call("abs", type, value.trace(this)) }, { value.run(this).each(::abs) })
      }

      5 -> {
        val condition = condition(depth - 1, scope)
        val (a, b) = part(type) to part(type)
        Expr(
          type,
          {
            val (c, x, y) = listOf(condition, a, b).map { it.trace(this).e }
            wrapNode(type, Select(c, x, y, type))
          },
          {
            val (c, x, y) = listOf(condition, a, b).map { it.run(this) }
            if (isTrue(c)) x else y
          },
        )
      }

      6 -> {
        val parts = listOf(part(type), part(type), part(ShaderType.Float1))
        Expr(
          type,
          { call("mix", type, *parts.map { it.trace(this) }.toTypedArray()) },
          {
            val (a, b, t) = parts.map { it.run(this) }
            Components(a.size) { a[it] * (1 - t[0]) + b[it] * t[0] }
          },
        )
      }

      7, 8 -> built(type, ::part)

      9 -> if (isStraight) leaf(type, scope) else choice(type, depth, scope)

      else -> leaf(type, scope)
    }
  }

  /** A [type] made of values of other types. */
  private fun built(type: ShaderType, part: (ShaderType) -> Expr): Expr = when (type) {
    ShaderType.Float1 -> if (random.nextBoolean()) {
      swizzle(
        part(ShaderType.Float3),
        "z",
        type,
      )
    } else {
      box(part)
    }

    ShaderType.Float2 -> swizzle(part(ShaderType.Float3), "zx", type)

    ShaderType.Float3 -> vector(type, part(ShaderType.Float2), part(ShaderType.Float1))

    ShaderType.Float4 -> vector(type, part(ShaderType.Float2), part(ShaderType.Float2))

    ShaderType.Half1 -> swizzle(part(ShaderType.Half4), "g", type)

    ShaderType.Half3 -> swizzle(part(ShaderType.Half4), "rgb", type)

    ShaderType.Half4 -> if (random.nextBoolean()) {
      sample(
        part(ShaderType.Float2),
      )
    } else {
      vector(type, part(ShaderType.Half3), part(ShaderType.Half1))
    }

    ShaderType.Bool -> error("conditions are not built from values")
  }

  private fun swizzle(value: Expr, components: String, type: ShaderType) = Expr(
    type,
    { wrapNode(type, Swizzle(value.trace(this).e, components, type)) },
    {
      val from = value.run(this)
      Components(components.length) {
        from[max("xyzw".indexOf(components[it]), "rgba".indexOf(components[it]))]
      }
    },
  )

  private fun vector(type: ShaderType, first: Expr, second: Expr) = Expr(
    type,
    { call(type.name.lowercase().removeSuffix("1"), type, first.trace(this), second.trace(this)) },
    { first.run(this) + second.run(this) },
  )

  /** A function of the library that is not a built-in one of the shader language. */
  private fun box(part: (ShaderType) -> Expr): Expr {
    val (at, size, radius) = listOf(
      ShaderType.Float2,
      ShaderType.Float2,
      ShaderType.Float1,
    ).map(part)
    return Expr(
      ShaderType.Float1,
      {
        sdRoundedBox(
          at.trace(this) as Float2,
          size.trace(this) as Float2,
          radius.trace(this) as Float1,
        )
      },
      {
        val (p, half, r) = listOf(at, size, radius).map { it.run(this) }
        val x = abs(p[0]) - half[0] + r[0]
        val y = abs(p[1]) - half[1] + r[0]
        floatArrayOf(hypot(max(x, 0f), max(y, 0f)) + min(max(x, y), 0f) - r[0])
      },
    )
  }

  private fun sample(at: Expr) = Expr(
    ShaderType.Half4,
    { content.eval(at.trace(this) as Float2 * 12f) },
    {
      val (x, y) = at.run(this).map { it * 12f }
      sampledContent(x, y).let { floatArrayOf(it.r, it.g, it.b, coverage(x) * coverage(y)) }
    },
  )

  /** How much of a sample at [position] lies inside the content, along one axis. */
  private fun coverage(position: Float): Float =
    (position + 0.5f).coerceIn(0f, 1f) * (CORPUS_SIZE + 0.5f - position).coerceIn(0f, 1f)

  /** A `branch`, or a `When` with up to [MAX_CASES] cases. */
  private fun choice(type: ShaderType, depth: Int, scope: Scope): Expr {
    class Case(val condition: Expr, val steps: List<Step>, val value: Expr)

    val isBranch = random.nextBoolean()
    val count = if (isBranch ||
      random.nextInt(3) > 0
    ) {
      1 + random.nextInt(2)
    } else {
      random.nextInt(MAX_CASES) + 1
    }
    val cases = List(if (isBranch) 1 else count) {
      val condition = condition(if (count > 2) 0 else depth - 1, scope)
      val (steps, inner) = block(scope, if (count > 2) 0 else random.nextInt(2))
      Case(condition, steps, expression(type, if (count > 2) 0 else depth - 1, inner))
    }
    val (lastSteps, inner) = block(scope, random.nextInt(2))
    val last = expression(type, depth - 1, inner)
    fun Body.trace(steps: List<Step>, value: Expr): ShaderValue {
      steps.forEach { it.trace(this) }
      return value.trace(this)
    }
    return Expr(
      type,
      {
        val body = this
        if (isBranch) {
          val case = cases.single()
          branch<ShaderValue>(case.condition.trace(this) as Bool) {
            trace(case.steps, case.value)
          } Else
            {
              trace(lastSteps, last)
            }
        } else {
          When<ShaderValue> {
            for (case in cases) {
              (case.condition.trace(body) as Bool) then
                { trace(case.steps, case.value) }
            }
            otherwise { trace(lastSteps, last) }
          }
        }
      },
      {
        // The body reads every condition before the shader takes a case.
        val conditions = cases.map { isTrue(it.condition.run(this)) }
        val case = cases.getOrNull(conditions.indexOf(true))
        (case?.steps ?: lastSteps).forEach { it.run(this) }
        (case?.value ?: last).run(this)
      },
    )
  }

  private fun condition(depth: Int, scope: Scope): Expr {
    val kind = if (depth <= 0) 3 else random.nextInt(6)
    if (kind <= 1) {
      val (a, b) = condition(depth - 1, scope) to condition(depth - 1, scope)
      return Expr(
        ShaderType.Bool,
        { Bool(Comparison(if (kind == 0) "&&" else "||", a.trace(this).e, b.trace(this).e)) },
        {
          val (x, y) = isTrue(a.run(this)) to isTrue(b.run(this))
          truth(if (kind == 0) x && y else x || y)
        },
      )
    }
    if (kind == 2) {
      val value = condition(depth - 1, scope)
      return Expr(
        ShaderType.Bool,
        { Bool(Unary("!", value.trace(this).e, ShaderType.Bool)) },
        { truth(!isTrue(value.run(this))) },
      )
    }
    if (kind == 4 &&
      scope.locals.any { it.second == ShaderType.Bool }
    ) {
      return leaf(ShaderType.Bool, scope)
    }
    val value = expression(ShaderType.Float1, depth - 1, scope)
    // Unlikely results of the arithmetic, so that rounding seldom decides.
    val limit = listOf(0.1291f, 0.3337f, 0.6173f, 0.9113f).random(random)
    return Expr(
      ShaderType.Bool,
      { Bool(Comparison(">", value.trace(this).e, Literal(limit))) },
      { truth(value.run(this)[0] > limit) },
    )
  }

  private fun leaf(type: ShaderType, scope: Scope): Expr {
    val locals = scope.locals.filter { it.second == type }
    val values = scope.values.filter { it.second == type }
    val kind = random.nextInt(10)
    if (kind < 5 && locals.isNotEmpty()) {
      return readLocal(locals.random(random).first, type)
    }
    if (kind < 8 && values.isNotEmpty()) {
      return readValue(values.random(random).first, type)
    }
    return when (type) {
      ShaderType.Float1 -> float(scope)

      ShaderType.Float2 -> if (scope.isFunction) {
        constant(type, 0.5f, 0.75f) { uniforms.shift }
      } else {
        Expr(type, { xy * (1f / 16f) }, { floatArrayOf(x / 16f, y / 16f) })
      }

      ShaderType.Float3 -> constant(type, 0.25f, 0.5f, 1f) { uniforms.scale }

      ShaderType.Float4 -> constant(type, 0.25f, 0.5f, 0.75f, 1f) { uniforms.four }

      ShaderType.Half1 -> NUMBERS.random(random).let { constant(type, it) { half(it + change) } }

      ShaderType.Half3 -> constant(type, 1f, 128 / 255f, 64 / 255f) { uniforms.tint.rgb }

      ShaderType.Half4 -> constant(type, 1f, 128 / 255f, 64 / 255f, 1f) { uniforms.tint }

      ShaderType.Bool -> condition(0, scope)
    }
  }

  private fun float(scope: Scope): Expr {
    val type = ShaderType.Float1
    val index = random.nextInt(4)
    if (scope.loops.isNotEmpty() && random.nextBoolean()) {
      val loop = scope.loops.random(random)
      return Expr(
        type,
        { uniforms.weight(values.getValue(loop) as LoopIndex) },
        { floatArrayOf((values.getValue(loop)[0] + 1) * 0.1f) },
      )
    }
    if (!scope.isFunction && random.nextBoolean()) {
      return Expr(type, { xy.x * (1f / 16f) }, { floatArrayOf(x / 16f) })
    }
    return when (random.nextInt(4)) {
      0 -> constant(type, 0.5f) { uniforms.gain }
      1 -> constant(type, (index + 1) * 0.1f) { uniforms.weight(index) }
      2 -> constant(type, 0.75f) { uniforms.count * 0.25f }
      else -> NUMBERS.random(random).let { constant(type, it) { number(it + change) } }
    }
  }

  private fun constant(type: ShaderType, vararg value: Float, trace: Body.() -> ShaderValue) =
    Expr(type, trace) { value }

  private companion object {
    const val MAX_STEPS = 14
    const val MAX_CASES = 24
    val TYPES = ShaderType.entries
    val FUNCTION_TYPES = listOf(ShaderType.Float1, ShaderType.Float2, ShaderType.Half4)
    val OPERATORS = listOf("+", "-", "*")
    val NUMBERS = listOf(0f, 0.25f, 0.5f, 0.75f, 1f, -0.5f, 1.5f, 2f)
    val NAMES: List<KProperty<*>> = listOf(Names::first, Names::second, Names::third)
  }
}

private object Names {
  val first = 1
  val second = 2
  val third = 3
}

private fun isTrue(condition: Components) = condition[0] != 0f

private fun truth(value: Boolean): Components = floatArrayOf(if (value) 1f else 0f)

private inline fun Components.each(transform: (Float) -> Float): Components =
  Components(size) { transform(this[it]) }

private fun number(value: Float) = Float1(Literal(value))

private fun call(name: String, type: ShaderType, vararg arguments: ShaderValue): ShaderValue =
  wrapNode(type, Call(name, arguments.map { it.e }, type))

@Suppress("UNCHECKED_CAST")
private fun declareLocal(value: ShaderValue): ShaderLocal<ShaderValue> = when (value.e.type) {
  ShaderType.Float1 -> local(value as Float1)
  ShaderType.Float2 -> local(value as Float2)
  ShaderType.Float3 -> local(value as Float3)
  ShaderType.Float4 -> local(value as Float4)
  ShaderType.Half1 -> local(value as Half1)
  ShaderType.Half3 -> local(value as Half3)
  ShaderType.Half4 -> local(value as Half4)
  ShaderType.Bool -> local(value as Bool)
} as ShaderLocal<ShaderValue>

@Suppress("UNCHECKED_CAST")
private fun tokenOf(type: ShaderType): ShaderValueType<ShaderValue> = when (type) {
  ShaderType.Float1 -> Float1
  ShaderType.Float2 -> Float2
  ShaderType.Float3 -> Float3
  ShaderType.Float4 -> Float4
  ShaderType.Half1 -> Half1
  ShaderType.Half3 -> Half3
  ShaderType.Half4 -> Half4
  ShaderType.Bool -> error("a shader function takes no condition")
} as ShaderValueType<ShaderValue>
