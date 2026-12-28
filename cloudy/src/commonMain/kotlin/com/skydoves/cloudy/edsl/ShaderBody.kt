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
// Compiled apps know these functions by the file that they were in first. So TraceContext.kt can have no function
// outside of its class, or two files would make the same JVM class.
@file:JvmName("TraceContextKt")

package com.skydoves.cloudy.edsl

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.UniformFloatArray
import com.skydoves.cloudy.internal.FrameUniform
import kotlin.jvm.JvmName
import kotlin.reflect.KProperty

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

/** The seconds of the animation clock. A shader that reads it draws again in each frame while the clock runs. */
@ExperimentalMirage
public val mirageTime: Float1 get() = Float1(StandardUniform(FrameUniform.Time))

/** The size of the target in px. */
@ExperimentalMirage
public val mirageResolution: Float2 get() = Float2(StandardUniform(FrameUniform.Resolution))

/** The screen density: multiply a length in dp by it to get px, the unit of every shader position. */
@ExperimentalMirage
public val mirageDensity: Float1 get() = Float1(StandardUniform(FrameUniform.Density))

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
 * [Expression] a call to it produces. [traceBody] runs against fresh [Argument] handles the caller builds for [params],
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
