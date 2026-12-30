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
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.UniformHandle

/**
 * Accumulates the statements a kernel body records as it runs — early-return [guard]s, [If] blocks,
 * and mutable-[local] reassignments — up to the final returned value. One flat [statements] list backs
 * the whole trace, including nested [If] bodies: [ifBlock] remembers the list length before running the
 * block and re-wraps whatever the block appended (in place, as one [IfBlock]) rather than routing to a
 * per-scope list. That splice is what lets a [local]'s reassignment (which always targets *this* list)
 * land correctly inside a nested `If` — a per-block child list would make the reassignment blind to
 * which block is currently open.
 *
 * @property uniforms The uniforms of the shader. The body can read no others.
 * @property takesAnyNumber Whether NaN, an infinite number and a division by the number 0 are recorded, for
 *   [KernelCache] to pass as uniforms. A body that runs for each modifier calculates with the numbers of the
 *   moment, such as a width that is 0 before the first layout.
 * @property outer The trace that this one interrupts, see [trace].
 */
internal class TraceContext(
  val uniforms: ShaderUniforms,
  val takesAnyNumber: Boolean = false,
  private val outer: TraceContext? = null,
) {
  /** Whether the body that [uniform] belongs to is running, or waits for this one. */
  fun isInBodyOf(uniform: UniformHandle): Boolean =
    uniforms.handles.getOrNull(uniform.slot) === uniform || outer?.isInBodyOf(uniform) == true

  val statements: MutableList<Statement> = mutableListOf()

  /**
   * User-defined helper functions the body called, de-duplicated by name so a
   * helper referenced more than once is still declared once. Spliced ahead of the kernel by the emitter.
   */
  val helpers: MutableList<HelperFunction> = mutableListOf()
  private var nextVarId = 0
  private val variables = mutableMapOf<String, TracedVariable>()

  /** The function whose body is running. */
  var function: TracedFunction = TracedFunction(null, ShaderType.Half4)
    private set

  /** Whether the body put a shader value into a set or a map. */
  var hasHashedValues: Boolean = false

  fun freshName(): String = "_v${nextVarId++}"

  fun newVariable(label: String): TracedVariable =
    TracedVariable(freshName(), label).also { variables[it.name] = it }

  /** Whether this trace made [variable], rather than the trace of another shader. */
  fun owns(variable: TracedVariable): Boolean = variables[variable.name] === variable

  fun labelOf(name: String): String = variables[name]?.label ?: "a value"

  /** Where the statements of the innermost open block start in [statements]. */
  private var blockStart = 0

  /** Reads [variable] here: later writes do not change the returned value. */
  fun read(variable: TracedVariable, type: ShaderType): Expression {
    val read = VariableRead(variable, type)
    statements += ReadMark(read)
    return read
  }

  /** The finished shader, once its body returned [result]. */
  fun finish(result: Expression): ShaderModule {
    val (body, value) = resolveReads(function, statements, result)
    return ShaderModule(body, value, helpers.toList())
  }

  /** The declarations already checked, each with its helper name; see [defineHelper]. */
  private val declarations = mutableListOf<Pair<String, Any>>()

  /** Helpers whose bodies are being traced right now, outermost first. */
  private val openHelpers = mutableListOf<Pair<String, Any>>()

  fun addHelper(helper: HelperFunction) {
    if (helpers.none { it.name == helper.name }) helpers += helper
  }

  /**
   * Registers the helper [name] the first time [declaration] is seen. Another declaration of a taken
   * name is traced too and must match the registered helper: a Kotlin function that declares its helper
   * locally re-declares it on every call, which is fine, but a different body would silently be dropped.
   */
  fun declareHelper(
    name: String,
    returnType: ShaderType,
    declaration: Any,
    traceBody: () -> HelperFunction,
  ) {
    if (name to declaration in declarations) return

    val open = openHelpers.indexOfFirst { it.first == name }
    if (open >= 0) {
      if (openHelpers[open].second != declaration) throw duplicateHelper(name)
      val cycle = openHelpers.drop(open).map { it.first } + name
      throw MirageShaderException(
        MirageDiagnosticCode.FUNCTION_CYCLE,
        "shader functions call each other in a cycle: ${cycle.joinToString(" -> ")}",
        "shaders cannot recurse; use loop or unroll instead",
      )
    }

    val caller = function
    openHelpers += name to declaration
    function = TracedFunction(name, returnType)
    try {
      rollingBackOnFailure {
        val helper = traceBody()
        val registered = helpers.find { it.name == name }
        if (registered != null && registered.shape() != helper.shape()) throw duplicateHelper(name)
        addHelper(helper)
        declarations += name to declaration
      }
    } finally {
      openHelpers.removeAt(openHelpers.lastIndex)
      function = caller
    }
  }

  /**
   * Runs [block] and, if it throws, forgets everything it recorded. A shader body may catch the failure
   * and go on, so a half-traced block must leave neither statements nor helpers behind.
   */
  fun <R> rollingBackOnFailure(block: () -> R): R {
    val recorded = listOf(statements, helpers, declarations)
    val sizes = recorded.map { it.size }
    try {
      return block()
    } catch (e: Throwable) {
      recorded.forEachIndexed { i, list ->
        if (list.size >
          sizes[i]
        ) {
          list.subList(sizes[i], list.size).clear()
        }
      }
      throw e
    }
  }

  private fun duplicateHelper(name: String) = MirageShaderException(
    MirageDiagnosticCode.RESERVED_IDENTIFIER,
    "shader function name '$name' is already used by a different shader function",
    "give each shader function in one shader its own name, and pass what differs between two " +
      "calls as a parameter",
  )

  /**
   * Traces a multi-statement helper body once, returning the statements it recorded and its returned
   * expression. Runs [block] against *this* trace (so intrinsics inside the helper — including calls to
   * *other* helpers — find the open trace and register on it), then splices out the statements [block]
   * appended so they land in the helper's own [HelperFunction.body], not the main kernel body. Mirrors
   * [ifBlock]'s splice, but yields the captured statements to the caller instead of re-wrapping them.
   *
   * A helper calling another helper registers that callee on this trace *before* the caller finishes
   * tracing (its intrinsic runs mid-[block]), so the shared [helpers] list ends up dependency-first —
   * every helper is appended after its callees, which is exactly the GLSL "declared before use" order.
   */
  fun <R> traceHelper(block: () -> R): Pair<List<Statement>, R> = rollingBackOnFailure {
    val start = statements.size
    val enclosingStart = blockStart
    blockStart = start
    val result = try {
      block()
    } finally {
      blockStart = enclosingStart
    }
    val recorded = statements.subList(start, statements.size)
    val body = recorded.toList()
    recorded.clear()
    body to result
  }

  /**
   * Runs [block], then folds every statement it appended into one [IfBlock] guarded by [condition] —
   * see the class KDoc for why this in-place splice, not a child scope, is what keeps a nested
   * reassignment landing inside the emitted `if`.
   */
  fun ifBlock(condition: Expression, block: () -> Unit): IfBlock =
    IfBlock(condition, splice("If", block)).also { statements += it }

  /** Gives [ifBlock], the statement recorded last, a block for the other case. */
  fun elseBlock(ifBlock: IfBlock, block: () -> Unit) {
    if (statements.size == blockStart || statements.last() !== ifBlock) {
      throw MirageShaderException(
        MirageDiagnosticCode.MISPLACED_ELSE,
        "'Else' does not directly follow its 'If'",
        "write it right after the block, as in 'If(condition) { ... } Else { ... }'",
      )
    }
    // Without the If when the block fails, because only the two together say what the body means.
    statements.removeAt(statements.lastIndex)
    statements += ifBlock.copy(elseBody = splice("Else", block))
  }

  /**
   * Records a bounded [LoopStatement]: runs [block] **once** at trace time (the surface [loop] passes it
   * a `float` index expression, not a live counter — the body is emitted, not unrolled) and folds the
   * statements it appended into the loop body, mirroring [ifBlock]'s in-place splice.
   */
  fun loop(count: Expression, maxIterations: Int, indexName: String, block: () -> Unit) {
    statements += LoopStatement(count, maxIterations, indexName, splice("loop", block))
  }

  /**
   * Runs [block], then removes and returns the statements it appended (the [ifBlock]/[loop] splice).
   * A block without any effect is an error: it usually assigns to a Kotlin variable, which the shader
   * cannot see and which would take the new value whatever the condition is.
   */
  private fun splice(intrinsic: String, block: () -> Unit): List<Statement> = rollingBackOnFailure {
    val (body, _) = traceHelper(block)
    if (!hasEffect(body, emptySet())) {
      throw MirageShaderException(
        MirageDiagnosticCode.EMPTY_BLOCK,
        "the block of '$intrinsic' changes nothing in the shader",
        "assign to a variable declared with 'var x by local(...)', or remove the block",
      )
    }
    body
  }

  /** Whether [statements] end the function or write to a variable other than those of [inside]. */
  private fun hasEffect(statements: List<Statement>, inside: Set<String>): Boolean {
    val declared = inside.toMutableSet()
    return statements.any { statement ->
      when (statement) {
        is Assign -> false.also { declared += statement.name }
        is DeclareLocal -> false.also { declared += statement.name }
        is Reassign -> statement.name !in declared
        is EarlyReturn -> true
        is IfBlock -> hasEffect(statement.body, declared) || hasEffect(statement.elseBody, declared)
        is LoopStatement -> hasEffect(statement.body, declared)
        is ReadMark -> false
      }
    }
  }
}
