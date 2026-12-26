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

import com.skydoves.cloudy.internal.PREAMBLE_HELPER_NAMES

/**
 * Prints a [ShaderModule] to a ColorFilter `kernel(float2 p, half4 src)` body. One printer for both AGSL
 * and SkSL: AGSL is Skia's public (ES2-restricted) runtime-effect profile, so any expression this
 * emitter can produce compiles under both — there is no dialect branch to make here.
 *
 * [uniformNames] maps a declaration slot to its uniform identifier, so [UniformRef] prints the same
 * name the hand-written kernels read (`shadow`, `highlight`, `amount`, ...).
 */
internal fun emitColorFilterKernel(module: ShaderModule, uniformNames: List<String>): String =
  hoistAll(module).let { hoisted ->
    checkNames(hoisted, uniformNames, args = setOf("p", "src"), globals = COLOR_FILTER_NAMES)
    emitHelpers(hoisted.helpers, uniformNames) +
      "half4 kernel(float2 p, half4 src) {\n" +
      emitBody(hoisted, uniformNames, indent = "    ") +
      "}"
  }

/**
 * Prints a [ShaderModule] to a ImageFilter/Generate `main(float2 xy)` body — the shape both categories
 * splice into the preamble verbatim (MirageCompiler.kt's `assemble`), content sampling included in the
 * traced expressions rather than synthesized by a wrapper (unlike ColorFilter). The compiler declares
 * the `content` sampler for every image filter, sampled or not; [declaresContent] says so.
 */
internal fun emitMain(
  module: ShaderModule,
  uniformNames: List<String>,
  declaresContent: Boolean,
): String = hoistAll(module).let { hoisted ->
  val globals = if (declaresContent) PREAMBLE_NAMES + "content" else PREAMBLE_NAMES
  checkNames(hoisted, uniformNames, args = setOf("xy"), globals = globals)
  emitHelpers(hoisted.helpers, uniformNames) +
    "half4 main(float2 xy) {\n" +
    emitBody(hoisted, uniformNames, indent = "    ") +
    "}"
}

/** What the compiler declares around a ColorFilter kernel, whose content-sampling `main` it appends. */
private val COLOR_FILTER_NAMES: Set<String> = setOf("kernel", "content")

/** What the preamble declares ahead of a ImageFilter/Generate `main`; a ColorFilter kernel gets none of it. */
private val PREAMBLE_NAMES: Set<String> =
  PREAMBLE_HELPER_NAMES + setOf("SMOOTH_EDGE_PX", "SEAM_BLEND_PX")

/**
 * Rejects a uniform whose name the emitted source declares as well. Redeclaring a global fails to
 * compile, but a parameter or local of the same name compiles and silently shadows the uniform, so that
 * case is an error exactly where a function reads the uniform it hides.
 */
private fun checkNames(
  module: ShaderModule,
  uniformNames: List<String>,
  args: Set<String>,
  globals: Set<String>,
) {
  val scopes = module.helpers.map { helper ->
    ScopeNames(helper.body, helper.returnExpr, helper.params.map { it.first }, uniformNames)
  } + ScopeNames(module.statements, module.returnExpr, args, uniformNames)
  val taken = globals + module.helpers.map { it.name } + scopes.flatMap { it.globals }

  for (name in uniformNames) {
    if (MirageReservedNames.isUnusableAsUniform(name) || name in taken ||
      scopes.any { name in it.reads && name in it.declared }
    ) {
      throw MirageShaderException(
        MirageDiagnosticCode.RESERVED_IDENTIFIER,
        "uniform name '$name' is already used by the emitted shader source",
        "rename the uniform property, e.g. '${name}Value'",
      )
    }
  }
}

/** The names one emitted function declares, and the uniforms and compiler-supplied globals it uses. */
private class ScopeNames(
  statements: List<Statement>,
  returnExpr: Expression,
  params: Collection<String>,
  uniformNames: List<String>,
) {
  val declared: MutableSet<String> = params.toMutableSet()
  val reads: MutableSet<String> = mutableSetOf()
  val globals: MutableSet<String> = mutableSetOf()

  init {
    fun visit(node: Expression) {
      when (node) {
        is UniformRef -> read(uniformNames[node.slot])
        is UniformIndexRef -> read(uniformNames[node.slot])
        is StandardUniform -> globals += node.name
        is SampleContent -> globals += "content"
        else -> Unit
      }
      children(node).forEach(::visit)
    }
    fun declare(statements: List<Statement>) {
      for (statement in statements) {
        when (statement) {
          is Assign -> declared += statement.name

          is DeclareLocal -> declared += statement.name

          is IfBlock -> {
            declare(statement.body)
            declare(statement.elseBody)
          }

          is LoopStatement -> {
            declared += statement.indexName
            declared += "_i"
            declare(statement.body)
          }

          is EarlyReturn -> declare(statement.body)

          is Reassign, is ReadMark -> Unit
        }
      }
    }
    declare(statements)
    expressionRoots(statements, returnExpr).forEach(::visit)
  }

  /** Naming a standard uniform is what makes the compiler declare it, so reading one's namesake does too. */
  private fun read(name: String) {
    reads += name
    if (name in STANDARD_UNIFORM_NAMES) globals += name
  }
}

private val STANDARD_UNIFORM_NAMES = setOf("mirageTime", "mirageResolution", "mirageDensity")

private fun emitBody(module: ShaderModule, uniformNames: List<String>, indent: String): String {
  val statements = module.statements.joinToString("") { emitStatement(it, uniformNames, indent) }
  return statements + "$indent return ${emit(module.returnExpr, uniformNames)};\n"
}

/**
 * Common-subexpression hoisting. A fully-inlined trace repeats `lensSize * 0.5`, `max(halfDim.x, 1.0)`
 * and the like dozens of times, and the nesting depth alone overruns SkSL's parser (`exceeded max
 * parse depth`) — so this is a correctness pass, not a cosmetic one. It walks the whole forest
 * (return value + every statement, into nested `if` bodies), counts each **structurally equal**
 * subtree, and lifts every one that appears twice or more into a `_tN` local declared once at the top,
 * replacing its occurrences with a [VarRef].
 *
 * Deterministic by construction (same tree in → same names out), so equal bodies
 * share one compiled program.
 *
 * A subtree is liftable only when it is position-independent — it must contain no [SampleContent] (a
 * `content.eval` tap stays exactly where the author wrote it; identical taps are never merged) and no
 * [VarRef] (a mutable `local`, which is only valid after its own assignment, not at the top). Trivial
 * leaves ([Literal] / [Argument] / [UniformRef] / [StandardUniform] / [VarRef]) are never worth a name.
 *
 * Lifting a subtree to the top can move it *above* an [EarlyReturn] guard it originally sat behind, so
 * it is now computed even for pixels the guard would have skipped. That is safe here because the
 * intrinsics are total (a bevel `normalize`/`pow` on an out-of-lens pixel just yields a discarded
 * value — the guard still returns its own result), and the raster-parity tests exercise the guarded
 * out-of-lens region. A future kernel whose guard protects a genuinely undefined operation would need
 * that guard kept as real control flow rather than folded into a lifted expression.
 */
private fun hoist(module: ShaderModule): ShaderModule {
  val roots = expressionRoots(module.statements, module.returnExpr)

  val counts = mutableMapOf<Expression, Int>()
  for (root in roots) countSubtrees(root, counts)

  // Liftable subtrees, ordered smallest-first so a lifted subtree's own lifted children are declared
  // ahead of it (a smaller subtree strictly contained in a larger one has a lower node count).
  val order = mutableMapOf<Expression, Int>() // first-encounter index, the deterministic tie-break
  for (root in roots) recordOrder(root, order)
  val lifted = counts.entries
    .filter { it.value >= 2 && isLiftable(it.key) }
    .map { it.key }
    .sortedWith(compareBy({ nodeCount(it) }, { order[it] ?: Int.MAX_VALUE }))

  if (lifted.isEmpty()) return module

  val names = lifted.mapIndexed { i, expr -> expr to "_t$i" }.toMap()

  // Each lifted subtree's initializer substitutes its *nested* lifted subtrees (but not itself).
  val hoistAssigns = lifted.map { expr ->
    Assign(names.getValue(expr), substitute(expr, names, self = expr))
  }

  val newStatements = hoistAssigns + module.statements.map { substituteStatement(it, names) }
  return ShaderModule(
    newStatements,
    substitute(module.returnExpr, names, self = null),
    module.helpers,
  )
}

/** Every top-level expression of a function: its return value, then each statement's, nested ones included. */
private fun expressionRoots(
  statements: List<Statement>,
  returnExpr: Expression,
): List<Expression> = buildList {
  add(returnExpr)
  fun collect(nested: List<Statement>) {
    for (s in nested) {
      when (s) {
        is Assign -> add(s.value)

        is DeclareLocal, is ReadMark -> Unit

        is Reassign -> add(s.value)

        is EarlyReturn -> {
          add(s.condition)
          collect(s.body)
          add(s.value)
        }

        is IfBlock -> {
          add(s.condition)
          collect(s.body)
          collect(s.elseBody)
        }

        is LoopStatement -> {
          add(s.count)
          collect(s.body)
        }
      }
    }
  }
  collect(statements)
}

/** Counts every structurally distinct liftable subtree; recurses through children regardless. */
private fun countSubtrees(node: Expression, counts: MutableMap<Expression, Int>) {
  if (isLiftable(node)) counts[node] = (counts[node] ?: 0) + 1
  for (child in children(node)) countSubtrees(child, counts)
}

private fun recordOrder(node: Expression, order: MutableMap<Expression, Int>) {
  if (isLiftable(node) && node !in order) order[node] = order.size
  for (child in children(node)) recordOrder(child, order)
}

/** Replaces each key subtree with its `_tN` [VarRef], except [self] (a lifted subtree's own body). */
private fun substitute(
  node: Expression,
  names: Map<Expression, String>,
  self: Expression?,
): Expression {
  if (node !== self) names[node]?.let { return VarRef(it, node.type) }
  return withChildren(node) { substitute(it, names, self) }
}

private fun substituteStatement(node: Statement, names: Map<Expression, String>): Statement =
  when (node) {
    is Assign -> Assign(node.name, substitute(node.value, names, self = null))

    is DeclareLocal, is ReadMark -> node

    is Reassign -> Reassign(node.name, substitute(node.value, names, self = null))

    is EarlyReturn -> EarlyReturn(
      substitute(node.condition, names, self = null),
      node.body.map { substituteStatement(it, names) },
      substitute(node.value, names, self = null),
    )

    is IfBlock -> IfBlock(
      substitute(node.condition, names, self = null),
      node.body.map { substituteStatement(it, names) },
      node.elseBody.map { substituteStatement(it, names) },
    )

    is LoopStatement -> LoopStatement(
      substitute(node.count, names, self = null),
      node.maxIterations,
      node.indexName,
      node.body.map { substituteStatement(it, names) },
    )
  }

/** Trivial leaves and position-dependent nodes (`content.eval`, mutable locals) are never lifted. */
private fun isLiftable(node: Expression): Boolean = when (node) {
  is Literal, is Argument, is UniformRef, is UniformIndexRef, is StandardUniform, is VarRef,
  is VariableRead,
  -> false

  else -> !containsPositionDependent(node)
}

private fun containsPositionDependent(node: Expression): Boolean = when (node) {
  is SampleContent, is SampleTexture, is VarRef -> true
  else -> children(node).any { containsPositionDependent(it) }
}

internal fun children(node: Expression): List<Expression> = when (node) {
  is Literal, is Argument, is UniformRef, is UniformIndexRef, is StandardUniform, is VarRef,
  is VariableRead,
  ->
    emptyList()

  is Unary -> listOf(node.operand)

  is Binary -> listOf(node.left, node.right)

  is Comparison -> listOf(node.left, node.right)

  is Swizzle -> listOf(node.base)

  is SampleContent -> listOf(node.coord)

  is SampleTexture -> listOf(node.texture, node.coord)

  is Select -> listOf(node.condition, node.ifTrue, node.ifFalse)

  is Call -> node.args
}

private fun nodeCount(node: Expression): Int = 1 + children(node).sumOf { nodeCount(it) }

/** Rebuilds [node] with each child mapped through [transform], preserving its type. */
internal fun withChildren(node: Expression, transform: (Expression) -> Expression): Expression =
  when (node) {
    is Literal, is Argument, is UniformRef, is UniformIndexRef, is StandardUniform, is VarRef,
    is VariableRead,
    ->
      node

    is Unary -> node.copy(operand = transform(node.operand))

    is Binary -> node.copy(left = transform(node.left), right = transform(node.right))

    is Comparison -> node.copy(left = transform(node.left), right = transform(node.right))

    is Swizzle -> node.copy(base = transform(node.base))

    is SampleContent -> node.copy(coord = transform(node.coord))

    is SampleTexture -> node.copy(texture = transform(node.texture), coord = transform(node.coord))

    is Select -> node.copy(
      condition = transform(node.condition),
      ifTrue = transform(node.ifTrue),
      ifFalse = transform(node.ifFalse),
    )

    is Call -> node.copy(args = node.args.map(transform))
  }

/** [hoist] over the kernel body and, each as its own scope, every helper body. */
private fun hoistAll(module: ShaderModule): ShaderModule {
  val kernel = hoist(module)
  val helpers = module.helpers.map { helper ->
    val body = hoist(ShaderModule(helper.body, helper.returnExpr))
    HelperFunction(helper.name, helper.params, helper.returnType, body.statements, body.returnExpr)
  }
  return ShaderModule(kernel.statements, kernel.returnExpr, helpers)
}

private fun emitHelpers(helpers: List<HelperFunction>, uniformNames: List<String>): String =
  helpers.joinToString("") { helper ->
    val params = helper.params.joinToString(", ") { (name, type) -> "${typeToken(type)} $name" }
    val signature = "${typeToken(helper.returnType)} ${helper.name}($params)"
    if (helper.body.isEmpty()) {
      "$signature { return ${emit(helper.returnExpr, uniformNames)}; }\n"
    } else {
      val body = helper.body.joinToString("") { emitStatement(it, uniformNames, "    ") }
      "$signature {\n" + body + "    return ${emit(helper.returnExpr, uniformNames)};\n}\n"
    }
  }

private fun emitStatement(node: Statement, uniformNames: List<String>, indent: String): String =
  when (node) {
    is Assign -> "$indent${typeToken(
      node.value.type,
    )} ${node.name} = ${emit(node.value, uniformNames)};\n"

    is DeclareLocal -> "$indent${typeToken(node.declaredType)} ${node.name};\n"

    is Reassign -> "$indent${node.name} = ${emit(node.value, uniformNames)};\n"

    is ReadMark -> unresolved()

    is EarlyReturn -> {
      val head = "${indent}if (${emit(node.condition, uniformNames)}) {"
      val exit = "return ${emit(node.value, uniformNames)};"
      if (node.body.isEmpty()) {
        "$head $exit }\n"
      } else {
        val body = node.body.joinToString("") { emitStatement(it, uniformNames, "$indent    ") }
        "$head\n$body$indent    $exit\n$indent}\n"
      }
    }

    is IfBlock -> {
      val innerIndent = "$indent    "
      val body = node.body.joinToString("") { emitStatement(it, uniformNames, innerIndent) }
      val head = "$indent" + "if (${emit(node.condition, uniformNames)}) {\n" + body + "$indent}"
      if (node.elseBody.isEmpty()) {
        "$head\n"
      } else {
        val elseBody = node.elseBody.joinToString("") {
          emitStatement(it, uniformNames, innerIndent)
        }
        "$head else {\n" + elseBody + "$indent}\n"
      }
    }

    is LoopStatement -> {
      val innerIndent = "$indent    "
      val body = node.body.joinToString("") { emitStatement(it, uniformNames, innerIndent) }
      "$indent" + "for (int _i = 0; _i < ${node.maxIterations}; _i++) {\n" +
        "$innerIndent" + "float ${node.indexName} = float(_i);\n" +
        "$innerIndent" + "if (${node.indexName} >= ${emit(node.count, uniformNames)}) break;\n" +
        body + "$indent}\n"
    }
  }

private fun emit(node: Expression, uniformNames: List<String>): String = when (node) {
  is Literal -> formatLiteral(node.value)

  is Argument -> node.name

  is UniformRef -> uniformNames[node.slot]

  is UniformIndexRef -> "${uniformNames[node.slot]}[${node.index}]"

  is StandardUniform -> node.name

  is VarRef -> node.name

  is VariableRead -> unresolved()

  is SampleContent -> "content.eval(${emit(node.coord, uniformNames)})"

  is SampleTexture ->
    "${emit(node.texture, uniformNames)}.eval(${emit(node.coord, uniformNames)})"

  is Select ->
    "(${emit(
      node.condition,
      uniformNames,
    )} ? ${emit(node.ifTrue, uniformNames)} : ${emit(node.ifFalse, uniformNames)})"

  // `-` directly before another `-` would read as the `--` decrement operator.
  is Unary -> emit(node.operand, uniformNames).let { operand ->
    if (operand.startsWith("-")) "${node.operator}($operand)" else "${node.operator}$operand"
  }

  is Comparison -> "(${emit(
    node.left,
    uniformNames,
  )} ${node.operator} ${emit(node.right, uniformNames)})"

  is Binary -> "(${emit(
    node.left,
    uniformNames,
  )} ${node.operator} ${emit(node.right, uniformNames)})"

  is Swizzle -> "${emit(node.base, uniformNames)}.${node.components}"

  is Call -> emitCall(node, uniformNames)
}

/**
 * `mirage_luma` has no AGSL/SkSL preamble helper (adding one would touch the shared preamble for a
 * single kernel), so it lowers to the same `dot(rgb, half3(0.2126, 0.7152, 0.0722))` the hand-written
 * Duotone kernel spells out. Every other [Call] is a real AGSL/SkSL builtin, constructor, or a
 * user-defined [HelperFunction] name and prints verbatim.
 */
private fun emitCall(node: Call, uniformNames: List<String>): String {
  val args = node.args.joinToString(", ") { emit(it, uniformNames) }
  return if (node.functionName == "mirage_luma") {
    "dot($args, half3(0.2126, 0.7152, 0.0722))"
  } else {
    "${node.functionName}($args)"
  }
}

private fun unresolved(): Nothing = error("a read of a local was not resolved")

/** GLSL float literals always carry a decimal point; whole values print e.g. `1.0`, not `1`. */
private fun formatLiteral(v: Float): String = if (v ==
  v.toLong().toFloat()
) {
  "${v.toLong()}.0"
} else {
  v.toString()
}

private fun typeToken(type: ShaderType): String = when (type) {
  ShaderType.Float1 -> "float"
  ShaderType.Float2 -> "float2"
  ShaderType.Float3 -> "float3"
  ShaderType.Float4 -> "float4"
  ShaderType.Half1 -> "half"
  ShaderType.Half3 -> "half3"
  ShaderType.Half4 -> "half4"
  ShaderType.Bool -> "bool"
}
