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

import com.skydoves.cloudy.internal.CONTENT_EDGE_NAMES
import com.skydoves.cloudy.internal.CONTENT_NAME
import com.skydoves.cloudy.internal.FRAME_UNIFORM_NAMES
import com.skydoves.cloudy.internal.PREAMBLE_CONSTANT_NAMES
import com.skydoves.cloudy.internal.PREAMBLE_HELPER_NAMES
import kotlin.math.abs

/**
 * Prints a [ShaderModule] to a ColorFilter `kernel(float2 p, half4 src)` body. One printer for both AGSL
 * and SkSL: AGSL is Skia's public (ES2-restricted) runtime-effect profile, so any expression this
 * emitter can produce compiles under both — there is no dialect branch to make here.
 *
 * [uniformNames] maps a declaration slot to its uniform identifier, so [UniformRef] prints the same
 * name the hand-written kernels read (`shadow`, `highlight`, `amount`, ...).
 */
internal fun emitColorFilterKernel(module: ShaderModule, uniformNames: List<String>): String =
  shareAll(module).let { shared ->
    checkNames(shared, uniformNames, args = setOf(KERNEL_POSITION, KERNEL_COLOR), globals = COLOR_FILTER_NAMES)
    emitHelpers(shared.helpers, uniformNames) +
      "half4 kernel(float2 $KERNEL_POSITION, half4 $KERNEL_COLOR) {\n" +
      emitBody(shared, uniformNames, indent = "    ") +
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
): String = shareAll(module).let { shared ->
  val globals = if (declaresContent) IMAGE_FILTER_NAMES else PREAMBLE_NAMES
  checkNames(shared, uniformNames, args = setOf(MAIN_POSITION), globals = globals)
  emitHelpers(shared.helpers, uniformNames) +
    "half4 main(float2 $MAIN_POSITION) {\n" +
    emitBody(shared, uniformNames, indent = "    ") +
    "}"
}

/** The argument of `main`. */
internal const val MAIN_POSITION = "xy"

/** The position that the `kernel` of a color filter gets. */
internal const val KERNEL_POSITION = "p"

/** The color that the `kernel` of a color filter gets. */
internal const val KERNEL_COLOR = "src"

/** What the compiler declares around a ColorFilter kernel, whose content-sampling `main` it appends. */
private val COLOR_FILTER_NAMES: Set<String> = setOf("kernel", CONTENT_NAME)

/** What the preamble declares ahead of a ImageFilter/Generate `main`; a ColorFilter kernel gets none of it. */
private val PREAMBLE_NAMES: Set<String> =
  PREAMBLE_HELPER_NAMES + PREAMBLE_CONSTANT_NAMES

/** The names around the `main` of an image filter, with those that Android 13 and 14 need. */
private val IMAGE_FILTER_NAMES: Set<String> = PREAMBLE_NAMES + CONTENT_NAME + CONTENT_EDGE_NAMES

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

  for ((slot, name) in uniformNames.withIndex()) {
    if (!MirageReservedNames.isIdentifier(name)) throw notAnIdentifier("uniform", name)
    if (uniformNames.indexOf(name) != slot) {
      throw MirageShaderException(
        MirageDiagnosticCode.RESERVED_IDENTIFIER,
        "two uniforms are called '$name'",
        "rename one of the properties; a private one in a superclass counts too",
      )
    }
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
        is UniformLoopIndexRef -> read(uniformNames[node.slot])
        is StandardUniform -> globals += node.uniform.uniformName
        is SampleContent -> globals += CONTENT_NAME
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
            declared += loopCounter(statement.indexName)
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
    if (name in FRAME_UNIFORM_NAMES) globals += name
  }
}

private fun emitBody(module: ShaderModule, uniformNames: List<String>, indent: String): String {
  val statements = module.statements.joinToString("") { emitStatement(it, uniformNames, indent) }
  return statements + "${indent}return ${emit(module.returnExpr, uniformNames)};\n"
}

/** Every top-level expression of a function: its return value, then each statement's, nested ones included. */
internal fun expressionRoots(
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

internal fun children(node: Expression): List<Expression> = when (node) {
  is Literal, is Argument, is UniformRef, is UniformIndexRef, is StandardUniform, is VarRef,
  is VariableRead,
  ->
    emptyList()

  is Unary -> listOf(node.operand)

  is Binary -> listOf(node.left, node.right)

  is Comparison -> listOf(node.left, node.right)

  is Swizzle -> listOf(node.base)

  is UniformLoopIndexRef -> listOf(node.index)

  is SampleContent -> listOf(node.coord)

  is SampleTexture -> listOf(node.texture, node.coord)

  is Select -> listOf(node.condition, node.ifTrue, node.ifFalse)

  is Call -> node.args
}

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

    is UniformLoopIndexRef -> node.copy(index = transform(node.index))

    is SampleContent -> node.copy(coord = transform(node.coord))

    is SampleTexture -> node.copy(texture = transform(node.texture), coord = transform(node.coord))

    is Select -> node.copy(
      condition = transform(node.condition),
      ifTrue = transform(node.ifTrue),
      ifFalse = transform(node.ifFalse),
    )

    is Call -> node.copy(args = node.args.map(transform))
  }

/**
 * This module with [replacement] in place of each node that it is not `null` for. The others go through [after]
 * once their children are replaced.
 */
internal fun ShaderModule.replacing(
  after: (Expression) -> Expression,
  replacement: (Expression) -> Expression?,
): ShaderModule {
  val replaced = HashMap<Identity, Expression>()
  fun replace(node: Expression): Expression = replaced.getOrPut(Identity(node)) {
    replacement(node) ?: after(withChildren(node, ::replace))
  }

  fun replace(statement: Statement): Statement = when (statement) {
    is Assign -> statement.copy(value = replace(statement.value))

    is Reassign -> statement.copy(value = replace(statement.value))

    is EarlyReturn -> EarlyReturn(
      replace(statement.condition),
      statement.body.map(::replace),
      replace(statement.value),
    )

    is IfBlock -> IfBlock(
      replace(statement.condition),
      statement.body.map(::replace),
      statement.elseBody.map(::replace),
    )

    is LoopStatement -> statement.copy(
      count = replace(statement.count),
      body = statement.body.map(::replace),
    )

    is DeclareLocal, is ReadMark -> statement
  }

  return ShaderModule(
    statements.map(::replace),
    replace(returnExpr),
    helpers.map { helper ->
      HelperFunction(
        helper.name,
        helper.params,
        helper.returnType,
        helper.body.map(::replace),
        replace(helper.returnExpr),
      )
    },
  )
}

/** [shareValues] over the kernel body and, each as its own scope, every helper body. */
private fun shareAll(module: ShaderModule): ShaderModule {
  val (statements, result) = shareValues(module.statements, module.returnExpr)
  return ShaderModule(statements, result, module.helpers.map { it.shared() })
}

private fun HelperFunction.shared(): HelperFunction {
  val (statements, result) = shareValues(body, returnExpr)
  return HelperFunction(name, params, returnType, statements, result)
}

/** A local, or the counter of a loop, which has the number of the loop's index. */
private val TRACE_LOCAL = Regex("\\b_([vi])([0-9]+)\\b")

/** Names a uniform by its slot, for source that is compared and never compiled. */
private object SlotNames : AbstractList<String>() {
  override val size: Int = Int.MAX_VALUE

  override fun get(index: Int): String = "slot$index"
}

/** The source of the helper with its locals renumbered from zero, so two traces of one body compare equal. */
internal fun HelperFunction.shape(): String {
  val locals = mutableMapOf<String, String>()
  return emitHelpers(listOf(shared()), SlotNames).replace(TRACE_LOCAL) { match ->
    val (kind, number) = match.destructured
    "_$kind" + locals.getOrPut(number) { "${locals.size}" }
  }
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
      val counter = loopCounter(node.indexName)
      "$indent" + "for (int $counter = 0; $counter < ${node.maxIterations}; $counter++) {\n" +
        "$innerIndent" + "float ${node.indexName} = float($counter);\n" +
        "$innerIndent" + "if (${node.indexName} >= ${emit(node.count, uniformNames)}) break;\n" +
        body + "$indent}\n"
    }
  }

private fun emit(node: Expression, uniformNames: List<String>): String = when (node) {
  is Literal -> formatLiteral(node.value)

  is Argument -> node.name

  is UniformRef -> uniformNames[node.slot]

  is UniformIndexRef -> "${uniformNames[node.slot]}[${node.index}]"

  is UniformLoopIndexRef ->
    "${uniformNames[node.slot]}[${loopCounter((node.index as VarRef).name)}]"

  is StandardUniform -> node.uniform.uniformName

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

internal fun unresolved(): Nothing = error("a read of a local was not resolved")

/** GLSL float literals always carry a decimal point; whole values print e.g. `1.0`, not `1`. */
private fun formatLiteral(v: Float): String = when {
  abs(v) < SMALLEST_LITERAL -> "0.0"
  v == v.toLong().toFloat() -> "${v.toLong()}.0"
  else -> v.toString()
}

internal fun typeToken(type: ShaderType): String = when (type) {
  ShaderType.Float1 -> "float"
  ShaderType.Float2 -> "float2"
  ShaderType.Float3 -> "float3"
  ShaderType.Float4 -> "float4"
  ShaderType.Half1 -> "half"
  ShaderType.Half3 -> "half3"
  ShaderType.Half4 -> "half4"
  ShaderType.Bool -> "bool"
}
