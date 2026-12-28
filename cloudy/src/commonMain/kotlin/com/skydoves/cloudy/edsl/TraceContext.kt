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
import com.skydoves.cloudy.UniformFloatArray
import kotlin.reflect.KProperty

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
 */
internal class TraceContext(val uniforms: ShaderUniforms, val takesAnyNumber: Boolean = false) {
  val statements: MutableList<Statement> = mutableListOf()

  /**
   * User-defined helper functions the body called (Foil's `foilHash`), de-duplicated by name so a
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

/**
 * The trace this thread is running, or `null` outside a shader body. A slot rather than a parameter
 * threaded through every intrinsic, so a plain `val g = luma(src.rgb)` reads as ordinary Kotlin — the
 * intrinsics find the trace here. Each thread has its own, so shaders can be built on several threads at
 * once without mixing their statements.
 */
internal expect var currentTrace: TraceContext?

/**
 * Installs a fresh [TraceContext], runs [body] with [uniforms] as receiver so the body reads its uniform
 * handles bare, and returns the body's result paired with the recorded trace. Fails loudly if this thread
 * is already tracing (a shader built inside another's body), which would otherwise interleave two bodies'
 * statements into one list.
 */
internal fun <P : ShaderUniforms, R> trace(
  uniforms: P,
  takesAnyNumber: Boolean = false,
  body: P.() -> R,
): Pair<R, TraceContext> {
  if (currentTrace != null) {
    throw MirageShaderException(
      MirageDiagnosticCode.NESTED_TRACE,
      "a mirage shader body started while another was still tracing",
      "do not construct a MirageShader from inside another's body lambda",
    )
  }
  val ctx = TraceContext(uniforms, takesAnyNumber)
  currentTrace = ctx
  try {
    return uniforms.body() to ctx
  } finally {
    currentTrace = null
  }
}

/** The open trace, or a loud failure when an intrinsic that records a statement runs outside a body. */
internal fun activeTrace(): TraceContext = currentTrace ?: throw MirageShaderException(
  MirageDiagnosticCode.INTRINSIC_OUTSIDE_BODY,
  "a mirage intrinsic was used outside a shader body",
  "call it only inside the body lambda of a shader",
)

/**
 * `mirageTime` — the standard, name-gated animation clock (MirageCompiler.kt's STD_TIME). A top-level
 * value, not a trace member: it only mints a [StandardUniform] node (referencing it is what makes the
 * compiler emit the declaration), so it needs no open trace.
 */
@ExperimentalMirage
public val mirageTime: Float1 get() = Float1(StandardUniform("mirageTime", ShaderType.Float1))

/**
 * `mirageResolution` — the standard, name-gated render resolution (MirageCompiler.kt's STD_RESOLUTION),
 * a `float2` of the target size in px. Like [mirageTime]: a top-level value that only mints a
 * [StandardUniform] node, so referencing it is what makes the compiler emit the `uniform float2`
 * declaration; needs no open trace.
 */
@ExperimentalMirage
public val mirageResolution: Float2 get() =
  Float2(StandardUniform("mirageResolution", ShaderType.Float2))

/** The screen density: multiply a length in dp by it to get px, the unit of every shader position. */
@ExperimentalMirage
public val mirageDensity: Float1 get() =
  Float1(StandardUniform("mirageDensity", ShaderType.Float1))

/**
 * Ends the shader with the color [value] where [condition] is true. What [value] writes and samples runs
 * only there. In a [shaderFunction], it ends that function, which has to return a [Half4] then.
 */
@ExperimentalMirage
public fun guard(condition: Bool, value: () -> Half4) {
  val trace = activeTrace()
  val function = trace.function
  if (function.returnType != ShaderType.Half4) {
    throw MirageShaderException(
      MirageDiagnosticCode.FUNCTION_RETURN_TYPE_MISMATCH,
      "'guard' returns a Half4, but shader function '${function.name}' returns " +
        "${function.returnType.name}",
      "use select or branch for the returned value",
    )
  }
  val (body, color) = trace.traceHelper(value)
  trace.statements += EarlyReturn(condition.e, body, color.e)
}

/**
 * Runs [block] where [condition] is true. The block has to write to a [local] from outside the block, or
 * end the shader with a [guard]; otherwise it fails with [MirageDiagnosticCode.EMPTY_BLOCK]. An
 * assignment to an ordinary Kotlin variable is not part of the shader: it takes effect whatever the
 * condition is. A block that does both cannot be detected.
 *
 * `If(condition) { ... } Else { ... }` runs the second block where [condition] is false. Use [branch] or
 * [select] when the two cases only choose a value.
 */
@ExperimentalMirage
public fun If(condition: Bool, block: () -> Unit): IfStatement {
  val trace = activeTrace()
  return IfStatement(trace, trace.ifBlock(condition.e, block))
}

/** An [If] that may still get its [Else]. */
@ExperimentalMirage
public class IfStatement internal constructor(
  private val trace: TraceContext,
  private val statement: IfBlock,
) {
  /** Runs [block] where the condition of the [If] is false. It follows the same rules as the first block. */
  public infix fun Else(block: () -> Unit) {
    trace.elseBlock(statement, block)
  }
}

/**
 * `var pixel by local(initial)` declares a variable of the shader that the body reassigns with
 * `pixel = ...`. A read takes the value of that moment, so `val old = pixel` keeps its color when
 * `pixel` changes later.
 *
 * A variable belongs to the block and the function that declare it. A use outside of them fails with
 * [MirageDiagnosticCode.VALUE_OUT_OF_SCOPE].
 */
@ExperimentalMirage
public fun local(initial: Half4): ShaderLocal<Half4> = declareLocal(initial, Half4)

/** See [local] over [Half4]. */
@ExperimentalMirage
public fun local(initial: Float2): ShaderLocal<Float2> = declareLocal(initial, Float2)

/** See [local] over [Half4]. */
@ExperimentalMirage
public fun local(initial: Float1): ShaderLocal<Float1> = declareLocal(initial, Float1)

/** See [local] over [Half4]. */
@ExperimentalMirage
public fun local(initial: Float3): ShaderLocal<Float3> = declareLocal(initial, Float3)

/** See [local] over [Half4]. */
@ExperimentalMirage
public fun local(initial: Float4): ShaderLocal<Float4> = declareLocal(initial, Float4)

/** See [local] over [Half4]. */
@ExperimentalMirage
public fun local(initial: Half1): ShaderLocal<Half1> = declareLocal(initial, Half1)

/** See [local] over [Half4]. */
@ExperimentalMirage
public fun local(initial: Half3): ShaderLocal<Half3> = declareLocal(initial, Half3)

/** See [local] over [Half4]. */
@ExperimentalMirage
public fun local(initial: Bool): ShaderLocal<Bool> = declareLocal(initial, BoolType)

private object BoolType : ShaderValueType<Bool>(ShaderType.Bool, { BoolNode(it) }, { it.e })

private fun <T : ShaderValue> declareLocal(initial: T, type: ShaderValueType<T>): ShaderLocal<T> {
  val trace = activeTrace()
  val variable = trace.newVariable("a local")
  trace.statements += Assign(variable.name, initial.e)
  return ShaderLocal(variable, type)
}

/** The delegate behind `var x by local(...)`; see [local]. */
@ExperimentalMirage
public class ShaderLocal<T : ShaderValue> internal constructor(
  private val variable: TracedVariable,
  private val type: ShaderValueType<T>,
) {
  public operator fun getValue(thisRef: Any?, property: KProperty<*>): T {
    variable.label = "'${property.name}'"
    return type.wrap(activeTrace().read(variable, type.shaderType))
  }

  public operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
    variable.label = "'${property.name}'"
    val trace = activeTrace()
    if (!trace.owns(variable)) throw outOfScope(variable.label, trace.function)
    trace.statements += Reassign(variable.name, value.e)
  }
}

/**
 * Registers an N-param, statement-body helper function once per [declaration] and returns the
 * [Expression] a call to it produces. The library-facing counterpart to [foilHash]'s single-expression
 * registration: [traceBody] runs against fresh [Argument] handles the caller builds for [params],
 * declaring mutable [local]s and calling other helpers as needed, and returns the helper's final
 * expression; everything it records under [TraceContext.traceHelper] becomes the helper's own body.
 *
 * The caller passes the [args] the call site supplies and the [returnType], and wraps the returned node
 * in its value type.
 */
@ExperimentalMirage
internal fun defineHelper(
  name: String,
  params: List<Pair<String, ShaderType>>,
  returnType: ShaderType,
  args: List<Expression>,
  declaration: Any,
  traceBody: () -> Expression,
): Expression {
  val trace = activeTrace()
  trace.declareHelper(name, returnType, declaration) {
    val (statements, result) = trace.traceHelper(traceBody)
    val (body, value) = trace.resolveReads(trace.function, statements, result)
    HelperFunction(name, params, returnType, body, value)
  }
  return Call(name, args, returnType, helperOf = trace)
}

/** The parameter [name] of the function that the open trace is recording. */
internal fun functionArgument(name: String, type: ShaderType): Argument =
  Argument(name, type, activeTrace().function)

/**
 * The content that an image filter draws over. Only the body of
 * [imageFilter][com.skydoves.cloudy.MirageShader.imageFilter] receives one, so a color filter or an
 * overlay that reads the content does not compile. Pass it on to a helper function that samples.
 */
@ExperimentalMirage
public sealed interface ContentScope {
  /**
   * The color of the content at [coord], in px from the top left corner.
   *
   * Reads transparent more than half a pixel outside the content, and possibly in the parts that a parent
   * clips away. To repeat the color of the edge instead, limit the coordinates to the centers of the outermost pixels:
   * `content.eval(clamp(p, float2(0.5f), mirageResolution - 0.5f))`.
   */
  public fun eval(coord: Float2): Half4

  /** The same as [eval]: `content(xy)`. */
  public operator fun invoke(coord: Float2): Half4 = eval(coord)
}

internal object Content : ContentScope {
  override fun eval(coord: Float2): Half4 = Half4(SampleContent(coord.e))
}

/**
 * Static loop unroll: runs [body] [times] times *at trace time* with a Kotlin `Int` index, so each pass
 * records another copy of the body's statements — there is no GLSL `for`, the loop is fully unrolled into
 * inline statements. The index is a compile-time constant, so `tapOffsets[i]` and `xy + float2(i, 0)`
 * work as ordinary Kotlin. IR and emitter are untouched: this only replays the body.
 */
@ExperimentalMirage
public fun unroll(times: Int, body: (Int) -> Unit) {
  activeTrace() // fail loudly outside a body, before the (possibly empty) loop runs nothing
  if (times < 0) throw invalidBound("'unroll' runs $times times", "pass 0 or more")
  for (i in 0 until times) body(i)
}

/**
 * ES2-safe dynamic-bound loop: emits a real GLSL `for` whose header bound is the Kotlin `Int`
 * [maxIterations] (constant, so ES2's loop rules hold), with an inner `if (index >= count) break` for the
 * dynamic [count]. [body] runs **once** at trace time against an index expression — its
 * recorded statements become the loop body (not unrolled). Use for a variable sample count with a fixed
 * ceiling (SDF marching, adaptive blur); use [unroll] when the count is a compile-time constant.
 *
 * The index is a [Float1] that also reads an element of a [UniformFloatArray], as in `weights[index]`.
 *
 * [count] is the value before the loop, even when [body] writes to a [local] that it was read from. The
 * body has to write to a [local] or have a [guard], as for [If]. [maxIterations] is at least 1 and below
 * 100,000.
 */
@ExperimentalMirage
public fun loop(count: Float1, maxIterations: Int, body: (index: LoopIndex) -> Unit) {
  val trace = activeTrace()
  if (maxIterations !in 1..MAX_LOOP_ITERATIONS) {
    throw invalidBound(
      "maxIterations of 'loop' is $maxIterations",
      "pass a number from 1 to $MAX_LOOP_ITERATIONS",
    )
  }
  val index = trace.newVariable("the index of a loop")
  trace.loop(count.e, maxIterations, index.name) {
    body(LoopIndex(trace.read(index, ShaderType.Float1), maxIterations))
  }
}

/** The index of a [loop], counted from 0. Unlike any other [Float1], it can be the index of an array. */
@OptIn(InternalMirageValue::class)
@ExperimentalMirage
public class LoopIndex internal constructor(
  override val e: Expression,
  internal val maxIterations: Int,
) : Float1 {
  override fun equals(other: Any?): Boolean = isSameObject(other)

  override fun hashCode(): Int = super.hashCode().also { noteHashed() }

  override fun toString(): String = description()
}

/** Skia and Android refuse a loop that can run 100,000 times. */
private const val MAX_LOOP_ITERATIONS = 99_999

private fun invalidBound(problem: String, hint: String) =
  MirageShaderException(MirageDiagnosticCode.INVALID_LOOP_BOUND, problem, hint)
