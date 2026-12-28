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

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.ShaderUniforms
import kotlin.math.abs
import kotlin.math.max

/**
 * A shader value's dialect-neutral type. Carries precision as an attribute (not a separate node kind)
 * so `RuntimeEffectEmitter` prints `half`/`float` while a future GLSL ES 3.0 emitter prints
 * `mediump`/`highp` from the same [Expression] tree.
 *
 * Public (though `@ExperimentalMirage`, so it stays out of the committed ABI dump) only because the
 * body-lambda value types ([Float1] etc.) expose their backing node via a public `.e: Expression`,
 * and that node's [type] must be reachable through it. Kotlin interface members cannot be `internal`,
 * so once `.e` is public its whole type graph is too — see [Float1]'s KDoc.
 */
@ExperimentalMirage
public enum class ShaderType(internal val components: Int, internal val isHalf: Boolean) {
  Float1(1, false),
  Float2(2, false),
  Float3(3, false),
  Float4(4, false),
  Half1(1, true),
  Half3(3, true),
  Half4(4, true),
  Bool(1, false),
}

/**
 * A node in the traced expression tree for a ColorFilter/Generate/ImageFilter kernel body. Plain classes,
 * not value classes: a polymorphic AST boxes on every use as the [Expression] supertype regardless, so
 * a value-class wrapper buys nothing here.
 *
 * Public (but `@ExperimentalMirage`) so the value types can carry it through a public `.e`; every
 * concrete node stays `internal`, so the only thing a caller can do with an [Expression] is hand it
 * back to an intrinsic — the tree shape is not part of the surface.
 */
@ExperimentalMirage
public sealed interface Expression {
  public val type: ShaderType
}

/** The base of every node. Its own hash is the one of the object, unlike the one of the data classes. */
internal sealed class ExpressionNode : Expression {
  fun identityHash(): Int = super.hashCode()

  /**
   * The components of the value that are plain numbers, with `null` for the others, or `null` when none is.
   * Skia refuses to divide by a zero among them. Each node keeps its own, because following the children again
   * for every division would visit shared nodes many times.
   */
  open val numbers: List<Float?>? get() = null
}

/** GPUs treat a smaller number as zero, and Skia refuses to parse it. */
internal const val SMALLEST_LITERAL = 1.17549435E-38f

/**
 * [node] compared by identity. Nodes are shared, so a graph has far more paths than nodes, and the `equals`
 * and `hashCode` of a node with children follow each path.
 */
internal class Identity(private val node: Expression) {
  override fun equals(other: Any?): Boolean = other is Identity && node === other.node

  override fun hashCode(): Int = (node as ExpressionNode).identityHash()
}

/** Tells which nodes read a local. The others mean the same in every statement, so one visit is enough. */
internal class LocalReaders {
  private val known = HashMap<Identity, Boolean>()

  operator fun contains(node: Expression): Boolean = known.getOrPut(Identity(node)) {
    node is VariableRead || node is VarRef || children(node).any { it in this }
  }
}

/** A literal scalar constant, e.g. `0.5`, `SMOOTH_EDGE_PX`'s value inlined at each use. */
internal data class Literal(val value: Float, override val type: ShaderType = ShaderType.Float1) :
  ExpressionNode() {
  init {
    if (!value.isFinite() && currentTrace?.takesAnyNumber != true) {
      throw MirageShaderException(
        MirageDiagnosticCode.NON_FINITE_LITERAL,
        "a shader cannot contain the number $value",
        "check the Kotlin calculation that gives this number",
      )
    }
  }

  override val numbers: List<Float>
    get() = listOf(value.takeIf { abs(it) >= SMALLEST_LITERAL } ?: 0f)
}

/** A node that reads a uniform of [owner]. [resolveReads] checks the owner and clears it. */
internal sealed interface UniformNode {
  val slot: Int
  val owner: ShaderUniforms?
}

/** A reference to a [com.skydoves.cloudy.ShaderUniforms] uniform handle, by declaration slot. */
internal data class UniformRef(
  override val slot: Int,
  override val type: ShaderType,
  override val owner: ShaderUniforms? = null,
) : ExpressionNode(),
  UniformNode

/**
 * A constant-index element read of a `float[N]` uniform, e.g. `weights[3]`. The index is a Kotlin
 * `Int` fixed at trace time, so the emitted subscript is always a constant — the one array-access
 * shape AGSL/SkSL's ES2-restricted profile accepts unconditionally. Element type is always `float`
 * ([com.skydoves.cloudy.UniformFloatArray] is the only array uniform kind).
 */
internal data class UniformIndexRef(
  override val slot: Int,
  val index: Int,
  override val owner: ShaderUniforms? = null,
) : ExpressionNode(),
  UniformNode {
  override val type: ShaderType get() = ShaderType.Float1
}

/**
 * An element read of a `float[N]` uniform at the [index] of a [loop], e.g. `weights[_i3]`. AGSL accepts only
 * the `int` counter of the `for` there, so the emitter prints that and not the float value of [index].
 */
internal data class UniformLoopIndexRef(
  override val slot: Int,
  val index: Expression,
  override val owner: ShaderUniforms? = null,
) : ExpressionNode(),
  UniformNode {
  override val type: ShaderType get() = ShaderType.Float1
}

/**
 * A reference to a standard, name-gated uniform the compiler declares on demand (`mirageTime` /
 * `mirageResolution` / `mirageDensity`) — see MirageCompiler.kt's STD_* constants. Not a [UniformRef]
 * because it has no [com.skydoves.cloudy.ShaderUniforms] slot; referencing this node is itself what
 * makes the compiler emit the declaration, exactly as it already does for the string kernels' textual
 * reference scan.
 */
internal data class StandardUniform(val name: String, override val type: ShaderType) :
  ExpressionNode()

/**
 * A parameter of the function [function]: `xy` or `src` of a shader, or `p0` and so on of a helper.
 * [resolveReads] checks that no other function uses it, and clears [function].
 */
internal data class Argument(
  val name: String,
  override val type: ShaderType,
  val function: TracedFunction? = null,
) : ExpressionNode()

/** The function that a trace is recording: a shader body, or the shader function [name]. */
internal class TracedFunction(val name: String?, val returnType: ShaderType)

/** A binary operator node (`+ - * /`), GLSL scalar-broadcast semantics. */
internal data class Binary(
  val operator: String,
  val left: Expression,
  val right: Expression,
  override val type: ShaderType,
) : ExpressionNode() {
  override val numbers: List<Float>? = calculate(operator, left, right, type.components)
}

/** A unary operator node (`-x`). */
internal data class Unary(
  val operator: String,
  val operand: Expression,
  override val type: ShaderType,
) : ExpressionNode() {
  override val numbers: List<Float?>? =
    if (operator == "-") operand.numbers?.map { it?.unaryMinus() } else null
}

/** A comparison node (`> < >= <= == !=`), always [ShaderType.Bool]. */
internal data class Comparison(val operator: String, val left: Expression, val right: Expression) :
  ExpressionNode() {
  override val type: ShaderType get() = ShaderType.Bool
}

/**
 * An intrinsic, type-constructor, or user-defined-function call, e.g. `mix(a, b, t)`, `half4(r, g, b, a)`.
 * [helperOf] is the trace that declares a user-defined function. [resolveReads] checks and clears it.
 */
internal data class Call(
  val functionName: String,
  val args: List<Expression>,
  override val type: ShaderType,
  val helperOf: TraceContext? = null,
) : ExpressionNode() {
  override val numbers: List<Float?>? =
    if (functionName == typeToken(type) && args.any { it.numbers != null }) {
      args.flatMap { it.numbers ?: List(it.type.components) { null } }.broadcast(type.components)
    } else {
      null
    }
}

internal val Expression.numbers: List<Float?>? get() = (this as ExpressionNode).numbers

private fun <T> List<T>.broadcast(size: Int): List<T> =
  if (this.size == 1) List(size) { first() } else this

/** The value of an operation on numbers only, or on anything times zero. */
private fun calculate(
  operator: String,
  left: Expression,
  right: Expression,
  size: Int,
): List<Float>? {
  fun allOf(node: Expression) =
    node.numbers?.filterNotNull()?.takeIf { it.size == node.type.components }?.broadcast(size)

  val a = allOf(left)
  val b = allOf(right)
  if (operator == "*" && listOf(a, b).any { it != null && it.all { v -> v == 0f } }) {
    return List(size) { 0f }
  }
  if (a == null || b == null) return null
  return a.zip(b) { x, y ->
    when (operator) {
      "+" -> x + y
      "-" -> x - y
      "*" -> x * y
      else -> x / y
    }
  }
}

/** A swizzle read, e.g. `.rgb`, `.a`, `.x`. */
internal data class Swizzle(
  val base: Expression,
  val components: String,
  override val type: ShaderType,
) : ExpressionNode() {
  override val numbers: List<Float?>? = base.numbers?.let { from ->
    // ShareValues copies a node with a single number in place of its base.
    components.map { from.getOrNull(max("xyzw".indexOf(it), "rgba".indexOf(it))) }
  }
}

/**
 * A ternary select, e.g. `p.x >= 0.0 ? 1.0 : -1.0`. Kotlin has no ternary operator to overload, so the
 * eDSL surface is the [select] function; this node is what it builds.
 */
internal data class Select(
  val condition: Expression,
  val ifTrue: Expression,
  val ifFalse: Expression,
  override val type: ShaderType,
) : ExpressionNode()

/**
 * A `content.eval(coord)` sample. A dedicated node rather than a [Call] because it is the one construct
 * whose spelling actually differs across dialects — AGSL/SkSL both write `.eval()`, but a future GLSL
 * ES 3.0 emitter would lower this to a helper over a `sampler2D`/`texture()`. AGSL/
 * SkSL emit the same text either way, so [RuntimeEffectEmitter] does not yet need to branch on it — the
 * node exists so a GLSL emitter can, without touching callers.
 */
internal data class SampleContent(val coord: Expression) : ExpressionNode() {
  override val type: ShaderType get() = ShaderType.Half4
}

/**
 * A `<texture>.eval(coord)` sample of an arbitrary `uniform shader` texture child (a mask or a lookup
 * map), parallel to [SampleContent] but over a named [UniformRef] rather than the content
 * sampler.
 */
internal data class SampleTexture(val texture: Expression, val coord: Expression) :
  ExpressionNode() {
  override val type: ShaderType get() = ShaderType.Half4
}

/** A reference to a local variable bound by a preceding [Assign]/[Reassign] statement. */
internal data class VarRef(val name: String, override val type: ShaderType) : ExpressionNode()

/** A variable of a trace. [label] names it in an error message. */
internal class TracedVariable(val name: String, var label: String)

/**
 * The value that [variable] has at the [ReadMark] of this read. Compared by identity, because two reads
 * of one variable can see different values. [resolveReads] replaces it with a [VarRef].
 */
internal class VariableRead(val variable: TracedVariable, override val type: ShaderType) :
  ExpressionNode()

/** A statement in a traced kernel body: a binding, a reassignment, an early exit, or a guarded block. */
internal sealed interface Statement

/** The place where the body took [read]. [resolveReads] turns it into a copy or removes it. */
internal class ReadMark(val read: VariableRead) : Statement

/** `val <name> = <value>` — a named intermediate, emitted as a local declaration before it is read. */
internal data class Assign(val name: String, val value: Expression) : Statement

/**
 * `<type> <name>;` — an uninitialized local declaration. The one shape [branch]/[When] need: a temp
 * declared once at the branch site, then written by a [Reassign] in *every* arm (each arm must assign it,
 * so it is always defined when read). Distinct from [Assign], which both declares and initializes.
 */
internal data class DeclareLocal(val name: String, val declaredType: ShaderType) : Statement

/**
 * `<name> = <value>;` — updates a var previously introduced by [Assign] (such as a `pixel`
 * that starts as a content sample and that a highlight block then changes). The [VarRef] used to
 * build [value] and the reassigned [name] refer to the same local; the emitter does not re-declare it.
 */
internal data class Reassign(val name: String, val value: Expression) : Statement

/** `if (<condition>) { <body> return <value>; }`, recorded by [guard]. */
internal data class EarlyReturn(
  val condition: Expression,
  val body: List<Statement>,
  val value: Expression,
) : Statement

/**
 * `if (<condition>) { <body> }` with no `return`, such as a highlight block that folds into a
 * `pixel` via a [Reassign] inside [body]. Distinct from [EarlyReturn]: this one
 * doesn't exit the kernel, its statements just don't run when the guard is false.
 */
internal data class IfBlock(
  val condition: Expression,
  val body: List<Statement>,
  val elseBody: List<Statement> = emptyList(),
) : Statement

/**
 * An ES2-safe bounded loop, emitted as a `for` with a **constant** iteration bound and an inner dynamic
 * `break` (KorGE's `FOR_0_UNTIL_FIXED_BREAK` pattern):
 *
 * ```glsl
 * for (int _i3 = 0; _i3 < <maxIterations>; _i3++) {
 *   float _v3 = float(_i3);
 *   if (_v3 >= <count>) break;   // the real (possibly dynamic) upper bound
 *   <body>
 * }
 * ```
 *
 * ES2's four loop rules (constant init/compare/increment + an unmodified index) are met **by
 * construction** because [maxIterations] is a Kotlin `Int` constant — the dynamic [count] never touches
 * the `for` header, only the guarded `break`. The index is a `float` at the surface ([indexName]) but an
 * `int` counter underneath ([loopCounter]), so no `Int1` value type is needed.
 */
internal data class LoopStatement(
  val count: Expression,
  val maxIterations: Int,
  val indexName: String,
  val body: List<Statement>,
) : Statement

/** The `int` counter of the loop whose float index is called [indexName]. Nested loops need their own. */
internal fun loopCounter(indexName: String): String = "_i" + indexName.removePrefix("_v")

/**
 * A user-defined helper function traced alongside the kernel body (e.g. Foil's `foilHash`, or a
 * [shaderFunction]), spliced into the emitted source ahead of the kernel/main it's used from.
 *
 * A helper is a real emitted GLSL function, not a macro inline: it has [params] (N of them, each a
 * `name: type`), an ordered [body] of statements building explicit locals, and a [returnExpr]. It is
 * its own scope, so the emitter hoists common subexpressions per helper, separately from the kernel.
 *
 * A single-expression helper (Foil's `foilHash`) is just the degenerate case: empty [body], the whole
 * expression in [returnExpr].
 */
internal class HelperFunction(
  val name: String,
  val params: List<Pair<String, ShaderType>>,
  val returnType: ShaderType,
  val body: List<Statement>,
  val returnExpr: Expression,
)

/**
 * The completed trace of one kernel: the ordered [statements] leading up to [returnExpr], plus any
 * [helpers] the body called. A ColorFilter trace typically has no statements (MVP is expression-only); a
 * ImageFilter/Generate trace with an early-return has one [EarlyReturn] statement before the final value.
 */
internal class ShaderModule(
  val statements: List<Statement>,
  val returnExpr: Expression,
  val helpers: List<HelperFunction> = emptyList(),
)

/** A Kotlin number in ShaderMath.kt and ShaderFunctions.kt. */
internal fun lit(value: Float): Expression = Literal(value)

/** A function call in ShaderMath.kt and ShaderFunctions.kt. */
internal fun call(name: String, type: ShaderType, vararg args: Expression): Expression =
  Call(name, args.toList(), type)
