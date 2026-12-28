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

/**
 * The table behind `ShaderMath.kt`: which operators, constructors, swizzles and built-in functions each
 * value type has. [ShaderMathSourceTest] writes the file from it and fails when the two differ.
 */
internal fun shaderMathSource(license: String): String = buildString {
  append(license)
  append(HEADER)
  val functions = shaderFunctions()
  val duplicates = functions.groupBy { it.signature }.filterValues { it.size > 1 }.keys
  check(duplicates.isEmpty()) { "declared twice: $duplicates" }
  for (function in functions) append("\n").append(function.print())
}

/** The same functions as members of a scope, so that a body with that receiver needs no import. */
internal fun shaderFunctionsSource(license: String): String = buildString {
  append(license)
  append(SCOPE_HEADER)
  for (function in shaderFunctions()) {
    append("\n").append(function.print(MAX_LINE - 2, isMember = true).trimEnd().prependIndent("  "))
    append("\n")
  }
  append("}\n")
}

private fun shaderFunctions(): List<Function> =
  operators() + comparisons() + constructors() + swizzles() + builtIns()

private const val SCOPE_HEADER = """@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy.edsl

import com.skydoves.cloudy.ExperimentalMirage
import kotlin.jvm.JvmName

// Generated from the table in ShaderMathSource.kt (desktopTest), see ShaderMath.kt.

/**
 * The operators, components and functions of the shader language, as members of the scope of a shader body.
 * A body needs no import for them.
 */
@ExperimentalMirage
public abstract class ShaderFunctions internal constructor() {
"""

private const val HEADER = """@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy.edsl

import com.skydoves.cloudy.ExperimentalMirage
import kotlin.jvm.JvmName

// Generated from the table in ShaderMathSource.kt (desktopTest). Edit the table, then run
// `UPDATE_SHADER_MATH=1 ./gradlew :cloudy:desktopTest --tests '*ShaderMathSourceTest'`.
//
// Every value type has the same operators and functions. A scalar operand can be a Kotlin Float, and a
// half value also takes a Float1 scalar, because uniforms are Float1; the result stays half.
"""

/** A value type of the DSL, named as in Kotlin and in the shader. */
private enum class Type(val constructor: String, val size: Int, val isHalf: Boolean) {
  Float1("float", 1, false),
  Float2("float2", 2, false),
  Float3("float3", 3, false),
  Float4("float4", 4, false),
  Half1("half", 1, true),
  Half3("half3", 3, true),
  Half4("half4", 4, true),
  ;

  val scalar: Type get() = if (isHalf) Half1 else Float1
  val isVector: Boolean get() = size > 1

  /** The Kotlin types a scalar argument of this type can have. */
  val scalars: List<String>
    get() = if (isHalf) listOf("Half1", "Float1", KOTLIN_FLOAT) else listOf("Float1", KOTLIN_FLOAT)
}

private const val KOTLIN_FLOAT = "Float"

/** A parameter whose Kotlin type is [type]. */
private class Param(val name: String, val type: String) {
  val node: String get() = if (type == KOTLIN_FLOAT) "lit($name)" else "$name.e"
}

/** One declaration: [head] up to the return type, returning [result] built from the node [body]. */
private class Function(
  val signature: String,
  val head: String,
  val result: String,
  val body: String,
  val doc: String? = null,
  val assignment: String = "=",
  val jvmName: String? = null,
) {
  /** The declaration as source, in lines of up to [width]. The class of a member has the marker. */
  fun print(width: Int = MAX_LINE, isMember: Boolean = false): String {
    val declaration = "public $head: $result $assignment"
    val oneLine = "$declaration $result($body)"
    return buildString {
      if (doc != null) append(kdoc(doc, width))
      if (!isMember) append("@ExperimentalMirage\n")
      if (jvmName != null) append("@JvmName(\"$jvmName\")\n")
      if (oneLine.length <= width) {
        append(oneLine)
      } else {
        append(declaration).append("\n  $result($body)")
      }
      append("\n")
    }
  }
}

private const val MAX_LINE = 100

private fun kdoc(text: String, width: Int): String {
  val oneLine = "/** $text */\n"
  if (oneLine.length <= width + 1) return oneLine
  val lines = text.split(" ").fold(listOf("")) { lines, word ->
    val line = "${lines.last()} $word"
    if (line.length + 2 <= width) lines.dropLast(1) + line else lines + " $word"
  }
  return lines.joinToString("", "/**\n", " */\n") { " *$it\n" }
}

private const val NARROWS = "The result is a half. Use `float1(value)` on the half value to " +
  "compute a position or a time."

private fun operators(): List<Function> = buildList {
  val names = mapOf("+" to "plus", "-" to "minus", "*" to "times", "/" to "div")
  for (type in Type.entries) {
    val scalars = type.scalars - type.name
    for ((symbol, name) in names) {
      fun operator(left: String, right: String) {
        val leftNode = if (left == KOTLIN_FLOAT) "lit(this)" else "e"
        val narrows = type.isHalf && "Float1" in listOf(left, right)
        add(
          Function(
            signature = "$left.$name($right)",
            head = "operator fun $left.$name(o: $right)",
            result = type.name,
            body = "Binary(\"$symbol\", $leftNode, ${Param(
              "o",
              right,
            ).node}, ShaderType.${type.name})",
            doc = if (narrows) NARROWS else null,
          ),
        )
      }
      operator(type.name, type.name)
      for (scalar in scalars) {
        operator(type.name, scalar)
        operator(scalar, type.name)
      }
    }
    add(
      Function(
        signature = "${type.name}.unaryMinus()",
        head = "operator fun ${type.name}.unaryMinus()",
        result = type.name,
        body = "Unary(\"-\", e, ShaderType.${type.name})",
      ),
    )
  }
}

private fun comparisons(): List<Function> = buildList {
  val names = listOf(
    Triple("lessThan", "<", null),
    Triple("lessThanEqual", "<=", null),
    Triple("greaterThan", ">", null),
    Triple("greaterThanEqual", ">=", null),
    Triple(
      "equalTo",
      "==",
      "Compares in the shader. Do not use Kotlin's `==` in a shader body.",
    ),
    Triple(
      "notEqualTo",
      "!=",
      "Compares in the shader. Kotlin's `!=` throws in a shader body.",
    ),
  )
  for ((name, symbol, doc) in names) {
    for (left in listOf("Float1", "Half1")) {
      for (right in listOf("Float1", "Half1", KOTLIN_FLOAT)) {
        add(
          Function(
            signature = "$left.$name($right)",
            head = "infix fun $left.$name(o: $right)",
            result = "Bool",
            body = "Comparison(\"$symbol\", e, ${Param("o", right).node})",
            doc = doc,
          ),
        )
      }
    }
    for ((left, right) in choices(listOf("Float1", "Half1", KOTLIN_FLOAT), 2)) {
      if (left == KOTLIN_FLOAT && right == KOTLIN_FLOAT) continue
      val a = Param("a", left)
      val b = Param("b", right)
      add(
        Function(
          signature = "$name($left, $right)",
          head = "fun $name(a: $left, b: $right)",
          result = "Bool",
          body = "Comparison(\"$symbol\", ${a.node}, ${b.node})",
          doc = doc ?: "The same as `a $name b`, in the order of the shader languages.",
          // On the JVM, the infix function has the same signature.
          jvmName = "${name}Function",
        ),
      )
    }
  }
  for ((name, symbol) in listOf("and" to "&&", "or" to "||")) {
    add(
      Function(
        signature = "Bool.$name(Bool)",
        head = "infix fun Bool.$name(o: Bool)",
        result = "Bool",
        body = "Comparison(\"$symbol\", e, o.e)",
      ),
    )
  }
  add(
    Function(
      signature = "Bool.not()",
      head = "operator fun Bool.not()",
      result = "Bool",
      body = "Unary(\"!\", e, ShaderType.Bool)",
    ),
  )
}

/** A top-level function that prints as `name(params)`, or with the argument nodes [args] when given. */
private fun callOf(
  name: String,
  result: Type,
  params: List<Param>,
  doc: String? = null,
  args: List<String> = params.map { it.node },
) = Function(
  signature = "$name(${params.joinToString { it.type }})",
  head = "fun $name(${params.joinToString { "${it.name}: ${it.type}" }})",
  result = result.name,
  body = "call(\"$name\", ShaderType.${result.name}, ${args.joinToString()})",
  doc = doc,
)

/** Every way to fill [slots] parameters with one of [types] each. */
private fun choices(types: List<String>, slots: Int): List<List<String>> =
  (1..slots).fold(listOf(emptyList())) { chosen, _ -> chosen.flatMap { c -> types.map { c + it } } }

private fun params(names: List<String>, types: List<String>) = names.zip(types, ::Param)

private fun constructors(): List<Function> = buildList {
  val lanes = mapOf(false to listOf("x", "y", "z", "w"), true to listOf("r", "g", "b", "a"))
  for (type in Type.entries) {
    val name = type.constructor
    val lane = lanes.getValue(type.isHalf)
    fun constructor(vararg params: Param) = add(callOf(name, type, params.toList()))
    val scalars = type.scalars

    if (!type.isVector) {
      // `float` is a Kotlin-looking name for a conversion, so the scalar is called `float1`.
      val kotlinName = if (type.isHalf) "half" else "float1"
      val from = if (type.isHalf) Type.Float1 else Type.Half1
      add(
        Function(
          signature = "$kotlinName(Float)",
          head = "fun $kotlinName(v: Float)",
          result = type.name,
          body = if (type.isHalf) "call(\"half\", ShaderType.Half1, lit(v))" else "lit(v)",
        ),
      )
      add(
        Function(
          signature = "$kotlinName(${from.name})",
          head = "fun $kotlinName(v: ${from.name})",
          result = type.name,
          body = "call(\"$name\", ShaderType.${type.name}, v.e)",
        ),
      )
      continue
    }

    for (scalar in scalars) constructor(Param("v", scalar))
    for (types in choices(scalars, type.size)) constructor(*params(lane, types).toTypedArray())
    if (!type.isHalf) {
      constructor(*params(lane, List(type.size) { "Half1" }).toTypedArray())
    }
    Type.entries.find { it.size == type.size && it.isHalf != type.isHalf }
      ?.let { constructor(Param("v", it.name)) }
    when (type) {
      Type.Float3 -> for (scalar in scalars) {
        constructor(Param("xy", "Float2"), Param("z", scalar))
        constructor(Param("x", scalar), Param("yz", "Float2"))
      }

      Type.Float4 -> {
        constructor(Param("xy", "Float2"), Param("zw", "Float2"))
        for (scalar in scalars) {
          constructor(Param("xyz", "Float3"), Param("w", scalar))
          constructor(Param("x", scalar), Param("yzw", "Float3"))
        }
        for ((first, second) in choices(scalars, 2)) {
          constructor(Param("xy", "Float2"), Param("z", first), Param("w", second))
          constructor(Param("x", first), Param("yz", "Float2"), Param("w", second))
          constructor(Param("x", first), Param("y", second), Param("zw", "Float2"))
        }
      }

      Type.Half4 -> for (color in listOf("Half3", "Float3")) {
        for (scalar in scalars) {
          constructor(Param("rgb", color), Param("a", scalar))
          constructor(Param("r", scalar), Param("gba", color))
        }
      }

      else -> Unit
    }
  }
}

private fun swizzles(): List<Function> = buildList {
  val names = mapOf(
    Type.Float2 to listOf("x", "y", "yx"),
    Type.Float3 to orders("xyz", 1) + orders("xyz", 2) + (orders("xyz", 3) - "xyz"),
    Type.Float4 to orders("xyzw", 1) + orders("xyzw", 2) + listOf("xyz", "yzw"),
    Type.Half3 to orders("rgb", 1) + (orders("rgb", 3) - "rgb"),
    Type.Half4 to listOf("r", "g", "b", "a", "rgb"),
  )
  for ((type, swizzles) in names) {
    for (swizzle in swizzles) {
      val result = Type.entries.single { it.size == swizzle.length && it.isHalf == type.isHalf }
      add(
        Function(
          signature = "${type.name}.$swizzle",
          head = "val ${type.name}.$swizzle",
          result = result.name,
          body = "Swizzle(e, \"$swizzle\", ShaderType.${result.name})",
          assignment = "get() =",
        ),
      )
    }
  }
}

/** The ordered selections of [length] different letters of [lanes]. */
private fun orders(lanes: String, length: Int): List<String> =
  (1..length).fold(listOf("")) { chosen, _ ->
    chosen.flatMap { c -> lanes.filter { it !in c }.map { c + it } }
  }

private fun builtIns(): List<Function> = buildList {
  for ((name, doc) in ONE_ARGUMENT) {
    for (type in Type.entries) add(callOf(name, type, listOf(Param("v", type.name)), doc))
  }

  for (type in Type.entries) {
    val t = type.name
    val scalars = type.scalars

    /**
     * [name] over [type]. Every parameter is a [type], or the ones named in [scalarParams] are scalars.
     * For a scalar type, any parameter can be another kind of scalar as long as one is a [type].
     */
    fun function(name: String, names: List<String>, scalarParams: List<String>, doc: String) {
      if (!type.isVector) {
        for (types in choices(scalars, names.size)) {
          if (t !in types) continue
          val narrows = type.isHalf && "Float1" in types
          add(callOf(name, type, params(names, types), if (narrows) "$doc $NARROWS" else doc))
        }
        return
      }
      add(callOf(name, type, names.map { Param(it, t) }, doc))
      for (types in choices(scalars, scalarParams.size)) {
        val scalarType = scalarParams.zip(types).toMap()
        add(callOf(name, type, names.map { Param(it, scalarType[it] ?: t) }, doc))
      }
    }

    function("min", listOf("a", "b"), listOf("b"), "The smaller of [a] and [b].")
    function("max", listOf("a", "b"), listOf("b"), "The larger of [a] and [b].")
    function(
      "mod",
      listOf("a", "b"),
      listOf("b"),
      "`a - b * floor(a / b)`, which has the sign of [b].",
    )
    function(
      "step",
      listOf("edge", "x"),
      listOf("edge"),
      "`0` where [x] is less than [edge], else `1`.",
    )
    function("clamp", listOf("v", "lo", "hi"), listOf("lo", "hi"), "[v] limited to [lo]..[hi].")
    function(
      "smoothstep",
      listOf("lo", "hi", "x"),
      listOf("lo", "hi"),
      "`0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi].",
    )
    val mix = "`a * (1 - t) + b * t`."
    function("mix", listOf("a", "b", "t"), listOf("t"), mix)

    val atan = "The angle of the point ([x], [y]) in radians, from -PI to PI."
    val pow = "[base] raised to [exponent]. Undefined for a negative [base]."
    if (type.isVector) {
      add(callOf("atan", type, listOf(Param("y", t), Param("x", t)), atan))
      add(callOf("pow", type, listOf(Param("base", t), Param("exponent", t)), pow))
      for (scalar in scalars) {
        val exponent = Param("exponent", scalar)
        val broadcast = "call(\"${type.constructor}\", ShaderType.$t, ${exponent.node})"
        add(
          callOf("pow", type, listOf(Param("base", t), exponent), pow, listOf("base.e", broadcast)),
        )
      }

      val pair = listOf(Param("a", t), Param("b", t))
      add(callOf("length", type.scalar, listOf(Param("v", t)), "The length of [v]."))
      add(callOf("distance", type.scalar, pair, "The length of `a - b`."))
      add(callOf("dot", type.scalar, pair, "The dot product of [a] and [b]."))
      add(
        callOf(
          "normalize",
          type,
          listOf(Param("v", t)),
          "[v] scaled to length 1. Undefined for a zero vector.",
        ),
      )
      val ray = listOf(Param("incident", t), Param("normal", t))
      add(
        callOf(
          "reflect",
          type,
          ray,
          "[incident] mirrored at the surface whose unit [normal] is given.",
        ),
      )
      for (scalar in scalars) {
        add(
          callOf(
            "refract",
            type,
            ray + Param("eta", scalar),
            "[incident] bent at a surface; [eta] is the ratio of the refractive indices. " +
              "Both vectors have length 1.",
          ),
        )
      }
      if (type.size == 3) add(callOf("cross", type, pair, "The cross product of [a] and [b]."))
    } else {
      function("atan", listOf("y", "x"), emptyList(), atan)
      function("pow", listOf("base", "exponent"), emptyList(), pow)
    }
  }
}

private val ONE_ARGUMENT = listOf(
  "abs" to "The absolute value.",
  "sign" to "`-1`, `0` or `1`, the sign of [v].",
  "floor" to "The nearest whole number that is not larger.",
  "ceil" to "The nearest whole number that is not smaller.",
  "fract" to "`v - floor(v)`.",
  "sqrt" to "The square root. Undefined for a negative [v].",
  "inversesqrt" to "`1 / sqrt(v)`. Undefined unless [v] is positive.",
  "exp" to "`e` raised to [v].",
  "exp2" to "`2` raised to [v].",
  "log" to "The natural logarithm. Undefined unless [v] is positive.",
  "log2" to "The base 2 logarithm. Undefined unless [v] is positive.",
  "radians" to "Degrees to radians.",
  "degrees" to "Radians to degrees.",
  "sin" to "The sine of [v] radians.",
  "cos" to "The cosine of [v] radians.",
  "tan" to "The tangent of [v] radians.",
  "asin" to "The arc sine in radians. Undefined outside `-1..1`.",
  "acos" to "The arc cosine in radians. Undefined outside `-1..1`.",
  "atan" to "The arc tangent in radians.",
)
