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
package com.skydoves.cloudy.edsl

import com.skydoves.cloudy.internal.warn
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.math.abs

/** The source of a recorded body of [shape]. It reads the [lifted] numbers from `float4` uniforms, four from each. */
internal class Kernel(val source: String, val lifted: List<Float>, val shape: Shape)

/**
 * The kernels of the bodies that run whenever a modifier is made. Recording a body is cheap, and writing its
 * source is not, so a body that records what an earlier one did takes the source from here.
 *
 * Bodies that differ only in their numbers share an entry. A number that differs becomes a uniform, which
 * costs one more source and not one for each value.
 */
@OptIn(ExperimentalAtomicApi::class)
internal object KernelCache {
  private const val CAPACITY = 256

  /**
   * The first [numbers] of a recording, the places of the [lifted] ones, and the source that reads those. If the
   * source [readsZero], a zero comes after them.
   */
  private class Entry(
    val numbers: List<Float>,
    val lifted: List<Int>,
    val readsZero: Boolean,
    val source: String,
  )

  private val entries = AtomicReference<Map<Shape, Entry>>(emptyMap())

  /** How many sources were written, for tests. */
  var written: Int = 0
    private set

  /**
   * The kernel of what [context] recorded with [result]. [write] prints a module, given how many `float4`
   * uniforms it reads after those of [context].
   */
  fun kernelOf(
    kind: String,
    context: TraceContext,
    result: Expression,
    write: (ShaderModule, vectors: Int) -> String,
  ): Kernel {
    val recording = Recording(kind, context, result)
    val numbers = recording.literals.map { it.value }
    while (true) {
      val known = entries.load()
      val entry = known[recording.shape]
      val before = entry?.lifted.orEmpty()
      val changed = numbers.indices.filter { i ->
        val differs = entry != null && entry.numbers[i] != numbers[i]
        i !in before && (differs || i in recording.unwritable)
      }
      if (entry != null && changed.isEmpty()) return entry.kernelFor(recording, numbers)

      val lifted = before + changed
      val (module, readsZero) = module(context, result, lifted.map { recording.literals[it] })
      val source = write(module, vectors(lifted.size + if (readsZero) 1 else 0))
      written++
      val isFull = entry == null && known.size >= CAPACITY
      val others = if (isFull) known - known.keys.first() else known
      val new = Entry(entry?.numbers ?: numbers, lifted, readsZero, source)
      if (!entries.compareAndSet(known, others + (recording.shape to new))) continue
      if (entry != null && before.isEmpty()) {
        warnChangedNumber(entry.numbers[changed.first()], numbers[changed.first()])
      }
      return new.kernelFor(recording, numbers)
    }
  }

  private fun Entry.kernelFor(recording: Recording, numbers: List<Float>): Kernel {
    val read = lifted.map { numbers[it] } + if (readsZero) listOf(0f) else emptyList()
    val padding = List(vectors(read.size) * 4 - read.size) { 0f }
    return Kernel(source, read + padding, recording.shape)
  }

  private fun vectors(numbers: Int): Int = (numbers + 3) / 4

  /**
   * The finished shader, which reads the [lifted] numbers from uniforms, and whether it also reads a zero. The
   * nodes of the body stay as they are, because a value outside of the body can be in several shaders.
   *
   * Skia calculates with the numbers in a source, on a GPU also through variables and functions. It refuses a
   * divisor that turns out to be zero, and a GPU can refuse a result that is too small for a normal float. Which
   * results Skia gets to see depends on what it can simplify. It does not know the value of a uniform, so where
   * this could happen, a uniform that is always zero is added: to a divisor, to a factor of a tiny product, and
   * to an argument of a built-in function that gets nothing but numbers.
   */
  private fun module(
    context: TraceContext,
    result: Expression,
    lifted: List<Literal>,
  ): Pair<ShaderModule, Boolean> {
    val firstSlot = context.uniforms.schemaEntries.size
    val places = lifted.withIndex().associate { (index, literal) -> Identity(literal) to index }
    val functions = context.helpers.map { it.name }.toSet()
    val parameters = context.helpers.flatMap { helper -> helper.params.map { it.first } }.toSet()
    val known = HashMap<Identity, Boolean>()

    /** Whether Skia could know the value of [node], or a part of it. */
    fun hasNumber(node: Expression): Boolean = known.getOrPut(Identity(node)) {
      when (node) {
        is Literal, is VarRef -> true
        is Argument -> node.name in parameters
        is Call -> node.functionName in functions || children(node).any(::hasNumber)
        else -> children(node).any(::hasNumber)
      }
    }

    fun read(place: Int) = Swizzle(
      UniformRef(firstSlot + place / 4, ShaderType.Float4),
      "xyzw"[place % 4].toString(),
      ShaderType.Float1,
    )

    var readsZero = false
    fun plusZero(node: Expression): Expression {
      readsZero = true
      return Binary("+", node, read(lifted.size), node.type)
    }

    val module = context.finish(result).replacing(
      after = { node ->
        when {
          node is Binary && node.operator == "/" && hasNumber(node.right) &&
            !node.right.isSafeDivisor() ->
            node.copy(right = plusZero(node.right))

          node is Binary && node.isTooSmall() -> node.copy(right = plusZero(node.right))

          node is Call && node.functionName !in functions && node.isNumber() ->
            node.copy(args = listOf(plusZero(node.args.first())) + node.args.drop(1))

          else -> node
        }
      },
    ) { node -> places[Identity(node)]?.let(::read) }
    return module to readsZero
  }

  /**
   * Whether this is nothing but numbers that Skia can divide by. It multiplies by the reciprocal instead, and a
   * GPU can refuse the one of a huge number, which is too small for a normal float.
   */
  private fun Expression.isSafeDivisor(): Boolean =
    numbers?.all { it != null && abs(it) in 1e-37f..1e37f } == true

  /** Whether Skia, which calculates with doubles, could get a number here that is too small for a normal float. */
  private fun Binary.isTooSmall(): Boolean {
    val by = right.numbers.orEmpty().filterNotNull().map { it.toDouble() }
    return left.numbers.orEmpty().filterNotNull().any { from ->
      by.any {
        val result = when (operator) {
          "*" -> from * it
          "/" -> from / it
          "+" -> from + it
          "-" -> from - it
          else -> 0.0
        }
        result != 0.0 && abs(result) < SMALLEST_LITERAL
      }
    }
  }

  /** Whether Skia knows all arguments of this built-in function, and so its value. A constructor calculates nothing. */
  private fun Call.isNumber(): Boolean = functionName != typeToken(type) && args.isNotEmpty() &&
    args.all { arg -> arg.numbers?.all { it != null } == true }

  private fun warnChangedNumber(from: Float, to: Float) = warn(
    "Two shaders differ only in a number, $from and $to. If it changes while the app runs, pass " +
      "it as uniform { … }: that needs no recomposition and no second shader.",
  )
}

/**
 * What a body recorded, as a flat list without its numbers. It outlives the body in the cache, so it must not
 * lead to a value of the app.
 */
internal class Shape(val parts: List<Any>) {
  private val hash = parts.hashCode()

  override fun hashCode(): Int = hash

  override fun equals(other: Any?): Boolean =
    this === other || (other is Shape && hash == other.hash && parts == other.parts)
}

/**
 * Lists what a body recorded. Bodies with one [shape] have the same source, apart from their [literals]. Each
 * node is in the list once, and a later use is its number, so that a graph with many paths stays short and a
 * node that is used twice differs from two nodes that look alike.
 *
 * A value of another shader or function is an error here, because a body whose source is known already is
 * never [finished][TraceContext.finish], which would find it.
 */
private class Recording(
  kind: String,
  private val context: TraceContext,
  private val result: Expression,
) {
  private val parts = ArrayList<Any>(128)
  private val places = HashMap<Identity, Int>()
  private var needsCheck = false

  val literals = mutableListOf<Literal>()

  /** The literals that a source cannot have: NaN and infinity. */
  val unwritable = mutableSetOf<Int>()

  init {
    parts += kind
    context.uniforms.schemaEntries.forEach { parts += it.glslType }
    for (helper in context.helpers) {
      parts += helper.name
      parts += helper.returnType
      helper.params.forEach { parts += it.second }
      add(helper.body)
      add(helper.returnExpr)
    }
    needsCheck = false // The arguments of a helper have been checked and lost their function.
    add(context.statements)
    add(result)
    if (needsCheck) context.finish(result)
  }

  val shape = Shape(parts)

  private fun add(statements: List<Statement>) {
    parts += statements.size
    for (statement in statements) {
      when (statement) {
        is Assign -> add("val", statement.name).also { add(statement.value) }

        is DeclareLocal -> add("var", statement.name).also { parts += statement.declaredType }

        is Reassign -> add("=", statement.name).also { add(statement.value) }

        is ReadMark -> add(statement.read)

        is EarlyReturn -> {
          parts += "return"
          add(statement.condition)
          add(statement.body)
          add(statement.value)
        }

        is IfBlock -> {
          parts += "if"
          add(statement.condition)
          add(statement.body)
          add(statement.elseBody)
        }

        is LoopStatement -> {
          add("for", statement.indexName)
          parts += statement.maxIterations
          add(statement.count)
          add(statement.body)
        }
      }
    }
  }

  private fun add(kind: String, name: String) {
    parts += kind
    parts += name
  }

  private fun add(node: Expression) {
    val key = Identity(node)
    val known = places[key]
    if (known != null) {
      parts += known
      return
    }
    parts += node.type
    when (node) {
      is Literal -> {
        parts += "number"
        if (!node.value.isFinite()) unwritable += literals.size
        literals += node
      }

      is UniformRef -> add("uniform", node)

      is UniformIndexRef -> add("element", node).also { parts += node.index }

      is UniformLoopIndexRef -> add("element at", node).also { add(node.index) }

      is StandardUniform -> parts += node.uniform.uniformName

      is Argument -> {
        add("argument", node.name)
        needsCheck = needsCheck || node.function !== context.function
      }

      is Binary -> {
        parts += node.operator
        add(node.left)
        add(node.right)
      }

      is Unary -> add("unary", node.operator).also { add(node.operand) }

      is Comparison -> {
        add("compare", node.operator)
        add(node.left)
        add(node.right)
      }

      is Call -> {
        add("call", node.functionName)
        parts += node.args.size
        node.args.forEach(::add)
        needsCheck = needsCheck || (node.helperOf != null && node.helperOf !== context)
      }

      is Swizzle -> add("swizzle", node.components).also { add(node.base) }

      is Select -> {
        parts += "select"
        add(node.condition)
        add(node.ifTrue)
        add(node.ifFalse)
      }

      is SampleContent -> parts.add("content").also { add(node.coord) }

      is SampleTexture -> {
        parts += "texture"
        add(node.texture)
        add(node.coord)
      }

      is VarRef -> add("read", node.name)

      is VariableRead -> {
        add("read", node.variable.name)
        needsCheck = needsCheck || !context.owns(node.variable)
      }
    }
    places[key] = places.size
  }

  private fun add(kind: String, node: UniformNode) {
    parts += kind
    parts += node.slot
    needsCheck = needsCheck || (node.owner != null && node.owner !== context.uniforms)
  }
}
