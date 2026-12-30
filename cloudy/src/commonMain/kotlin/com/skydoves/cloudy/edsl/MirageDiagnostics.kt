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

/**
 * What is wrong with a shader, as a constant that a test or a tool can compare. The message of a
 * [MirageShaderException] may be reworded, but a code keeps its meaning.
 */
@ExperimentalMirage
public enum class MirageDiagnosticCode {
  /** A function that records a statement, such as [guard], ran outside a shader body. */
  INTRINSIC_OUTSIDE_BODY,

  /** Not reported anymore: a shader can be built inside the body of another shader. */
  @Deprecated("A shader can be built inside the body of another shader.")
  NESTED_TRACE,

  /**
   * A name is taken by the language, a uniform or another shader function, or it is not a name in the shader
   * language at all.
   */
  RESERVED_IDENTIFIER,

  /** Shader functions call each other in a cycle. */
  FUNCTION_CYCLE,

  /** The body of a [shaderFunction], or a [guard] in it, returns another type than the declared one. */
  FUNCTION_RETURN_TYPE_MISMATCH,

  /** The arms of a [branch] or a [When] return different types. */
  BRANCH_TYPE_MISMATCH,

  /** A [When] block does not end in `otherwise`. */
  WHEN_WITHOUT_OTHERWISE,

  /** A value is used outside the block, the shader function or the shader that it belongs to. */
  VALUE_OUT_OF_SCOPE,

  /** The block of an [If] or a [loop] neither writes to a [local] from outside nor has a [guard]. */
  EMPTY_BLOCK,

  /** An `Else` does not directly follow the [If] that it belongs to. */
  MISPLACED_ELSE,

  /** A number written into the shader is NaN or infinite, or the shader divides by the number 0. */
  NON_FINITE_LITERAL,

  /**
   * A [loop] or an [unroll] has a number of iterations that a shader, or an array it reads, does not allow, or
   * the index of an array uniform is outside of it.
   */
  INVALID_LOOP_BOUND,

  /** A shader body reads or sets the `value` of a uniform, which it would keep as a constant. */
  UNIFORM_VALUE_IN_BODY,

  /** A shader body compares two shader values with `==` or `!=`, which Kotlin decides, not the shader. */
  KOTLIN_EQUALS_IN_BODY,

  /** The source uses something that no runtime shader has, such as `fwidth` or a preprocessor line. */
  FORBIDDEN_TOKEN,

  /** The source of a color filter or an overlay samples the content. */
  CONTENT_NOT_AVAILABLE,
}

/**
 * Thrown when the library finds a mistake in a shader; [MirageDiagnosticCode] lists what it looks for.
 * A syntax error in a source is reported by the platform instead, with its own exception. Android 12L and older
 * skip the shader.
 *
 * Such a mistake in a Kotlin body throws where the shader is created, or where a [shaderFunction] with an unusable name is
 * declared. [MirageDiagnosticCode.FORBIDDEN_TOKEN]
 * and [MirageDiagnosticCode.CONTENT_NOT_AVAILABLE] throw later, when the shader is compiled for
 * drawing.
 *
 * @property code what is wrong.
 * @property hint how to fix it.
 */
@ExperimentalMirage
public class MirageShaderException internal constructor(
  public val code: MirageDiagnosticCode,
  problem: String,
  public val hint: String,
) : IllegalArgumentException("$problem ($code) — $hint")
