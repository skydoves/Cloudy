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
package com.skydoves.cloudy.internal

/** What the translation needs to know about the type of an AGSL value. */
internal data class AgslType(
  val base: Base,
  val rows: Int = 1,
  val columns: Int = 1,
  /** Name of the struct, for [Base.Struct]. */
  val struct: String? = null,
  val isArray: Boolean = false,
  /** Whether the value is built from number literals only. Those take the type their context asks for. */
  val isLiteral: Boolean = false,
) {
  enum class Base { Float, Half, Int, Short, Bool, Void, Shader, Struct }

  val isReal: Boolean get() = base == Base.Float || base == Base.Half
  val isInteger: Boolean get() = base == Base.Int || base == Base.Short
  val isScalar: Boolean get() = rows == 1 && columns == 1 && !isArray && struct == null
  private val isMatrix: Boolean get() = columns > 1
  private val components: Int get() = rows * columns

  /** The GLSL ES spelling. A struct keeps its own name. */
  val glsl: String
    get() = when {
      isMatrix -> if (rows == columns) "mat$rows" else "mat${columns}x$rows"
      base == Base.Void -> "void"
      base == Base.Bool -> if (rows > 1) "bvec$rows" else "bool"
      isInteger -> if (rows > 1) "ivec$rows" else "int"
      else -> if (rows > 1) "vec$rows" else "float"
    }

  /** The type one `[index]` reads. */
  fun element(): AgslType = when {
    isArray -> copy(isArray = false)
    isMatrix -> copy(columns = 1)
    else -> copy(rows = 1)
  }

  /**
   * What Skia charges to pass this value for a parameter of type [parameter], or `null` when it cannot. The
   * overload with the lowest total wins, and the one declared first wins a tie.
   */
  fun costTo(parameter: AgslType): Int? = when {
    rows != parameter.rows || columns != parameter.columns -> null
    isArray != parameter.isArray || struct != parameter.struct -> null
    base == parameter.base -> 0
    isLiteral && isInteger && (parameter.isReal || parameter.isInteger) -> 0
    isReal && parameter.isReal -> if (base == Base.Half) 1 else NARROWING
    isInteger && parameter.isInteger -> if (base == Base.Short) 1 else NARROWING
    else -> null
  }

  companion object {
    private const val NARROWING = 100

    val Float = AgslType(Base.Float)
    val Float2 = AgslType(Base.Float, rows = 2)
    val Bool = AgslType(Base.Bool)
    val Void = AgslType(Base.Void)
    val Shader = AgslType(Base.Shader)
    val Half4 = AgslType(Base.Half, rows = 4)
    val IntegerLiteral = AgslType(Base.Int, isLiteral = true)

    /** Skia prefers `half` for a real literal when both precisions fit. */
    val RealLiteral = AgslType(Base.Half, isLiteral = true)

    private val NAME =
      Regex("(float|half|int|short|bool|vec|ivec|bvec|mat)(?:([234])(?:x([234]))?)?")

    /** The built-in type called [name], or `null`. */
    fun named(name: String): AgslType? {
      if (name == "void") return Void
      if (name == "shader") return Shader
      val (family, first, second) = NAME.matchEntire(name)?.destructured ?: return null
      val base = when (family) {
        "half" -> Base.Half
        "int", "ivec" -> Base.Int
        "short" -> Base.Short
        "bool", "bvec" -> Base.Bool
        else -> Base.Float
      }
      val size = first.toIntOrNull()
      return when {
        size == null -> if (family.endsWith("vec") || family == "mat") null else AgslType(base)
        family == "mat" -> AgslType(base, rows = second.toIntOrNull() ?: size, columns = size)
        second.isEmpty() -> AgslType(base, rows = size)
        base == Base.Float || base == Base.Half -> AgslType(base, second.toInt(), size)
        else -> null
      }
    }

    /** The base of an operation on [types]: the widest one, where an integer literal does not count. */
    fun commonBase(types: List<AgslType>): Base = when {
      types.any { it.base == Base.Float } -> Base.Float

      types.any { it.base == Base.Half } -> Base.Half

      else -> types.filterNot { it.isLiteral }.ifEmpty { types }.let { typed ->
        typed.firstOrNull { it.base == Base.Int } ?: typed.first()
      }.base
    }

    /** The type of `[left] [operator] [right]`, for `+`, `-`, `*` and `/`. */
    fun arithmetic(operator: String, left: AgslType, right: AgslType): AgslType {
      val shape = when {
        operator == "*" && left.isMatrix && right.isMatrix -> left.copy(columns = right.columns)

        operator == "*" && left.isMatrix && right.rows > 1 -> left.copy(columns = 1)

        operator == "*" && right.isMatrix && left.rows > 1 -> right.copy(
          rows = right.columns,
          columns = 1,
        )

        else -> widest(listOf(left, right))
      }
      return shape.copy(
        base = commonBase(listOf(left, right)),
        isLiteral = left.isLiteral && right.isLiteral,
      )
    }

    fun widest(types: List<AgslType>): AgslType = types.maxBy { it.components }
  }
}
