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

/**
 * A built-in function of AGSL, for [translateAgsl].
 *
 * @property arguments How many arguments it takes.
 * @property helper The function that stands in for it in GLSL ES, called `_gles_` and its name, if GLSL ES lacks it.
 *   `saturate` has none: the translator writes a `clamp` for it.
 */
internal class AgslFunction(
  val arguments: Set<Int>,
  val result: Result = Result.Widest,
  val helper: String? = null,
) {
  enum class Result {
    /** The shape of the largest argument. It is a `half` if the arguments are, and else a `float`. */
    Widest,

    /** One number, of the same precision. */
    Scalar,

    /** A color in `half`, whatever the argument is. */
    Half3,

    /** A `bool` for each component. */
    Bools,

    Bool,
  }
}

/**
 * The built-in functions of AGSL. A call of another name keeps its name, and GLSL ES decides whether it knows the
 * function.
 */
internal val AGSL_FUNCTIONS: Map<String, AgslFunction> = buildMap {
  fun add(names: String, arguments: Int, result: AgslFunction.Result = AgslFunction.Result.Widest) {
    for (name in names.split(' ')) put(name, AgslFunction(setOf(arguments), result))
  }
  add("radians degrees sin cos tan asin acos exp log exp2 log2 sqrt inversesqrt abs sign", 1)
  add("floor ceil fract normalize inverse saturate", 1)
  add("mod min max pow step cross reflect matrixCompMult", 2)
  add("clamp mix smoothstep faceforward refract", 3)
  put("atan", AgslFunction(setOf(1, 2)))

  add("length", 1, AgslFunction.Result.Scalar)
  add("distance dot", 2, AgslFunction.Result.Scalar)

  add("any all", 1, AgslFunction.Result.Bool)
  add("not", 1, AgslFunction.Result.Bools)
  add(
    "lessThan lessThanEqual greaterThan greaterThanEqual equal notEqual",
    2,
    AgslFunction.Result.Bools,
  )

  // The content is sRGB on this path, so the conversions are too.
  val unpremul =
    "vec4 _gles_unpremul(vec4 c) { return vec4(c.rgb / max(c.a, 0.0001), c.a); }\n"
  val toLinear =
    "vec3 _gles_toLinearSrgb(vec3 c) { vec3 a = abs(c); return sign(c) * " +
      "mix(a / 12.92, pow((a + 0.055) / 1.055, vec3(2.4)), step(0.04045, a)); }\n"
  val fromLinear =
    "vec3 _gles_fromLinearSrgb(vec3 c) { vec3 a = abs(c); return sign(c) * " +
      "mix(a * 12.92, 1.055 * pow(a, vec3(1.0 / 2.4)) - 0.055, step(0.0031308, a)); }\n"
  put("unpremul", AgslFunction(setOf(1), helper = unpremul))
  put("toLinearSrgb", AgslFunction(setOf(1), AgslFunction.Result.Half3, toLinear))
  put("fromLinearSrgb", AgslFunction(setOf(1), AgslFunction.Result.Half3, fromLinear))
}

/**
 * The built-in functions of GLSL ES 3.00 that AGSL has or reserves. A function of the source needs another name
 * than these. [MirageGlslEs.glslName] renames the others.
 */
internal val GLSL_FUNCTIONS: Set<String> = setOf(
  "radians", "degrees", "sin", "cos", "tan", "asin", "acos", "atan", "sinh", "cosh", "tanh",
  "asinh", "acosh", "atanh", "pow", "exp", "log", "exp2", "log2", "sqrt", "inversesqrt", "abs",
  "sign", "floor", "trunc", "round", "roundEven", "ceil", "fract", "mod", "modf", "min", "max",
  "clamp", "mix", "step", "smoothstep", "isnan", "isinf", "floatBitsToInt", "floatBitsToUint",
  "intBitsToFloat", "uintBitsToFloat", "length", "distance", "dot", "cross", "normalize",
  "faceforward", "reflect", "refract", "matrixCompMult", "outerProduct", "transpose",
  "determinant", "inverse", "lessThan", "lessThanEqual", "greaterThan", "greaterThanEqual",
  "equal", "notEqual", "any", "all", "not", "dFdx", "dFdy", "fwidth",
  "packUnorm2x16", "unpackUnorm2x16",
)
