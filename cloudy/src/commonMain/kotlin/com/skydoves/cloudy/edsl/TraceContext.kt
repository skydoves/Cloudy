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
import kotlin.reflect.KProperty

/**
 * Accumulates the statements a kernel body records as it runs — early-return [guard]s, [If] blocks,
 * and mutable-[local] reassignments — up to the final returned value. One flat [statements] list backs
 * the whole trace, including nested [If] bodies: [ifBlock] remembers the list length before running the
 * block and re-wraps whatever the block appended (in place, as one [IfBlock]) rather than routing to a
 * per-scope list. That splice is what lets a [local]'s reassignment (which always targets *this* list)
 * land correctly inside a nested `If` — a per-block child list would make the reassignment blind to
 * which block is currently open.
 */
internal class TraceContext {
  val statements: MutableList<Statement> = mutableListOf()

  /**
   * User-defined helper functions the body called (Foil's `foilHash`), de-duplicated by name so a
   * helper referenced more than once is still declared once. Spliced ahead of the kernel by the emitter.
   */
  val helpers: MutableList<HelperFunction> = mutableListOf()
  private var nextVarId = 0

  fun freshName(): String = "_v${nextVarId++}"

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
  fun declareHelper(name: String, declaration: Any, traceBody: () -> HelperFunction) {
    if (name to declaration in declarations) return

    val open = openHelpers.indexOfFirst { it.first == name }
    if (open >= 0) {
      if (openHelpers[open].second != declaration) throw duplicateHelper(name)
      val cycle = openHelpers.drop(open).map { it.first } + name
      throw MirageDiagnosticException(
        MirageDiagnosticCode.FUNCTION_CYCLE,
        "shader functions call each other in a cycle: ${cycle.joinToString(" -> ")}",
        "shaders cannot recurse; use loop or unroll instead",
      )
    }

    openHelpers += name to declaration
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
      recorded.forEachIndexed { i, list -> list.subList(sizes[i], list.size).clear() }
      throw e
    }
  }

  private fun duplicateHelper(name: String) = MirageDiagnosticException(
    MirageDiagnosticCode.RESERVED_IDENTIFIER,
    "shader function name '$name' is already used by a different shader function",
    "give each shader function in one shader its own name",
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
    val result = block()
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
  fun ifBlock(condition: Expression, block: () -> Unit) {
    statements += IfBlock(condition, traceHelper(block).first)
  }

  /**
   * Records a bounded [LoopStatement]: runs [block] **once** at trace time (the surface [loop] passes it
   * a `float(_i)` index expression, not a live counter — the body is emitted, not unrolled) and folds the
   * statements it appended into the loop body, mirroring [ifBlock]'s in-place splice.
   */
  fun loop(count: Expression, maxIterations: Int, indexName: String, block: () -> Unit) {
    statements += LoopStatement(count, maxIterations, indexName, traceHelper(block).first)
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
internal fun <P, R> trace(uniforms: P, body: P.() -> R): Pair<R, TraceContext> {
  if (currentTrace != null) {
    throw MirageDiagnosticException(
      MirageDiagnosticCode.NESTED_TRACE,
      "a mirage shader body started while another was still tracing",
      "do not construct a MirageShader from inside another's body lambda",
    )
  }
  val ctx = TraceContext()
  currentTrace = ctx
  try {
    return uniforms.body() to ctx
  } finally {
    currentTrace = null
  }
}

/** The open trace, or a loud failure when an intrinsic that records a statement runs outside a body. */
internal fun activeTrace(): TraceContext = currentTrace ?: throw MirageDiagnosticException(
  MirageDiagnosticCode.INTRINSIC_OUTSIDE_BODY,
  "a mirage intrinsic was used outside a shader body",
  "call it only inside a colorize/composite/generate body lambda",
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

/** `if (<condition>) return <value>;` — Foil's lens-bounds early-out is this shape exactly. */
@ExperimentalMirage
public fun guard(condition: Bool, value: () -> Half4) {
  activeTrace().statements += EarlyReturn(condition.e, value().e)
}

/** `if (<condition>) { <block> }` — Specular's highlight block; see [TraceContext.ifBlock]. */
@ExperimentalMirage
public fun If(condition: Bool, block: () -> Unit) {
  activeTrace().ifBlock(condition.e, block)
}

/**
 * `var pixel by local(initial)` — a mutable local the body reassigns with `pixel = ...` (Specular's
 * `pixel`, updated from a `content.eval` fallback and again inside the highlight `If`). The delegate's
 * getter always reads the same source variable — a set never renames it — so a read before a later set
 * and one after both refer to the same emitted local, exactly like a GLSL `pixel.rgb = ...` in place.
 */
@ExperimentalMirage
public fun local(initial: Half4): LocalHalf4 {
  val name = activeTrace().freshName()
  activeTrace().statements += Assign(name, initial.e)
  return LocalHalf4(name)
}

/**
 * The delegate backing `var x by local(...)`; see [local]. The getter returns a plain [Half4] (so a
 * whole-value reassignment `pixel = half4(...)` stays valid — the property type is [Half4], not a
 * subtype); *channel* writes (`pixel.rgb = ...`) go through the [rgb]/[a] write-swizzle setters on
 * [Half4], which resolve the backing var name from the value's own `VarRef` node.
 */
@ExperimentalMirage
public class LocalHalf4 internal constructor(private val name: String) {
  public operator fun getValue(thisRef: Any?, property: KProperty<*>): Half4 =
    Half4(VarRef(name, ShaderType.Half4))

  public operator fun setValue(thisRef: Any?, property: KProperty<*>, value: Half4) {
    activeTrace().statements += Reassign(name, value.e)
  }
}

/**
 * `var uv by local(initial)` for a `float2` — the mutable-local form for sequential in-place
 * updates (`uv.y += t`, `x *= 0.7`, ... rewritten as full reassignment). Same
 * shape as [local] over [Half4]; the getter always reads the one source variable, a set never renames.
 */
@ExperimentalMirage
public fun local(initial: Float2): LocalFloat2 {
  val name = activeTrace().freshName()
  activeTrace().statements += Assign(name, initial.e)
  return LocalFloat2(name)
}

/** The delegate backing `var v by local(float2)`; see [local]. */
@ExperimentalMirage
public class LocalFloat2 internal constructor(private val name: String) {
  public operator fun getValue(thisRef: Any?, property: KProperty<*>): Float2 =
    Float2(VarRef(name, ShaderType.Float2))

  public operator fun setValue(thisRef: Any?, property: KProperty<*>, value: Float2) {
    activeTrace().statements += Reassign(name, value.e)
  }
}

/** `var x by local(initial)` for a `float` scalar — see [local] over [Float2]. */
@ExperimentalMirage
public fun local(initial: Float1): LocalFloat1 {
  val name = activeTrace().freshName()
  activeTrace().statements += Assign(name, initial.e)
  return LocalFloat1(name)
}

/** The delegate backing `var x by local(float1)`; see [local]. */
@ExperimentalMirage
public class LocalFloat1 internal constructor(private val name: String) {
  public operator fun getValue(thisRef: Any?, property: KProperty<*>): Float1 =
    Float1(VarRef(name, ShaderType.Float1))

  public operator fun setValue(thisRef: Any?, property: KProperty<*>, value: Float1) {
    activeTrace().statements += Reassign(name, value.e)
  }
}

private val TRACE_LOCAL = Regex("\\b_v[0-9]+\\b")

/** The helper's content with its locals renumbered from zero, so two traces of one body compare equal. */
private fun HelperFunction.shape(): String {
  val locals = mutableMapOf<String, String>()
  return "$params $returnType $body $returnExpr".replace(TRACE_LOCAL) { match ->
    locals.getOrPut(match.value) { "_v${locals.size}" }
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
  trace.declareHelper(name, declaration) {
    val (statements, returnExpr) = trace.traceHelper(traceBody)
    HelperFunction(name, params, returnType, statements, returnExpr)
  }
  return Call(name, args, returnType)
}

/**
 * `sampleContent(coord)` — the `content.eval(coord)` sample point, Composite-only.
 *
 * Reads transparent more than half a pixel outside the content, and possibly in the parts that a parent
 * clips away. To repeat the color of the edge instead, limit the coordinates to the centers of the outermost pixels:
 * `sampleContent(clamp(p, float2(0.5f, 0.5f), mirageResolution - 0.5f))`.
 */
@ExperimentalMirage
public fun sampleContent(coord: Float2): Half4 = Half4(SampleContent(coord.e))

/**
 * Static loop unroll: runs [body] [times] times *at trace time* with a Kotlin `Int` index, so each pass
 * records another copy of the body's statements — there is no GLSL `for`, the loop is fully unrolled into
 * inline statements. The index is a compile-time constant, so `tapOffsets[i]` and `xy + float2(i, 0)`
 * work as ordinary Kotlin. IR and emitter are untouched: this only replays the body.
 */
@ExperimentalMirage
public fun unroll(times: Int, body: (Int) -> Unit) {
  activeTrace() // fail loudly outside a body, before the (possibly empty) loop runs nothing
  for (i in 0 until times) body(i)
}

/**
 * ES2-safe dynamic-bound loop: emits a real GLSL `for` whose header bound is the Kotlin `Int`
 * [maxIterations] (constant, so ES2's loop rules hold), with an inner `if (index >= count) break` for the
 * dynamic [count]. [body] runs **once** at trace time against a `float(_i)` index expression — its
 * recorded statements become the loop body (not unrolled). Use for a variable sample count with a fixed
 * ceiling (SDF marching, adaptive blur); use [unroll] when the count is a compile-time constant.
 */
@ExperimentalMirage
public fun loop(count: Float1, maxIterations: Int, body: (index: Float1) -> Unit) {
  val trace = activeTrace()
  val indexName = trace.freshName()
  trace.loop(count.e, maxIterations, indexName) {
    body(Float1(VarRef(indexName, ShaderType.Float1)))
  }
}
