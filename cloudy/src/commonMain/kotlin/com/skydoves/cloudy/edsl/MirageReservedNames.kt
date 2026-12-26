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
 * The identifiers a user-authored helper (`shaderFunction`) must not reuse — reusing one would shadow a
 * builtin/preamble/keyword and fail to compile or silently miscompile on the GPU. [BUILTIN_FUNCTIONS] is
 * fenced by the "every emitted builtin is reserved" test so the list can't drift from what
 * `ShaderValues` emits. Uniform names are per-shader, so the emitter checks those against what each
 * shader really declares; only [UNUSABLE_AS_UNIFORM] is off limits to every one of them.
 */
internal object MirageReservedNames {

  /**
   * The GLSL intrinsic/type-constructor names `ShaderValues` prints via `Call("name", ...)`, plus
   * `foilHash` — a trace-registered helper, not a GLSL builtin or a [PREAMBLE_HELPER_NAMES] preamble
   * constant, so it has no other single source to draw from. Kept in sync with the emitter by
   * [MirageReservedNamesTest]'s divergence gate. Preamble helpers (`boxRoundedSDF`, ...) are *also*
   * emitted this way but are reserved via [PREAMBLE_HELPER_NAMES] instead — listing them here too would
   * be a second source for the same name.
   */
  val BUILTIN_FUNCTIONS: Set<String> = setOf(
    "abs", "clamp", "cos", "dot", "exp", "floor", "fract", "half", "half3", "half4",
    "float2", "float3", "float4", "length", "max", "min", "mirage_luma", "mix", "mod",
    "normalize", "pow", "sin", "smoothstep", "sqrt", "step", "foilHash",
  )

  /**
   * Runtime-effect intrinsics `ShaderValues` does not emit yet. Whether redefining one compiles depends
   * on the signature and the Skia version, so the names are rejected outright.
   */
  private val OTHER_INTRINSICS: Set<String> = setOf(
    "acos", "acosh", "all", "any", "asin", "asinh", "atan", "atanh", "ceil", "cosh", "cross",
    "dFdx", "dFdy", "degrees", "distance", "equal", "exp2", "faceforward", "fromLinearSrgb",
    "fwidth", "greaterThan", "greaterThanEqual", "inverse", "inversesqrt", "isinf", "isnan",
    "lessThan", "lessThanEqual", "log", "log2", "matrixCompMult", "not", "notEqual", "premul",
    "radians", "reflect", "refract", "round", "roundEven", "saturate", "sign", "sinh", "tan",
    "tanh", "toLinearSrgb", "trunc", "unpremul",
  )

  /** Type names beyond the ones listed above; SkSL rejects any of them as an identifier. */
  private val TYPE_NAMES: Set<String> = buildSet {
    for (scalar in listOf("float", "half", "int", "bool", "short", "ushort", "uint")) {
      add(scalar)
      for (n in 2..4) add("$scalar$n")
    }
    for (n in 2..4) {
      for (prefix in listOf("vec", "ivec", "bvec", "mat")) add("$prefix$n")
      for (m in 2..4) for (prefix in listOf("float", "half", "mat")) add("$prefix${n}x$m")
    }
    addAll(listOf("shader", "colorFilter", "blender", "sampler", "sampler2D", "texture2D"))
  }

  /** Words SkSL's lexer reserves without giving them a meaning in a runtime effect. */
  private val RESERVED_WORDS: Set<String> = setOf(
    "asm", "attribute", "buffer", "case", "cast", "class", "default", "double", "enum", "extern",
    "external", "fixed", "flat", "goto", "highp", "hvec2", "inline", "input", "interface",
    "invariant", "long", "lowp", "mediump", "namespace", "noinline", "noperspective", "output",
    "packed", "precision", "public", "readonly", "samplerCube", "sizeof", "static", "struct",
    "superp", "switch", "template", "this", "typedef", "union", "unsigned", "using", "varying",
    "volatile", "workgroup", "writeonly",
  )

  /**
   * Names the emitted source itself declares: kernel arguments, `shaderFunction` parameters, the content
   * sampler, the standard uniforms and the preamble constants.
   */
  private val EMITTED_NAMES: Set<String> = setOf(
    "xy", "p", "src", "p0", "p1", "p2", "p3", "p4", "content",
    "mirageTime", "mirageResolution", "mirageDensity", "SMOOTH_EDGE_PX", "SEAM_BLEND_PX",
  )

  /** Trace locals (`_v0`), hoisted locals (`_t0`), the loop counter, and GLSL's own `gl_` prefix. */
  private val GENERATED_NAME = Regex("_[vt][0-9]+|_i|gl_.*")

  /** The GLSL/SkSL keywords a helper name must not collide with. */
  val GLSL_KEYWORDS: Set<String> = setOf(
    "if", "else", "for", "while", "do", "return", "break", "continue", "discard",
    "in", "out", "inout", "const", "uniform", "layout", "main", "kernel",
    "true", "false", "half", "float", "int", "bool", "void",
  )

  val RESERVED: Set<String> = BUILTIN_FUNCTIONS + OTHER_INTRINSICS + TYPE_NAMES + RESERVED_WORDS +
    EMITTED_NAMES + PREAMBLE_HELPER_NAMES + GLSL_KEYWORDS

  /**
   * Names no uniform can have in an emitted shader, whatever its body: the language already defines them
   * at the scope uniforms are declared in. The removed ones are only taken when a shader emits them.
   */
  val UNUSABLE_AS_UNIFORM: Set<String> = BUILTIN_FUNCTIONS + OTHER_INTRINSICS + TYPE_NAMES +
    RESERVED_WORDS + GLSL_KEYWORDS - setOf("foilHash", "mirage_luma", "premul", "kernel")

  fun isUnusableAsUniform(name: String): Boolean =
    name in UNUSABLE_AS_UNIFORM || name.startsWith("gl_")

  fun isReserved(name: String): Boolean = name in RESERVED || GENERATED_NAME.matches(name)
}
