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
 * Reads the source that the library writes, AGSL or its GLSL ES translation, and computes the [Term] that it
 * returns. It is made for this test and shares no code with the library, so that both do not make the same mistake.
 *
 * It reads the syntax that the DSL writes. A read of a variable that has no value or is not in scope is an error. It
 * does not check types, so a compiler has to accept the source as well. A `float(v)` of a vector `v` would count as
 * `v`.
 *
 * Vectors stay whole: a swizzle and a constructor are operations like any other. A conversion between `half` and
 * `float` is not there, because this compares formulas and not their precision.
 */
internal class ShaderSource(text: String) {
  private val tokens = TOKEN.findAll(text.replace(COMMENT, " ")).map { it.value }.toList()
  private var next = 0

  private val functions = HashMap<String, Function>()
  private val globals = ArrayList<Declare>()
  private val uniforms = HashSet<String>()

  init {
    while (next < tokens.size) topLevel()
  }

  /** What the shader returns on the current path of [paths]. */
  fun run(terms: Terms, paths: Paths): Term {
    val run = Run(terms, paths)
    globals.forEach { run.globals[it.name] = run.compute(it.value!!, run.globals) }
    val main = if ("_glesMain" in functions) "_glesMain" else "main"
    return run.call(functions.getValue(main), listOf(terms.of("xy"))) as Term
  }

  // Syntax

  private sealed interface Node

  private class Number(val text: String) : Node

  private class Name(val name: String) : Node

  private class Operation(val operation: String, val operands: List<Node>) : Node

  private class Choice(val condition: Node, val first: Node, val second: Node) : Node

  private sealed interface Step

  private class Declare(val name: String, val value: Node?) : Step

  private class Write(val name: String, val value: Node) : Step

  private class Branch(val condition: Node, val first: Step, val second: Step?) : Step

  private class Repeat(
    val start: Declare,
    val condition: Node,
    val update: String,
    val body: Step,
  ) : Step

  private class Group(val steps: List<Step>) : Step

  private class Return(val value: Node) : Step

  private object Break : Step

  private class Function(val parameters: List<String>, val body: Step)

  private fun at(text: String) = tokens.getOrNull(next) == text

  private fun skip(text: String) = at(text).also { if (it) next++ }

  private fun expect(text: String) = check(skip(text)) {
    "'$text' expected in ${tokens.subList(maxOf(0, next - 8), minOf(tokens.size, next + 4))}"
  }

  private fun topLevel() {
    if (skip("layout")) {
      next =
        tokens.withIndex().first { it.index > next && it.value == ")" }.index + 1
    }
    if (skip("uniform")) {
      val end = (next until tokens.size).first { tokens[it] == ";" }
      // The size of an array is after its type.
      uniforms += tokens[end - 1]
      next = end + 1
      return
    }
    val isConstant = skip("const")
    check(tokens[next] in TYPES || tokens[next] == "void") { "not a declaration: ${tokens[next]}" }
    if (isConstant || tokens[next + 2] != "(") {
      globals += declaration()
      return
    }
    next++
    val name = tokens[next++]
    expect("(")
    val parameters = ArrayList<String>()
    while (!skip(")")) {
      next++
      parameters += tokens[next++]
      skip(",")
    }
    check(functions.put(name, Function(parameters, step())) == null) {
      "two functions called $name"
    }
  }

  private fun declaration(): Declare {
    next++
    val name = tokens[next++]
    val value = if (skip("=")) expression() else null
    expect(";")
    return Declare(name, value)
  }

  private fun step(): Step = when {
    skip("{") -> Group(buildList { while (!skip("}")) add(step()) })

    skip("if") -> {
      expect("(")
      val condition = expression()
      expect(")")
      val first = step()
      Branch(condition, first, if (skip("else")) step() else null)
    }

    skip("for") -> {
      expect("(")
      val start = declaration()
      val condition = expression()
      expect(";")
      val counter = tokens[next++]
      expect("++")
      expect(")")
      Repeat(start, condition, counter, step())
    }

    skip("return") -> Return(expression()).also { expect(";") }

    skip("break") -> Break.also { expect(";") }

    tokens[next] in TYPES -> declaration()

    else -> {
      val name = tokens[next++]
      expect("=")
      Write(name, expression()).also { expect(";") }
    }
  }

  private fun expression(): Node {
    val condition = binary(0)
    if (!skip("?")) return condition
    val first = expression()
    expect(":")
    return Choice(condition, first, expression())
  }

  private fun binary(level: Int): Node {
    if (level == OPERATORS.size) return unary()
    var left = binary(level + 1)
    while (tokens[next] in OPERATORS[level]) {
      left = Operation(tokens[next++], listOf(left, binary(level + 1)))
    }
    return left
  }

  private fun unary(): Node = when {
    skip("-") -> Operation("-", listOf(unary()))
    skip("!") -> Operation("!", listOf(unary()))
    else -> member()
  }

  private fun member(): Node {
    var value = primary()
    while (true) {
      value = when {
        skip("[") -> Operation("[]", listOf(value, expression())).also { expect("]") }

        skip(".") -> {
          val member = tokens[next++]
          if (member == "eval") {
            Operation("eval", listOf(value) + arguments())
          } else {
            val parts = member.map { "xyzw"[maxOf("xyzw".indexOf(it), "rgba".indexOf(it))] }
            Operation("." + parts.joinToString(""), listOf(value))
          }
        }

        else -> return value
      }
    }
  }

  private fun primary(): Node {
    if (skip("(")) return expression().also { expect(")") }
    val token = tokens[next++]
    return when {
      token[0].isDigit() || token[0] == '.' -> Number(token)
      at("(") -> Operation("$token()", arguments())
      else -> Name(token)
    }
  }

  private fun arguments(): List<Node> = buildList {
    expect("(")
    while (!skip(")")) {
      add(expression())
      if (!at(")")) expect(",")
    }
  }

  // Meaning

  /** The variables of a block. `null` stands for a variable without a value. */
  private class Variables(val outer: Variables?) {
    val values = HashMap<String, Any?>()

    fun holder(name: String): Variables? = if (name in values) this else outer?.holder(name)

    operator fun set(name: String, value: Any?) {
      check(name !in values) { "$name is declared twice" }
      values[name] = value
    }
  }

  private object Broken

  /** One call of the shader. A value is a [Term], or an [Int] for the counter of a loop. */
  private inner class Run(private val terms: Terms, private val paths: Paths) {
    val globals = Variables(null)

    fun call(function: Function, arguments: List<Any>): Any {
      check(function.parameters.size == arguments.size) { "wrong number of arguments" }
      val variables = Variables(globals)
      function.parameters.zip(arguments) { name, argument -> variables[name] = argument }
      return checkNotNull(runInside(function.body, variables)) { "a function without a result" }
    }

    /** Runs the block of a function or a loop, which is one scope with its parameters or its counter. */
    private fun runInside(block: Step, variables: Variables): Any? =
      (block as Group).steps.firstNotNullOfOrNull { run(it, variables) }

    /** What [step] returns, [Broken] when it leaves the loop, or `null` when the next step runs. */
    private fun run(step: Step, variables: Variables): Any? {
      when (step) {
        is Declare -> variables[step.name] = step.value?.let { compute(it, variables) }

        is Write -> {
          val holder = checkNotNull(variables.holder(step.name)) { "${step.name} is not in scope" }
          check(holder !== globals) { "a write to ${step.name}" }
          holder.values[step.name] = compute(step.value, variables)
        }

        is Return -> return compute(step.value, variables)

        is Break -> return Broken

        is Group -> return runInside(step, Variables(variables))

        is Branch -> {
          val taken = if (isTrue(step.condition, variables)) step.first else step.second
          if (taken != null) return run(taken, variables)
        }

        is Repeat -> {
          val inner = Variables(variables)
          run(step.start, inner)
          while (isTrue(step.condition, inner)) {
            // The body must not declare the counter again.
            val iteration = Variables(inner)
            iteration[step.update] = inner.values[step.update]
            val result = runInside(step.body, iteration)
            if (result === Broken) break
            if (result != null) return result
            inner.values[step.update] = inner.values[step.update] as Int + 1
          }
        }
      }
      return null
    }

    private fun isTrue(condition: Node, variables: Variables): Boolean =
      compute(condition, variables).let { it as? Boolean ?: paths.holds(it as Term) }

    fun compute(node: Node, variables: Variables): Any = when (node) {
      is Number ->
        node.text.toIntOrNull() ?: terms.of(node.text.toFloat())

      is Name -> read(node.name, variables)

      is Choice -> compute(
        if (isTrue(node.condition, variables)) node.first else node.second,
        variables,
      )

      is Operation -> operate(node.operation, node.operands, variables)
    }

    private fun read(name: String, variables: Variables): Any {
      // The translation declares the resolution under its own name.
      if (name == "_glesResolution") return terms.of("mirageResolution")
      if (name == "true" || name == "false") return terms.of(name)
      val holder = variables.holder(name)
      if (holder == null) {
        check(name in uniforms) { "$name is not in scope" }
        return terms.of(name)
      }
      return checkNotNull(holder.values[name]) { "$name is read before it has a value" }
    }

    private fun operate(operation: String, nodes: List<Node>, variables: Variables): Any {
      if (operation == "eval") {
        val (sampler, position) = nodes
        check(nodes.size == 2 && (sampler as? Name)?.name == "content") { "an unknown sampler" }
        return sample(compute(position, variables))
      }
      val values = nodes.map { compute(it, variables) }
      if (operation == "_glesSampleContent()") return sample(values[0])
      functions[operation.removeSuffix("()")]?.let { return call(it, values) }
      if (operation == "[]") return terms.of("[${values[1] as Int}]", values[0] as Term)
      val whole = values.filterIsInstance<Int>()
      if (operation == "<" && whole.size == 2) return whole[0] < whole[1]
      val name = operation.removeSuffix("()")
      val size = if (operation.endsWith("()")) TYPES[name] else null
      if (size == 1) {
        val value = values.single()
        return if (value is Int) terms.of(value.toFloat()) else value
      }
      check(size != 0) { "a conversion to $name" }
      // A whole number in the place of a real one is an error in GLSL ES.
      val operands = values.map { checkNotNull(it as? Term) { "$it is not a real number" } }
      return terms.of(if (size == null) operation else "vector$size", *operands.toTypedArray())
    }

    private fun sample(position: Any) = terms.of("content", position as Term)
  }

  private companion object {
    val COMMENT = Regex("""//[^\n]*|/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL)
    val TOKEN = Regex(
      """[A-Za-z_]\w*|(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?|\+\+|--|&&|\|\||[<>=!]=|[^\s\w]""",
    )
    val OPERATORS = listOf(
      setOf("||"),
      setOf("&&"),
      setOf("==", "!="),
      setOf("<", ">", "<=", ">="),
      setOf("+", "-"),
      setOf("*", "/"),
    )

    /** How many numbers a value of the type has, or 0 for a type that is not made of real numbers. */
    val TYPES: Map<String, Int> = buildMap {
      for (name in listOf("float", "half")) {
        put(name, 1)
        for (size in 2..4) put("$name$size", size)
      }
      for (size in 2..4) put("vec$size", size)
      put("int", 0)
      put("bool", 0)
    }
  }
}
