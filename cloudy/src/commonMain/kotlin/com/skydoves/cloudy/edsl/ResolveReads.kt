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

package com.skydoves.cloudy.edsl

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.ScopeUniforms

/**
 * Finishes the trace of [function]: gives each [VariableRead] the value that its variable had when the
 * body read it, and checks that the function uses only its own values.
 *
 * A read becomes a plain reference to the variable, unless a write can happen between the read and the
 * last use of the value. Then a copy is declared at the read. A write in a conditional block counts even
 * though it may not run. A use inside a loop repeats, so for a value read before the loop every write in
 * the loop counts. The copy still goes to the read and not before the loop, where the variable may have
 * changed already.
 */
internal fun TraceContext.resolveReads(
  function: TracedFunction,
  statements: List<Statement>,
  result: Expression,
): Pair<List<Statement>, Expression> {
  val localReaders = LocalReaders()
  val timeline = Timeline(statements, result, localReaders)
  return ReadResolver(this, function, timeline, localReaders).run(statements, result)
}

/** When each read, use and write of one function happens, in the order of the source. */
private class Timeline(
  statements: List<Statement>,
  result: Expression,
  private val localReaders: LocalReaders,
) {
  private class Loop(val start: Int) {
    var end: Int = start
  }

  private var now = 0
  private val openLoops = mutableListOf<Loop>()
  private val marks = mutableMapOf<VariableRead, Int>()
  private val lastUses = mutableMapOf<VariableRead, Int>()
  private val loopUses = mutableMapOf<VariableRead, MutableSet<Loop>>()
  private val writes = mutableMapOf<String, MutableList<Int>>()

  init {
    visit(statements)
    use(result)
  }

  fun has(read: VariableRead): Boolean = read in marks

  fun needsCopy(read: VariableRead): Boolean {
    val start = marks[read] ?: return false
    val lastUse = lastUses[read] ?: return false
    val end = maxOf(lastUse, loopUses[read].orEmpty().maxOfOrNull { it.end } ?: 0)
    return writes[read.variable.name].orEmpty().any { it in (start + 1) until end }
  }

  private fun visit(statements: List<Statement>) {
    for (statement in statements) {
      now++
      when (statement) {
        is ReadMark -> marks[statement.read] = now

        is Assign -> use(statement.value)

        is DeclareLocal -> Unit

        is Reassign -> {
          use(statement.value)
          now++
          writes.getOrPut(statement.name) { mutableListOf() } += now
        }

        is EarlyReturn -> {
          use(statement.condition)
          visit(statement.body)
          use(statement.value)
        }

        is IfBlock -> {
          use(statement.condition)
          visit(statement.body)
          visit(statement.elseBody)
        }

        is LoopStatement -> {
          val loop = Loop(now)
          openLoops += loop
          // The loop compares its index to the count in every iteration.
          use(statement.count)
          visit(statement.body)
          openLoops.removeAt(openLoops.lastIndex)
          loop.end = ++now
        }
      }
    }
  }

  private fun use(node: Expression) {
    now++
    val seen = HashSet<Identity>()
    fun visit(node: Expression) {
      if (node !in localReaders || !seen.add(Identity(node))) return
      if (node is VariableRead) {
        lastUses[node] = now
        val start = marks[node] ?: return
        openLoops.firstOrNull { it.start > start }
          ?.let { loopUses.getOrPut(node) { mutableSetOf() } += it }
      }
      children(node).forEach(::visit)
    }
    visit(node)
  }
}

private class ReadResolver(
  private val trace: TraceContext,
  private val function: TracedFunction,
  private val timeline: Timeline,
  private val localReaders: LocalReaders,
) {
  /** The variables that the current block can use, with those of the enclosing blocks. */
  private val visible = mutableListOf<String>()
  private val copies = mutableMapOf<VariableRead, String>()

  /** The result for each node, so that a value used twice stays one node. */
  private val resolved = HashMap<Identity, Expression>()

  /** The checked nodes that no later statement has to check again. */
  private val checked = HashSet<Identity>()

  fun run(statements: List<Statement>, result: Expression): Pair<List<Statement>, Expression> =
    resolveAll(statements) to resolve(result)

  private fun resolveAll(statements: List<Statement>): List<Statement> =
    statements.mapNotNull { resolve(it) }

  private fun resolve(statement: Statement): Statement? = when (statement) {
    is ReadMark -> copyOf(statement.read)

    is Assign -> Assign(statement.name, resolve(statement.value)).also { visible += it.name }

    is DeclareLocal -> statement.also { visible += it.name }

    is Reassign -> {
      if (statement.name !in visible) throw outOfScope(trace.labelOf(statement.name), function)
      Reassign(statement.name, resolve(statement.value))
    }

    is EarlyReturn -> {
      val condition = resolve(statement.condition)
      inBlock { EarlyReturn(condition, resolveAll(statement.body), resolve(statement.value)) }
    }

    is IfBlock -> IfBlock(
      resolve(statement.condition),
      inBlock { resolveAll(statement.body) },
      inBlock { resolveAll(statement.elseBody) },
    )

    is LoopStatement -> {
      val count = resolve(statement.count)
      inBlock {
        visible += statement.indexName
        statement.copy(count = count, body = resolveAll(statement.body))
      }
    }
  }

  private fun <R> inBlock(block: () -> R): R {
    val outer = visible.size
    return block().also { while (visible.size > outer) visible.removeAt(visible.lastIndex) }
  }

  private fun copyOf(read: VariableRead): Statement? {
    if (!timeline.needsCopy(read)) return null
    val original = reference(read.variable.name, read)
    val name = trace.freshName()
    copies[read] = name
    visible += name
    return Assign(name, original)
  }

  private fun resolve(node: Expression): Expression {
    checkScope(node, HashSet())
    return rewrite(node)
  }

  /** Each use checks its locals again, because a value resolved in a block may be used after the block. */
  private fun checkScope(node: Expression, seen: HashSet<Identity>) {
    if (!(if (node in localReaders) seen else checked).add(Identity(node))) return
    when (node) {
      is VariableRead -> {
        if (!timeline.has(node)) throw outOfScope(node.variable.label, function)
        reference(copies[node] ?: node.variable.name, node)
      }

      is Argument -> if (node.function != null && node.function !== function) {
        throw outOfScope("'${node.name}'", function, node.function)
      }

      is Call -> {
        if (!hasHelper(node)) throw outOfScope("shader function '${node.functionName}'", function)
        node.args.forEach { checkScope(it, seen) }
      }

      else -> {
        if (node is UniformNode) checkOwner(node)
        if (node is Binary && node.operator == "/" && !trace.takesAnyNumber &&
          node.right.numbers.orEmpty().any { it == 0f }
        ) {
          throw MirageShaderException(
            MirageDiagnosticCode.NON_FINITE_LITERAL,
            "a shader divides by the number 0",
            "check the Kotlin calculation that gives the divisor",
          )
        }
        children(node).forEach { checkScope(it, seen) }
      }
    }
  }

  private fun checkOwner(node: UniformNode) {
    val owner = node.owner
    if (owner == null || owner === trace.uniforms) return
    if (owner is ScopeUniforms) {
      throw MirageShaderException(
        MirageDiagnosticCode.VALUE_OUT_OF_SCOPE,
        "the shader reads a uniform that the body of another shader declared",
        "call uniform in the body that uses it",
      )
    }
    val name = owner.schemaEntries[node.slot].name
    throw MirageShaderException(
      MirageDiagnosticCode.VALUE_OUT_OF_SCOPE,
      "the shader reads uniform '$name' of another ShaderUniforms object",
      "read the uniforms of this shader, which are the receiver of its body",
    )
  }

  private fun rewrite(node: Expression): Expression = resolved.getOrPut(Identity(node)) {
    when (node) {
      is VariableRead -> VarRef(copies[node] ?: node.variable.name, node.type)
      is Argument -> Argument(node.name, node.type)
      is UniformRef -> node.copy(owner = null)
      is UniformIndexRef -> node.copy(owner = null)
      is UniformLoopIndexRef -> node.copy(index = rewrite(node.index), owner = null)
      is Call -> Call(node.functionName, node.args.map(::rewrite), node.type)
      else -> withChildren(node, ::rewrite)
    }
  }

  /** Whether the function that [call] calls is declared in this shader, or is not user-defined. */
  private fun hasHelper(call: Call): Boolean = call.helperOf == null ||
    (call.helperOf === trace && trace.helpers.any { it.name == call.functionName })

  private fun reference(name: String, read: VariableRead): VarRef {
    if (name !in visible || !trace.owns(read.variable)) {
      throw outOfScope(read.variable.label, function)
    }
    return VarRef(name, read.type)
  }
}

/** [value] is used in [function], but belongs to a block that ended or to another function, [owner]. */
internal fun outOfScope(
  value: String,
  function: TracedFunction,
  owner: TracedFunction? = null,
): MirageShaderException {
  val user = function.name?.let { "shader function '$it'" } ?: "the shader body"
  val problem = when {
    owner == null -> "$user uses $value outside the block or function that it belongs to"
    owner.name == null -> "$user uses $value, which belongs to the shader body"
    else -> "$user uses $value, which belongs to shader function '${owner.name}'"
  }
  val hint = if (function.name != null) {
    "pass it to the function as a parameter"
  } else {
    "declare a local before the block, and write the value to it inside the block"
  }
  return MirageShaderException(MirageDiagnosticCode.VALUE_OUT_OF_SCOPE, problem, hint)
}
