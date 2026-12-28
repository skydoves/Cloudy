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
import kotlin.jvm.JvmName

// Generated from the table in ShaderMathSource.kt (desktopTest). Edit the table, then run
// `UPDATE_SHADER_MATH=1 ./gradlew :cloudy:desktopTest --tests '*ShaderMathSourceTest'`.
//
// Every value type has the same operators and functions. A scalar operand can be a Kotlin Float, and a
// half value also takes a Float1 scalar, because uniforms are Float1; the result stays half.

@ExperimentalMirage
public operator fun Float1.plus(o: Float1): Float1 = Float1(Binary("+", e, o.e, ShaderType.Float1))

@ExperimentalMirage
public operator fun Float1.plus(o: Float): Float1 =
  Float1(Binary("+", e, lit(o), ShaderType.Float1))

@ExperimentalMirage
public operator fun Float.plus(o: Float1): Float1 =
  Float1(Binary("+", lit(this), o.e, ShaderType.Float1))

@ExperimentalMirage
public operator fun Float1.minus(o: Float1): Float1 = Float1(Binary("-", e, o.e, ShaderType.Float1))

@ExperimentalMirage
public operator fun Float1.minus(o: Float): Float1 =
  Float1(Binary("-", e, lit(o), ShaderType.Float1))

@ExperimentalMirage
public operator fun Float.minus(o: Float1): Float1 =
  Float1(Binary("-", lit(this), o.e, ShaderType.Float1))

@ExperimentalMirage
public operator fun Float1.times(o: Float1): Float1 = Float1(Binary("*", e, o.e, ShaderType.Float1))

@ExperimentalMirage
public operator fun Float1.times(o: Float): Float1 =
  Float1(Binary("*", e, lit(o), ShaderType.Float1))

@ExperimentalMirage
public operator fun Float.times(o: Float1): Float1 =
  Float1(Binary("*", lit(this), o.e, ShaderType.Float1))

@ExperimentalMirage
public operator fun Float1.div(o: Float1): Float1 = Float1(Binary("/", e, o.e, ShaderType.Float1))

@ExperimentalMirage
public operator fun Float1.div(o: Float): Float1 = Float1(Binary("/", e, lit(o), ShaderType.Float1))

@ExperimentalMirage
public operator fun Float.div(o: Float1): Float1 =
  Float1(Binary("/", lit(this), o.e, ShaderType.Float1))

@ExperimentalMirage
public operator fun Float1.unaryMinus(): Float1 = Float1(Unary("-", e, ShaderType.Float1))

@ExperimentalMirage
public operator fun Float2.plus(o: Float2): Float2 = Float2(Binary("+", e, o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float2.plus(o: Float1): Float2 = Float2(Binary("+", e, o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float1.plus(o: Float2): Float2 = Float2(Binary("+", e, o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float2.plus(o: Float): Float2 =
  Float2(Binary("+", e, lit(o), ShaderType.Float2))

@ExperimentalMirage
public operator fun Float.plus(o: Float2): Float2 =
  Float2(Binary("+", lit(this), o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float2.minus(o: Float2): Float2 = Float2(Binary("-", e, o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float2.minus(o: Float1): Float2 = Float2(Binary("-", e, o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float1.minus(o: Float2): Float2 = Float2(Binary("-", e, o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float2.minus(o: Float): Float2 =
  Float2(Binary("-", e, lit(o), ShaderType.Float2))

@ExperimentalMirage
public operator fun Float.minus(o: Float2): Float2 =
  Float2(Binary("-", lit(this), o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float2.times(o: Float2): Float2 = Float2(Binary("*", e, o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float2.times(o: Float1): Float2 = Float2(Binary("*", e, o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float1.times(o: Float2): Float2 = Float2(Binary("*", e, o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float2.times(o: Float): Float2 =
  Float2(Binary("*", e, lit(o), ShaderType.Float2))

@ExperimentalMirage
public operator fun Float.times(o: Float2): Float2 =
  Float2(Binary("*", lit(this), o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float2.div(o: Float2): Float2 = Float2(Binary("/", e, o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float2.div(o: Float1): Float2 = Float2(Binary("/", e, o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float1.div(o: Float2): Float2 = Float2(Binary("/", e, o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float2.div(o: Float): Float2 = Float2(Binary("/", e, lit(o), ShaderType.Float2))

@ExperimentalMirage
public operator fun Float.div(o: Float2): Float2 =
  Float2(Binary("/", lit(this), o.e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float2.unaryMinus(): Float2 = Float2(Unary("-", e, ShaderType.Float2))

@ExperimentalMirage
public operator fun Float3.plus(o: Float3): Float3 = Float3(Binary("+", e, o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float3.plus(o: Float1): Float3 = Float3(Binary("+", e, o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float1.plus(o: Float3): Float3 = Float3(Binary("+", e, o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float3.plus(o: Float): Float3 =
  Float3(Binary("+", e, lit(o), ShaderType.Float3))

@ExperimentalMirage
public operator fun Float.plus(o: Float3): Float3 =
  Float3(Binary("+", lit(this), o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float3.minus(o: Float3): Float3 = Float3(Binary("-", e, o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float3.minus(o: Float1): Float3 = Float3(Binary("-", e, o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float1.minus(o: Float3): Float3 = Float3(Binary("-", e, o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float3.minus(o: Float): Float3 =
  Float3(Binary("-", e, lit(o), ShaderType.Float3))

@ExperimentalMirage
public operator fun Float.minus(o: Float3): Float3 =
  Float3(Binary("-", lit(this), o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float3.times(o: Float3): Float3 = Float3(Binary("*", e, o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float3.times(o: Float1): Float3 = Float3(Binary("*", e, o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float1.times(o: Float3): Float3 = Float3(Binary("*", e, o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float3.times(o: Float): Float3 =
  Float3(Binary("*", e, lit(o), ShaderType.Float3))

@ExperimentalMirage
public operator fun Float.times(o: Float3): Float3 =
  Float3(Binary("*", lit(this), o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float3.div(o: Float3): Float3 = Float3(Binary("/", e, o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float3.div(o: Float1): Float3 = Float3(Binary("/", e, o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float1.div(o: Float3): Float3 = Float3(Binary("/", e, o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float3.div(o: Float): Float3 = Float3(Binary("/", e, lit(o), ShaderType.Float3))

@ExperimentalMirage
public operator fun Float.div(o: Float3): Float3 =
  Float3(Binary("/", lit(this), o.e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float3.unaryMinus(): Float3 = Float3(Unary("-", e, ShaderType.Float3))

@ExperimentalMirage
public operator fun Float4.plus(o: Float4): Float4 = Float4(Binary("+", e, o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float4.plus(o: Float1): Float4 = Float4(Binary("+", e, o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float1.plus(o: Float4): Float4 = Float4(Binary("+", e, o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float4.plus(o: Float): Float4 =
  Float4(Binary("+", e, lit(o), ShaderType.Float4))

@ExperimentalMirage
public operator fun Float.plus(o: Float4): Float4 =
  Float4(Binary("+", lit(this), o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float4.minus(o: Float4): Float4 = Float4(Binary("-", e, o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float4.minus(o: Float1): Float4 = Float4(Binary("-", e, o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float1.minus(o: Float4): Float4 = Float4(Binary("-", e, o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float4.minus(o: Float): Float4 =
  Float4(Binary("-", e, lit(o), ShaderType.Float4))

@ExperimentalMirage
public operator fun Float.minus(o: Float4): Float4 =
  Float4(Binary("-", lit(this), o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float4.times(o: Float4): Float4 = Float4(Binary("*", e, o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float4.times(o: Float1): Float4 = Float4(Binary("*", e, o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float1.times(o: Float4): Float4 = Float4(Binary("*", e, o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float4.times(o: Float): Float4 =
  Float4(Binary("*", e, lit(o), ShaderType.Float4))

@ExperimentalMirage
public operator fun Float.times(o: Float4): Float4 =
  Float4(Binary("*", lit(this), o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float4.div(o: Float4): Float4 = Float4(Binary("/", e, o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float4.div(o: Float1): Float4 = Float4(Binary("/", e, o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float1.div(o: Float4): Float4 = Float4(Binary("/", e, o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float4.div(o: Float): Float4 = Float4(Binary("/", e, lit(o), ShaderType.Float4))

@ExperimentalMirage
public operator fun Float.div(o: Float4): Float4 =
  Float4(Binary("/", lit(this), o.e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Float4.unaryMinus(): Float4 = Float4(Unary("-", e, ShaderType.Float4))

@ExperimentalMirage
public operator fun Half1.plus(o: Half1): Half1 = Half1(Binary("+", e, o.e, ShaderType.Half1))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Half1.plus(o: Float1): Half1 = Half1(Binary("+", e, o.e, ShaderType.Half1))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Float1.plus(o: Half1): Half1 = Half1(Binary("+", e, o.e, ShaderType.Half1))

@ExperimentalMirage
public operator fun Half1.plus(o: Float): Half1 = Half1(Binary("+", e, lit(o), ShaderType.Half1))

@ExperimentalMirage
public operator fun Float.plus(o: Half1): Half1 =
  Half1(Binary("+", lit(this), o.e, ShaderType.Half1))

@ExperimentalMirage
public operator fun Half1.minus(o: Half1): Half1 = Half1(Binary("-", e, o.e, ShaderType.Half1))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Half1.minus(o: Float1): Half1 = Half1(Binary("-", e, o.e, ShaderType.Half1))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Float1.minus(o: Half1): Half1 = Half1(Binary("-", e, o.e, ShaderType.Half1))

@ExperimentalMirage
public operator fun Half1.minus(o: Float): Half1 = Half1(Binary("-", e, lit(o), ShaderType.Half1))

@ExperimentalMirage
public operator fun Float.minus(o: Half1): Half1 =
  Half1(Binary("-", lit(this), o.e, ShaderType.Half1))

@ExperimentalMirage
public operator fun Half1.times(o: Half1): Half1 = Half1(Binary("*", e, o.e, ShaderType.Half1))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Half1.times(o: Float1): Half1 = Half1(Binary("*", e, o.e, ShaderType.Half1))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Float1.times(o: Half1): Half1 = Half1(Binary("*", e, o.e, ShaderType.Half1))

@ExperimentalMirage
public operator fun Half1.times(o: Float): Half1 = Half1(Binary("*", e, lit(o), ShaderType.Half1))

@ExperimentalMirage
public operator fun Float.times(o: Half1): Half1 =
  Half1(Binary("*", lit(this), o.e, ShaderType.Half1))

@ExperimentalMirage
public operator fun Half1.div(o: Half1): Half1 = Half1(Binary("/", e, o.e, ShaderType.Half1))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Half1.div(o: Float1): Half1 = Half1(Binary("/", e, o.e, ShaderType.Half1))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Float1.div(o: Half1): Half1 = Half1(Binary("/", e, o.e, ShaderType.Half1))

@ExperimentalMirage
public operator fun Half1.div(o: Float): Half1 = Half1(Binary("/", e, lit(o), ShaderType.Half1))

@ExperimentalMirage
public operator fun Float.div(o: Half1): Half1 =
  Half1(Binary("/", lit(this), o.e, ShaderType.Half1))

@ExperimentalMirage
public operator fun Half1.unaryMinus(): Half1 = Half1(Unary("-", e, ShaderType.Half1))

@ExperimentalMirage
public operator fun Half3.plus(o: Half3): Half3 = Half3(Binary("+", e, o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half3.plus(o: Half1): Half3 = Half3(Binary("+", e, o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half1.plus(o: Half3): Half3 = Half3(Binary("+", e, o.e, ShaderType.Half3))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Half3.plus(o: Float1): Half3 = Half3(Binary("+", e, o.e, ShaderType.Half3))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Float1.plus(o: Half3): Half3 = Half3(Binary("+", e, o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half3.plus(o: Float): Half3 = Half3(Binary("+", e, lit(o), ShaderType.Half3))

@ExperimentalMirage
public operator fun Float.plus(o: Half3): Half3 =
  Half3(Binary("+", lit(this), o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half3.minus(o: Half3): Half3 = Half3(Binary("-", e, o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half3.minus(o: Half1): Half3 = Half3(Binary("-", e, o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half1.minus(o: Half3): Half3 = Half3(Binary("-", e, o.e, ShaderType.Half3))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Half3.minus(o: Float1): Half3 = Half3(Binary("-", e, o.e, ShaderType.Half3))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Float1.minus(o: Half3): Half3 = Half3(Binary("-", e, o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half3.minus(o: Float): Half3 = Half3(Binary("-", e, lit(o), ShaderType.Half3))

@ExperimentalMirage
public operator fun Float.minus(o: Half3): Half3 =
  Half3(Binary("-", lit(this), o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half3.times(o: Half3): Half3 = Half3(Binary("*", e, o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half3.times(o: Half1): Half3 = Half3(Binary("*", e, o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half1.times(o: Half3): Half3 = Half3(Binary("*", e, o.e, ShaderType.Half3))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Half3.times(o: Float1): Half3 = Half3(Binary("*", e, o.e, ShaderType.Half3))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Float1.times(o: Half3): Half3 = Half3(Binary("*", e, o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half3.times(o: Float): Half3 = Half3(Binary("*", e, lit(o), ShaderType.Half3))

@ExperimentalMirage
public operator fun Float.times(o: Half3): Half3 =
  Half3(Binary("*", lit(this), o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half3.div(o: Half3): Half3 = Half3(Binary("/", e, o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half3.div(o: Half1): Half3 = Half3(Binary("/", e, o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half1.div(o: Half3): Half3 = Half3(Binary("/", e, o.e, ShaderType.Half3))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Half3.div(o: Float1): Half3 = Half3(Binary("/", e, o.e, ShaderType.Half3))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Float1.div(o: Half3): Half3 = Half3(Binary("/", e, o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half3.div(o: Float): Half3 = Half3(Binary("/", e, lit(o), ShaderType.Half3))

@ExperimentalMirage
public operator fun Float.div(o: Half3): Half3 =
  Half3(Binary("/", lit(this), o.e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half3.unaryMinus(): Half3 = Half3(Unary("-", e, ShaderType.Half3))

@ExperimentalMirage
public operator fun Half4.plus(o: Half4): Half4 = Half4(Binary("+", e, o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half4.plus(o: Half1): Half4 = Half4(Binary("+", e, o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half1.plus(o: Half4): Half4 = Half4(Binary("+", e, o.e, ShaderType.Half4))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Half4.plus(o: Float1): Half4 = Half4(Binary("+", e, o.e, ShaderType.Half4))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Float1.plus(o: Half4): Half4 = Half4(Binary("+", e, o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half4.plus(o: Float): Half4 = Half4(Binary("+", e, lit(o), ShaderType.Half4))

@ExperimentalMirage
public operator fun Float.plus(o: Half4): Half4 =
  Half4(Binary("+", lit(this), o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half4.minus(o: Half4): Half4 = Half4(Binary("-", e, o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half4.minus(o: Half1): Half4 = Half4(Binary("-", e, o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half1.minus(o: Half4): Half4 = Half4(Binary("-", e, o.e, ShaderType.Half4))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Half4.minus(o: Float1): Half4 = Half4(Binary("-", e, o.e, ShaderType.Half4))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Float1.minus(o: Half4): Half4 = Half4(Binary("-", e, o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half4.minus(o: Float): Half4 = Half4(Binary("-", e, lit(o), ShaderType.Half4))

@ExperimentalMirage
public operator fun Float.minus(o: Half4): Half4 =
  Half4(Binary("-", lit(this), o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half4.times(o: Half4): Half4 = Half4(Binary("*", e, o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half4.times(o: Half1): Half4 = Half4(Binary("*", e, o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half1.times(o: Half4): Half4 = Half4(Binary("*", e, o.e, ShaderType.Half4))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Half4.times(o: Float1): Half4 = Half4(Binary("*", e, o.e, ShaderType.Half4))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Float1.times(o: Half4): Half4 = Half4(Binary("*", e, o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half4.times(o: Float): Half4 = Half4(Binary("*", e, lit(o), ShaderType.Half4))

@ExperimentalMirage
public operator fun Float.times(o: Half4): Half4 =
  Half4(Binary("*", lit(this), o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half4.div(o: Half4): Half4 = Half4(Binary("/", e, o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half4.div(o: Half1): Half4 = Half4(Binary("/", e, o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half1.div(o: Half4): Half4 = Half4(Binary("/", e, o.e, ShaderType.Half4))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Half4.div(o: Float1): Half4 = Half4(Binary("/", e, o.e, ShaderType.Half4))

/** The result is a half. Use `float1(value)` on the half value to compute a position or a time. */
@ExperimentalMirage
public operator fun Float1.div(o: Half4): Half4 = Half4(Binary("/", e, o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half4.div(o: Float): Half4 = Half4(Binary("/", e, lit(o), ShaderType.Half4))

@ExperimentalMirage
public operator fun Float.div(o: Half4): Half4 =
  Half4(Binary("/", lit(this), o.e, ShaderType.Half4))

@ExperimentalMirage
public operator fun Half4.unaryMinus(): Half4 = Half4(Unary("-", e, ShaderType.Half4))

@ExperimentalMirage
public infix fun Float1.lessThan(o: Float1): Bool = Bool(Comparison("<", e, o.e))

@ExperimentalMirage
public infix fun Float1.lessThan(o: Half1): Bool = Bool(Comparison("<", e, o.e))

@ExperimentalMirage
public infix fun Float1.lessThan(o: Float): Bool = Bool(Comparison("<", e, lit(o)))

@ExperimentalMirage
public infix fun Half1.lessThan(o: Float1): Bool = Bool(Comparison("<", e, o.e))

@ExperimentalMirage
public infix fun Half1.lessThan(o: Half1): Bool = Bool(Comparison("<", e, o.e))

@ExperimentalMirage
public infix fun Half1.lessThan(o: Float): Bool = Bool(Comparison("<", e, lit(o)))

/** The same as `a lessThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanFunction")
public fun lessThan(a: Float1, b: Float1): Bool = Bool(Comparison("<", a.e, b.e))

/** The same as `a lessThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanFunction")
public fun lessThan(a: Float1, b: Half1): Bool = Bool(Comparison("<", a.e, b.e))

/** The same as `a lessThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanFunction")
public fun lessThan(a: Float1, b: Float): Bool = Bool(Comparison("<", a.e, lit(b)))

/** The same as `a lessThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanFunction")
public fun lessThan(a: Half1, b: Float1): Bool = Bool(Comparison("<", a.e, b.e))

/** The same as `a lessThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanFunction")
public fun lessThan(a: Half1, b: Half1): Bool = Bool(Comparison("<", a.e, b.e))

/** The same as `a lessThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanFunction")
public fun lessThan(a: Half1, b: Float): Bool = Bool(Comparison("<", a.e, lit(b)))

/** The same as `a lessThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanFunction")
public fun lessThan(a: Float, b: Float1): Bool = Bool(Comparison("<", lit(a), b.e))

/** The same as `a lessThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanFunction")
public fun lessThan(a: Float, b: Half1): Bool = Bool(Comparison("<", lit(a), b.e))

@ExperimentalMirage
public infix fun Float1.lessThanEqual(o: Float1): Bool = Bool(Comparison("<=", e, o.e))

@ExperimentalMirage
public infix fun Float1.lessThanEqual(o: Half1): Bool = Bool(Comparison("<=", e, o.e))

@ExperimentalMirage
public infix fun Float1.lessThanEqual(o: Float): Bool = Bool(Comparison("<=", e, lit(o)))

@ExperimentalMirage
public infix fun Half1.lessThanEqual(o: Float1): Bool = Bool(Comparison("<=", e, o.e))

@ExperimentalMirage
public infix fun Half1.lessThanEqual(o: Half1): Bool = Bool(Comparison("<=", e, o.e))

@ExperimentalMirage
public infix fun Half1.lessThanEqual(o: Float): Bool = Bool(Comparison("<=", e, lit(o)))

/** The same as `a lessThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanEqualFunction")
public fun lessThanEqual(a: Float1, b: Float1): Bool = Bool(Comparison("<=", a.e, b.e))

/** The same as `a lessThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanEqualFunction")
public fun lessThanEqual(a: Float1, b: Half1): Bool = Bool(Comparison("<=", a.e, b.e))

/** The same as `a lessThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanEqualFunction")
public fun lessThanEqual(a: Float1, b: Float): Bool = Bool(Comparison("<=", a.e, lit(b)))

/** The same as `a lessThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanEqualFunction")
public fun lessThanEqual(a: Half1, b: Float1): Bool = Bool(Comparison("<=", a.e, b.e))

/** The same as `a lessThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanEqualFunction")
public fun lessThanEqual(a: Half1, b: Half1): Bool = Bool(Comparison("<=", a.e, b.e))

/** The same as `a lessThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanEqualFunction")
public fun lessThanEqual(a: Half1, b: Float): Bool = Bool(Comparison("<=", a.e, lit(b)))

/** The same as `a lessThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanEqualFunction")
public fun lessThanEqual(a: Float, b: Float1): Bool = Bool(Comparison("<=", lit(a), b.e))

/** The same as `a lessThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("lessThanEqualFunction")
public fun lessThanEqual(a: Float, b: Half1): Bool = Bool(Comparison("<=", lit(a), b.e))

@ExperimentalMirage
public infix fun Float1.greaterThan(o: Float1): Bool = Bool(Comparison(">", e, o.e))

@ExperimentalMirage
public infix fun Float1.greaterThan(o: Half1): Bool = Bool(Comparison(">", e, o.e))

@ExperimentalMirage
public infix fun Float1.greaterThan(o: Float): Bool = Bool(Comparison(">", e, lit(o)))

@ExperimentalMirage
public infix fun Half1.greaterThan(o: Float1): Bool = Bool(Comparison(">", e, o.e))

@ExperimentalMirage
public infix fun Half1.greaterThan(o: Half1): Bool = Bool(Comparison(">", e, o.e))

@ExperimentalMirage
public infix fun Half1.greaterThan(o: Float): Bool = Bool(Comparison(">", e, lit(o)))

/** The same as `a greaterThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanFunction")
public fun greaterThan(a: Float1, b: Float1): Bool = Bool(Comparison(">", a.e, b.e))

/** The same as `a greaterThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanFunction")
public fun greaterThan(a: Float1, b: Half1): Bool = Bool(Comparison(">", a.e, b.e))

/** The same as `a greaterThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanFunction")
public fun greaterThan(a: Float1, b: Float): Bool = Bool(Comparison(">", a.e, lit(b)))

/** The same as `a greaterThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanFunction")
public fun greaterThan(a: Half1, b: Float1): Bool = Bool(Comparison(">", a.e, b.e))

/** The same as `a greaterThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanFunction")
public fun greaterThan(a: Half1, b: Half1): Bool = Bool(Comparison(">", a.e, b.e))

/** The same as `a greaterThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanFunction")
public fun greaterThan(a: Half1, b: Float): Bool = Bool(Comparison(">", a.e, lit(b)))

/** The same as `a greaterThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanFunction")
public fun greaterThan(a: Float, b: Float1): Bool = Bool(Comparison(">", lit(a), b.e))

/** The same as `a greaterThan b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanFunction")
public fun greaterThan(a: Float, b: Half1): Bool = Bool(Comparison(">", lit(a), b.e))

@ExperimentalMirage
public infix fun Float1.greaterThanEqual(o: Float1): Bool = Bool(Comparison(">=", e, o.e))

@ExperimentalMirage
public infix fun Float1.greaterThanEqual(o: Half1): Bool = Bool(Comparison(">=", e, o.e))

@ExperimentalMirage
public infix fun Float1.greaterThanEqual(o: Float): Bool = Bool(Comparison(">=", e, lit(o)))

@ExperimentalMirage
public infix fun Half1.greaterThanEqual(o: Float1): Bool = Bool(Comparison(">=", e, o.e))

@ExperimentalMirage
public infix fun Half1.greaterThanEqual(o: Half1): Bool = Bool(Comparison(">=", e, o.e))

@ExperimentalMirage
public infix fun Half1.greaterThanEqual(o: Float): Bool = Bool(Comparison(">=", e, lit(o)))

/** The same as `a greaterThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanEqualFunction")
public fun greaterThanEqual(a: Float1, b: Float1): Bool = Bool(Comparison(">=", a.e, b.e))

/** The same as `a greaterThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanEqualFunction")
public fun greaterThanEqual(a: Float1, b: Half1): Bool = Bool(Comparison(">=", a.e, b.e))

/** The same as `a greaterThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanEqualFunction")
public fun greaterThanEqual(a: Float1, b: Float): Bool = Bool(Comparison(">=", a.e, lit(b)))

/** The same as `a greaterThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanEqualFunction")
public fun greaterThanEqual(a: Half1, b: Float1): Bool = Bool(Comparison(">=", a.e, b.e))

/** The same as `a greaterThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanEqualFunction")
public fun greaterThanEqual(a: Half1, b: Half1): Bool = Bool(Comparison(">=", a.e, b.e))

/** The same as `a greaterThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanEqualFunction")
public fun greaterThanEqual(a: Half1, b: Float): Bool = Bool(Comparison(">=", a.e, lit(b)))

/** The same as `a greaterThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanEqualFunction")
public fun greaterThanEqual(a: Float, b: Float1): Bool = Bool(Comparison(">=", lit(a), b.e))

/** The same as `a greaterThanEqual b`, in the order of the shader languages. */
@ExperimentalMirage
@JvmName("greaterThanEqualFunction")
public fun greaterThanEqual(a: Float, b: Half1): Bool = Bool(Comparison(">=", lit(a), b.e))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
public infix fun Float1.equalTo(o: Float1): Bool = Bool(Comparison("==", e, o.e))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
public infix fun Float1.equalTo(o: Half1): Bool = Bool(Comparison("==", e, o.e))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
public infix fun Float1.equalTo(o: Float): Bool = Bool(Comparison("==", e, lit(o)))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
public infix fun Half1.equalTo(o: Float1): Bool = Bool(Comparison("==", e, o.e))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
public infix fun Half1.equalTo(o: Half1): Bool = Bool(Comparison("==", e, o.e))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
public infix fun Half1.equalTo(o: Float): Bool = Bool(Comparison("==", e, lit(o)))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
@JvmName("equalToFunction")
public fun equalTo(a: Float1, b: Float1): Bool = Bool(Comparison("==", a.e, b.e))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
@JvmName("equalToFunction")
public fun equalTo(a: Float1, b: Half1): Bool = Bool(Comparison("==", a.e, b.e))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
@JvmName("equalToFunction")
public fun equalTo(a: Float1, b: Float): Bool = Bool(Comparison("==", a.e, lit(b)))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
@JvmName("equalToFunction")
public fun equalTo(a: Half1, b: Float1): Bool = Bool(Comparison("==", a.e, b.e))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
@JvmName("equalToFunction")
public fun equalTo(a: Half1, b: Half1): Bool = Bool(Comparison("==", a.e, b.e))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
@JvmName("equalToFunction")
public fun equalTo(a: Half1, b: Float): Bool = Bool(Comparison("==", a.e, lit(b)))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
@JvmName("equalToFunction")
public fun equalTo(a: Float, b: Float1): Bool = Bool(Comparison("==", lit(a), b.e))

/** Compares in the shader. Do not use Kotlin's `==` in a shader body. */
@ExperimentalMirage
@JvmName("equalToFunction")
public fun equalTo(a: Float, b: Half1): Bool = Bool(Comparison("==", lit(a), b.e))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
public infix fun Float1.notEqualTo(o: Float1): Bool = Bool(Comparison("!=", e, o.e))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
public infix fun Float1.notEqualTo(o: Half1): Bool = Bool(Comparison("!=", e, o.e))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
public infix fun Float1.notEqualTo(o: Float): Bool = Bool(Comparison("!=", e, lit(o)))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
public infix fun Half1.notEqualTo(o: Float1): Bool = Bool(Comparison("!=", e, o.e))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
public infix fun Half1.notEqualTo(o: Half1): Bool = Bool(Comparison("!=", e, o.e))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
public infix fun Half1.notEqualTo(o: Float): Bool = Bool(Comparison("!=", e, lit(o)))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
@JvmName("notEqualToFunction")
public fun notEqualTo(a: Float1, b: Float1): Bool = Bool(Comparison("!=", a.e, b.e))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
@JvmName("notEqualToFunction")
public fun notEqualTo(a: Float1, b: Half1): Bool = Bool(Comparison("!=", a.e, b.e))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
@JvmName("notEqualToFunction")
public fun notEqualTo(a: Float1, b: Float): Bool = Bool(Comparison("!=", a.e, lit(b)))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
@JvmName("notEqualToFunction")
public fun notEqualTo(a: Half1, b: Float1): Bool = Bool(Comparison("!=", a.e, b.e))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
@JvmName("notEqualToFunction")
public fun notEqualTo(a: Half1, b: Half1): Bool = Bool(Comparison("!=", a.e, b.e))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
@JvmName("notEqualToFunction")
public fun notEqualTo(a: Half1, b: Float): Bool = Bool(Comparison("!=", a.e, lit(b)))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
@JvmName("notEqualToFunction")
public fun notEqualTo(a: Float, b: Float1): Bool = Bool(Comparison("!=", lit(a), b.e))

/** Compares in the shader. Kotlin's `!=` throws in a shader body. */
@ExperimentalMirage
@JvmName("notEqualToFunction")
public fun notEqualTo(a: Float, b: Half1): Bool = Bool(Comparison("!=", lit(a), b.e))

@ExperimentalMirage
public infix fun Bool.and(o: Bool): Bool = Bool(Comparison("&&", e, o.e))

@ExperimentalMirage
public infix fun Bool.or(o: Bool): Bool = Bool(Comparison("||", e, o.e))

@ExperimentalMirage
public operator fun Bool.not(): Bool = Bool(Unary("!", e, ShaderType.Bool))

@ExperimentalMirage
public fun float1(v: Float): Float1 = Float1(lit(v))

@ExperimentalMirage
public fun float1(v: Half1): Float1 = Float1(call("float", ShaderType.Float1, v.e))

@ExperimentalMirage
public fun float2(v: Float1): Float2 = Float2(call("float2", ShaderType.Float2, v.e))

@ExperimentalMirage
public fun float2(v: Float): Float2 = Float2(call("float2", ShaderType.Float2, lit(v)))

@ExperimentalMirage
public fun float2(x: Float1, y: Float1): Float2 =
  Float2(call("float2", ShaderType.Float2, x.e, y.e))

@ExperimentalMirage
public fun float2(x: Float1, y: Float): Float2 =
  Float2(call("float2", ShaderType.Float2, x.e, lit(y)))

@ExperimentalMirage
public fun float2(x: Float, y: Float1): Float2 =
  Float2(call("float2", ShaderType.Float2, lit(x), y.e))

@ExperimentalMirage
public fun float2(x: Float, y: Float): Float2 =
  Float2(call("float2", ShaderType.Float2, lit(x), lit(y)))

@ExperimentalMirage
public fun float2(x: Half1, y: Half1): Float2 = Float2(call("float2", ShaderType.Float2, x.e, y.e))

@ExperimentalMirage
public fun float3(v: Float1): Float3 = Float3(call("float3", ShaderType.Float3, v.e))

@ExperimentalMirage
public fun float3(v: Float): Float3 = Float3(call("float3", ShaderType.Float3, lit(v)))

@ExperimentalMirage
public fun float3(x: Float1, y: Float1, z: Float1): Float3 =
  Float3(call("float3", ShaderType.Float3, x.e, y.e, z.e))

@ExperimentalMirage
public fun float3(x: Float1, y: Float1, z: Float): Float3 =
  Float3(call("float3", ShaderType.Float3, x.e, y.e, lit(z)))

@ExperimentalMirage
public fun float3(x: Float1, y: Float, z: Float1): Float3 =
  Float3(call("float3", ShaderType.Float3, x.e, lit(y), z.e))

@ExperimentalMirage
public fun float3(x: Float1, y: Float, z: Float): Float3 =
  Float3(call("float3", ShaderType.Float3, x.e, lit(y), lit(z)))

@ExperimentalMirage
public fun float3(x: Float, y: Float1, z: Float1): Float3 =
  Float3(call("float3", ShaderType.Float3, lit(x), y.e, z.e))

@ExperimentalMirage
public fun float3(x: Float, y: Float1, z: Float): Float3 =
  Float3(call("float3", ShaderType.Float3, lit(x), y.e, lit(z)))

@ExperimentalMirage
public fun float3(x: Float, y: Float, z: Float1): Float3 =
  Float3(call("float3", ShaderType.Float3, lit(x), lit(y), z.e))

@ExperimentalMirage
public fun float3(x: Float, y: Float, z: Float): Float3 =
  Float3(call("float3", ShaderType.Float3, lit(x), lit(y), lit(z)))

@ExperimentalMirage
public fun float3(x: Half1, y: Half1, z: Half1): Float3 =
  Float3(call("float3", ShaderType.Float3, x.e, y.e, z.e))

@ExperimentalMirage
public fun float3(v: Half3): Float3 = Float3(call("float3", ShaderType.Float3, v.e))

@ExperimentalMirage
public fun float3(xy: Float2, z: Float1): Float3 =
  Float3(call("float3", ShaderType.Float3, xy.e, z.e))

@ExperimentalMirage
public fun float3(x: Float1, yz: Float2): Float3 =
  Float3(call("float3", ShaderType.Float3, x.e, yz.e))

@ExperimentalMirage
public fun float3(xy: Float2, z: Float): Float3 =
  Float3(call("float3", ShaderType.Float3, xy.e, lit(z)))

@ExperimentalMirage
public fun float3(x: Float, yz: Float2): Float3 =
  Float3(call("float3", ShaderType.Float3, lit(x), yz.e))

@ExperimentalMirage
public fun float4(v: Float1): Float4 = Float4(call("float4", ShaderType.Float4, v.e))

@ExperimentalMirage
public fun float4(v: Float): Float4 = Float4(call("float4", ShaderType.Float4, lit(v)))

@ExperimentalMirage
public fun float4(x: Float1, y: Float1, z: Float1, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, y.e, z.e, w.e))

@ExperimentalMirage
public fun float4(x: Float1, y: Float1, z: Float1, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, y.e, z.e, lit(w)))

@ExperimentalMirage
public fun float4(x: Float1, y: Float1, z: Float, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, y.e, lit(z), w.e))

@ExperimentalMirage
public fun float4(x: Float1, y: Float1, z: Float, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, y.e, lit(z), lit(w)))

@ExperimentalMirage
public fun float4(x: Float1, y: Float, z: Float1, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, lit(y), z.e, w.e))

@ExperimentalMirage
public fun float4(x: Float1, y: Float, z: Float1, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, lit(y), z.e, lit(w)))

@ExperimentalMirage
public fun float4(x: Float1, y: Float, z: Float, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, lit(y), lit(z), w.e))

@ExperimentalMirage
public fun float4(x: Float1, y: Float, z: Float, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, lit(y), lit(z), lit(w)))

@ExperimentalMirage
public fun float4(x: Float, y: Float1, z: Float1, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), y.e, z.e, w.e))

@ExperimentalMirage
public fun float4(x: Float, y: Float1, z: Float1, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), y.e, z.e, lit(w)))

@ExperimentalMirage
public fun float4(x: Float, y: Float1, z: Float, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), y.e, lit(z), w.e))

@ExperimentalMirage
public fun float4(x: Float, y: Float1, z: Float, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), y.e, lit(z), lit(w)))

@ExperimentalMirage
public fun float4(x: Float, y: Float, z: Float1, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), lit(y), z.e, w.e))

@ExperimentalMirage
public fun float4(x: Float, y: Float, z: Float1, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), lit(y), z.e, lit(w)))

@ExperimentalMirage
public fun float4(x: Float, y: Float, z: Float, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), lit(y), lit(z), w.e))

@ExperimentalMirage
public fun float4(x: Float, y: Float, z: Float, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), lit(y), lit(z), lit(w)))

@ExperimentalMirage
public fun float4(x: Half1, y: Half1, z: Half1, w: Half1): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, y.e, z.e, w.e))

@ExperimentalMirage
public fun float4(v: Half4): Float4 = Float4(call("float4", ShaderType.Float4, v.e))

@ExperimentalMirage
public fun float4(xy: Float2, zw: Float2): Float4 =
  Float4(call("float4", ShaderType.Float4, xy.e, zw.e))

@ExperimentalMirage
public fun float4(xyz: Float3, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, xyz.e, w.e))

@ExperimentalMirage
public fun float4(x: Float1, yzw: Float3): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, yzw.e))

@ExperimentalMirage
public fun float4(xyz: Float3, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, xyz.e, lit(w)))

@ExperimentalMirage
public fun float4(x: Float, yzw: Float3): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), yzw.e))

@ExperimentalMirage
public fun float4(xy: Float2, z: Float1, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, xy.e, z.e, w.e))

@ExperimentalMirage
public fun float4(x: Float1, yz: Float2, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, yz.e, w.e))

@ExperimentalMirage
public fun float4(x: Float1, y: Float1, zw: Float2): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, y.e, zw.e))

@ExperimentalMirage
public fun float4(xy: Float2, z: Float1, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, xy.e, z.e, lit(w)))

@ExperimentalMirage
public fun float4(x: Float1, yz: Float2, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, yz.e, lit(w)))

@ExperimentalMirage
public fun float4(x: Float1, y: Float, zw: Float2): Float4 =
  Float4(call("float4", ShaderType.Float4, x.e, lit(y), zw.e))

@ExperimentalMirage
public fun float4(xy: Float2, z: Float, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, xy.e, lit(z), w.e))

@ExperimentalMirage
public fun float4(x: Float, yz: Float2, w: Float1): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), yz.e, w.e))

@ExperimentalMirage
public fun float4(x: Float, y: Float1, zw: Float2): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), y.e, zw.e))

@ExperimentalMirage
public fun float4(xy: Float2, z: Float, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, xy.e, lit(z), lit(w)))

@ExperimentalMirage
public fun float4(x: Float, yz: Float2, w: Float): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), yz.e, lit(w)))

@ExperimentalMirage
public fun float4(x: Float, y: Float, zw: Float2): Float4 =
  Float4(call("float4", ShaderType.Float4, lit(x), lit(y), zw.e))

@ExperimentalMirage
public fun half(v: Float): Half1 = Half1(call("half", ShaderType.Half1, lit(v)))

@ExperimentalMirage
public fun half(v: Float1): Half1 = Half1(call("half", ShaderType.Half1, v.e))

@ExperimentalMirage
public fun half3(v: Half1): Half3 = Half3(call("half3", ShaderType.Half3, v.e))

@ExperimentalMirage
public fun half3(v: Float1): Half3 = Half3(call("half3", ShaderType.Half3, v.e))

@ExperimentalMirage
public fun half3(v: Float): Half3 = Half3(call("half3", ShaderType.Half3, lit(v)))

@ExperimentalMirage
public fun half3(r: Half1, g: Half1, b: Half1): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, g.e, b.e))

@ExperimentalMirage
public fun half3(r: Half1, g: Half1, b: Float1): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, g.e, b.e))

@ExperimentalMirage
public fun half3(r: Half1, g: Half1, b: Float): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, g.e, lit(b)))

@ExperimentalMirage
public fun half3(r: Half1, g: Float1, b: Half1): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, g.e, b.e))

@ExperimentalMirage
public fun half3(r: Half1, g: Float1, b: Float1): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, g.e, b.e))

@ExperimentalMirage
public fun half3(r: Half1, g: Float1, b: Float): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, g.e, lit(b)))

@ExperimentalMirage
public fun half3(r: Half1, g: Float, b: Half1): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, lit(g), b.e))

@ExperimentalMirage
public fun half3(r: Half1, g: Float, b: Float1): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, lit(g), b.e))

@ExperimentalMirage
public fun half3(r: Half1, g: Float, b: Float): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, lit(g), lit(b)))

@ExperimentalMirage
public fun half3(r: Float1, g: Half1, b: Half1): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, g.e, b.e))

@ExperimentalMirage
public fun half3(r: Float1, g: Half1, b: Float1): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, g.e, b.e))

@ExperimentalMirage
public fun half3(r: Float1, g: Half1, b: Float): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, g.e, lit(b)))

@ExperimentalMirage
public fun half3(r: Float1, g: Float1, b: Half1): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, g.e, b.e))

@ExperimentalMirage
public fun half3(r: Float1, g: Float1, b: Float1): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, g.e, b.e))

@ExperimentalMirage
public fun half3(r: Float1, g: Float1, b: Float): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, g.e, lit(b)))

@ExperimentalMirage
public fun half3(r: Float1, g: Float, b: Half1): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, lit(g), b.e))

@ExperimentalMirage
public fun half3(r: Float1, g: Float, b: Float1): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, lit(g), b.e))

@ExperimentalMirage
public fun half3(r: Float1, g: Float, b: Float): Half3 =
  Half3(call("half3", ShaderType.Half3, r.e, lit(g), lit(b)))

@ExperimentalMirage
public fun half3(r: Float, g: Half1, b: Half1): Half3 =
  Half3(call("half3", ShaderType.Half3, lit(r), g.e, b.e))

@ExperimentalMirage
public fun half3(r: Float, g: Half1, b: Float1): Half3 =
  Half3(call("half3", ShaderType.Half3, lit(r), g.e, b.e))

@ExperimentalMirage
public fun half3(r: Float, g: Half1, b: Float): Half3 =
  Half3(call("half3", ShaderType.Half3, lit(r), g.e, lit(b)))

@ExperimentalMirage
public fun half3(r: Float, g: Float1, b: Half1): Half3 =
  Half3(call("half3", ShaderType.Half3, lit(r), g.e, b.e))

@ExperimentalMirage
public fun half3(r: Float, g: Float1, b: Float1): Half3 =
  Half3(call("half3", ShaderType.Half3, lit(r), g.e, b.e))

@ExperimentalMirage
public fun half3(r: Float, g: Float1, b: Float): Half3 =
  Half3(call("half3", ShaderType.Half3, lit(r), g.e, lit(b)))

@ExperimentalMirage
public fun half3(r: Float, g: Float, b: Half1): Half3 =
  Half3(call("half3", ShaderType.Half3, lit(r), lit(g), b.e))

@ExperimentalMirage
public fun half3(r: Float, g: Float, b: Float1): Half3 =
  Half3(call("half3", ShaderType.Half3, lit(r), lit(g), b.e))

@ExperimentalMirage
public fun half3(r: Float, g: Float, b: Float): Half3 =
  Half3(call("half3", ShaderType.Half3, lit(r), lit(g), lit(b)))

@ExperimentalMirage
public fun half3(v: Float3): Half3 = Half3(call("half3", ShaderType.Half3, v.e))

@ExperimentalMirage
public fun half4(v: Half1): Half4 = Half4(call("half4", ShaderType.Half4, v.e))

@ExperimentalMirage
public fun half4(v: Float1): Half4 = Half4(call("half4", ShaderType.Half4, v.e))

@ExperimentalMirage
public fun half4(v: Float): Half4 = Half4(call("half4", ShaderType.Half4, lit(v)))

@ExperimentalMirage
public fun half4(r: Half1, g: Half1, b: Half1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Half1, b: Half1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Half1, b: Half1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Half1, g: Half1, b: Float1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Half1, b: Float1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Half1, b: Float1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Half1, g: Half1, b: Float, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Half1, b: Float, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Half1, b: Float, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, lit(b), lit(a)))

@ExperimentalMirage
public fun half4(r: Half1, g: Float1, b: Half1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Float1, b: Half1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Float1, b: Half1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Half1, g: Float1, b: Float1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Float1, b: Float1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Float1, b: Float1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Half1, g: Float1, b: Float, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Float1, b: Float, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Float1, b: Float, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, lit(b), lit(a)))

@ExperimentalMirage
public fun half4(r: Half1, g: Float, b: Half1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), b.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Float, b: Half1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), b.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Float, b: Half1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Half1, g: Float, b: Float1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), b.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Float, b: Float1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), b.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Float, b: Float1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Half1, g: Float, b: Float, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Float, b: Float, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Half1, g: Float, b: Float, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), lit(b), lit(a)))

@ExperimentalMirage
public fun half4(r: Float1, g: Half1, b: Half1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Half1, b: Half1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Half1, b: Half1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float1, g: Half1, b: Float1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Half1, b: Float1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Half1, b: Float1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float1, g: Half1, b: Float, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Half1, b: Float, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Half1, b: Float, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, lit(b), lit(a)))

@ExperimentalMirage
public fun half4(r: Float1, g: Float1, b: Half1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Float1, b: Half1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Float1, b: Half1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float1, g: Float1, b: Float1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Float1, b: Float1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Float1, b: Float1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float1, g: Float1, b: Float, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Float1, b: Float, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Float1, b: Float, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, g.e, lit(b), lit(a)))

@ExperimentalMirage
public fun half4(r: Float1, g: Float, b: Half1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Float, b: Half1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Float, b: Half1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float1, g: Float, b: Float1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Float, b: Float1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Float, b: Float1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float1, g: Float, b: Float, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Float, b: Float, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Float1, g: Float, b: Float, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, r.e, lit(g), lit(b), lit(a)))

@ExperimentalMirage
public fun half4(r: Float, g: Half1, b: Half1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Half1, b: Half1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Half1, b: Half1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float, g: Half1, b: Float1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Half1, b: Float1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Half1, b: Float1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float, g: Half1, b: Float, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Half1, b: Float, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Half1, b: Float, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, lit(b), lit(a)))

@ExperimentalMirage
public fun half4(r: Float, g: Float1, b: Half1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Float1, b: Half1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Float1, b: Half1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float, g: Float1, b: Float1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Float1, b: Float1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Float1, b: Float1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float, g: Float1, b: Float, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Float1, b: Float, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Float1, b: Float, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), g.e, lit(b), lit(a)))

@ExperimentalMirage
public fun half4(r: Float, g: Float, b: Half1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), lit(g), b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Float, b: Half1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), lit(g), b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Float, b: Half1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), lit(g), b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float, g: Float, b: Float1, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), lit(g), b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Float, b: Float1, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), lit(g), b.e, a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Float, b: Float1, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), lit(g), b.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float, g: Float, b: Float, a: Half1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), lit(g), lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Float, b: Float, a: Float1): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), lit(g), lit(b), a.e))

@ExperimentalMirage
public fun half4(r: Float, g: Float, b: Float, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), lit(g), lit(b), lit(a)))

@ExperimentalMirage
public fun half4(v: Float4): Half4 = Half4(call("half4", ShaderType.Half4, v.e))

@ExperimentalMirage
public fun half4(rgb: Half3, a: Half1): Half4 = Half4(call("half4", ShaderType.Half4, rgb.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, gba: Half3): Half4 = Half4(call("half4", ShaderType.Half4, r.e, gba.e))

@ExperimentalMirage
public fun half4(rgb: Half3, a: Float1): Half4 = Half4(call("half4", ShaderType.Half4, rgb.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, gba: Half3): Half4 = Half4(call("half4", ShaderType.Half4, r.e, gba.e))

@ExperimentalMirage
public fun half4(rgb: Half3, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, rgb.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float, gba: Half3): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), gba.e))

@ExperimentalMirage
public fun half4(rgb: Float3, a: Half1): Half4 = Half4(call("half4", ShaderType.Half4, rgb.e, a.e))

@ExperimentalMirage
public fun half4(r: Half1, gba: Float3): Half4 = Half4(call("half4", ShaderType.Half4, r.e, gba.e))

@ExperimentalMirage
public fun half4(rgb: Float3, a: Float1): Half4 = Half4(call("half4", ShaderType.Half4, rgb.e, a.e))

@ExperimentalMirage
public fun half4(r: Float1, gba: Float3): Half4 = Half4(call("half4", ShaderType.Half4, r.e, gba.e))

@ExperimentalMirage
public fun half4(rgb: Float3, a: Float): Half4 =
  Half4(call("half4", ShaderType.Half4, rgb.e, lit(a)))

@ExperimentalMirage
public fun half4(r: Float, gba: Float3): Half4 =
  Half4(call("half4", ShaderType.Half4, lit(r), gba.e))

@ExperimentalMirage
public val Float2.x: Float1 get() = Float1(Swizzle(e, "x", ShaderType.Float1))

@ExperimentalMirage
public val Float2.y: Float1 get() = Float1(Swizzle(e, "y", ShaderType.Float1))

@ExperimentalMirage
public val Float2.yx: Float2 get() = Float2(Swizzle(e, "yx", ShaderType.Float2))

@ExperimentalMirage
public val Float3.x: Float1 get() = Float1(Swizzle(e, "x", ShaderType.Float1))

@ExperimentalMirage
public val Float3.y: Float1 get() = Float1(Swizzle(e, "y", ShaderType.Float1))

@ExperimentalMirage
public val Float3.z: Float1 get() = Float1(Swizzle(e, "z", ShaderType.Float1))

@ExperimentalMirage
public val Float3.xy: Float2 get() = Float2(Swizzle(e, "xy", ShaderType.Float2))

@ExperimentalMirage
public val Float3.xz: Float2 get() = Float2(Swizzle(e, "xz", ShaderType.Float2))

@ExperimentalMirage
public val Float3.yx: Float2 get() = Float2(Swizzle(e, "yx", ShaderType.Float2))

@ExperimentalMirage
public val Float3.yz: Float2 get() = Float2(Swizzle(e, "yz", ShaderType.Float2))

@ExperimentalMirage
public val Float3.zx: Float2 get() = Float2(Swizzle(e, "zx", ShaderType.Float2))

@ExperimentalMirage
public val Float3.zy: Float2 get() = Float2(Swizzle(e, "zy", ShaderType.Float2))

@ExperimentalMirage
public val Float3.xzy: Float3 get() = Float3(Swizzle(e, "xzy", ShaderType.Float3))

@ExperimentalMirage
public val Float3.yxz: Float3 get() = Float3(Swizzle(e, "yxz", ShaderType.Float3))

@ExperimentalMirage
public val Float3.yzx: Float3 get() = Float3(Swizzle(e, "yzx", ShaderType.Float3))

@ExperimentalMirage
public val Float3.zxy: Float3 get() = Float3(Swizzle(e, "zxy", ShaderType.Float3))

@ExperimentalMirage
public val Float3.zyx: Float3 get() = Float3(Swizzle(e, "zyx", ShaderType.Float3))

@ExperimentalMirage
public val Float4.x: Float1 get() = Float1(Swizzle(e, "x", ShaderType.Float1))

@ExperimentalMirage
public val Float4.y: Float1 get() = Float1(Swizzle(e, "y", ShaderType.Float1))

@ExperimentalMirage
public val Float4.z: Float1 get() = Float1(Swizzle(e, "z", ShaderType.Float1))

@ExperimentalMirage
public val Float4.w: Float1 get() = Float1(Swizzle(e, "w", ShaderType.Float1))

@ExperimentalMirage
public val Float4.xy: Float2 get() = Float2(Swizzle(e, "xy", ShaderType.Float2))

@ExperimentalMirage
public val Float4.xz: Float2 get() = Float2(Swizzle(e, "xz", ShaderType.Float2))

@ExperimentalMirage
public val Float4.xw: Float2 get() = Float2(Swizzle(e, "xw", ShaderType.Float2))

@ExperimentalMirage
public val Float4.yx: Float2 get() = Float2(Swizzle(e, "yx", ShaderType.Float2))

@ExperimentalMirage
public val Float4.yz: Float2 get() = Float2(Swizzle(e, "yz", ShaderType.Float2))

@ExperimentalMirage
public val Float4.yw: Float2 get() = Float2(Swizzle(e, "yw", ShaderType.Float2))

@ExperimentalMirage
public val Float4.zx: Float2 get() = Float2(Swizzle(e, "zx", ShaderType.Float2))

@ExperimentalMirage
public val Float4.zy: Float2 get() = Float2(Swizzle(e, "zy", ShaderType.Float2))

@ExperimentalMirage
public val Float4.zw: Float2 get() = Float2(Swizzle(e, "zw", ShaderType.Float2))

@ExperimentalMirage
public val Float4.wx: Float2 get() = Float2(Swizzle(e, "wx", ShaderType.Float2))

@ExperimentalMirage
public val Float4.wy: Float2 get() = Float2(Swizzle(e, "wy", ShaderType.Float2))

@ExperimentalMirage
public val Float4.wz: Float2 get() = Float2(Swizzle(e, "wz", ShaderType.Float2))

@ExperimentalMirage
public val Float4.xyz: Float3 get() = Float3(Swizzle(e, "xyz", ShaderType.Float3))

@ExperimentalMirage
public val Float4.yzw: Float3 get() = Float3(Swizzle(e, "yzw", ShaderType.Float3))

@ExperimentalMirage
public val Half3.r: Half1 get() = Half1(Swizzle(e, "r", ShaderType.Half1))

@ExperimentalMirage
public val Half3.g: Half1 get() = Half1(Swizzle(e, "g", ShaderType.Half1))

@ExperimentalMirage
public val Half3.b: Half1 get() = Half1(Swizzle(e, "b", ShaderType.Half1))

@ExperimentalMirage
public val Half3.rbg: Half3 get() = Half3(Swizzle(e, "rbg", ShaderType.Half3))

@ExperimentalMirage
public val Half3.grb: Half3 get() = Half3(Swizzle(e, "grb", ShaderType.Half3))

@ExperimentalMirage
public val Half3.gbr: Half3 get() = Half3(Swizzle(e, "gbr", ShaderType.Half3))

@ExperimentalMirage
public val Half3.brg: Half3 get() = Half3(Swizzle(e, "brg", ShaderType.Half3))

@ExperimentalMirage
public val Half3.bgr: Half3 get() = Half3(Swizzle(e, "bgr", ShaderType.Half3))

@ExperimentalMirage
public val Half4.r: Half1 get() = Half1(Swizzle(e, "r", ShaderType.Half1))

@ExperimentalMirage
public val Half4.g: Half1 get() = Half1(Swizzle(e, "g", ShaderType.Half1))

@ExperimentalMirage
public val Half4.b: Half1 get() = Half1(Swizzle(e, "b", ShaderType.Half1))

@ExperimentalMirage
public val Half4.a: Half1 get() = Half1(Swizzle(e, "a", ShaderType.Half1))

@ExperimentalMirage
public val Half4.rgb: Half3 get() = Half3(Swizzle(e, "rgb", ShaderType.Half3))

/** The absolute value. */
@ExperimentalMirage
public fun abs(v: Float1): Float1 = Float1(call("abs", ShaderType.Float1, v.e))

/** The absolute value. */
@ExperimentalMirage
public fun abs(v: Float2): Float2 = Float2(call("abs", ShaderType.Float2, v.e))

/** The absolute value. */
@ExperimentalMirage
public fun abs(v: Float3): Float3 = Float3(call("abs", ShaderType.Float3, v.e))

/** The absolute value. */
@ExperimentalMirage
public fun abs(v: Float4): Float4 = Float4(call("abs", ShaderType.Float4, v.e))

/** The absolute value. */
@ExperimentalMirage
public fun abs(v: Half1): Half1 = Half1(call("abs", ShaderType.Half1, v.e))

/** The absolute value. */
@ExperimentalMirage
public fun abs(v: Half3): Half3 = Half3(call("abs", ShaderType.Half3, v.e))

/** The absolute value. */
@ExperimentalMirage
public fun abs(v: Half4): Half4 = Half4(call("abs", ShaderType.Half4, v.e))

/** `-1`, `0` or `1`, the sign of [v]. */
@ExperimentalMirage
public fun sign(v: Float1): Float1 = Float1(call("sign", ShaderType.Float1, v.e))

/** `-1`, `0` or `1`, the sign of [v]. */
@ExperimentalMirage
public fun sign(v: Float2): Float2 = Float2(call("sign", ShaderType.Float2, v.e))

/** `-1`, `0` or `1`, the sign of [v]. */
@ExperimentalMirage
public fun sign(v: Float3): Float3 = Float3(call("sign", ShaderType.Float3, v.e))

/** `-1`, `0` or `1`, the sign of [v]. */
@ExperimentalMirage
public fun sign(v: Float4): Float4 = Float4(call("sign", ShaderType.Float4, v.e))

/** `-1`, `0` or `1`, the sign of [v]. */
@ExperimentalMirage
public fun sign(v: Half1): Half1 = Half1(call("sign", ShaderType.Half1, v.e))

/** `-1`, `0` or `1`, the sign of [v]. */
@ExperimentalMirage
public fun sign(v: Half3): Half3 = Half3(call("sign", ShaderType.Half3, v.e))

/** `-1`, `0` or `1`, the sign of [v]. */
@ExperimentalMirage
public fun sign(v: Half4): Half4 = Half4(call("sign", ShaderType.Half4, v.e))

/** The nearest whole number that is not larger. */
@ExperimentalMirage
public fun floor(v: Float1): Float1 = Float1(call("floor", ShaderType.Float1, v.e))

/** The nearest whole number that is not larger. */
@ExperimentalMirage
public fun floor(v: Float2): Float2 = Float2(call("floor", ShaderType.Float2, v.e))

/** The nearest whole number that is not larger. */
@ExperimentalMirage
public fun floor(v: Float3): Float3 = Float3(call("floor", ShaderType.Float3, v.e))

/** The nearest whole number that is not larger. */
@ExperimentalMirage
public fun floor(v: Float4): Float4 = Float4(call("floor", ShaderType.Float4, v.e))

/** The nearest whole number that is not larger. */
@ExperimentalMirage
public fun floor(v: Half1): Half1 = Half1(call("floor", ShaderType.Half1, v.e))

/** The nearest whole number that is not larger. */
@ExperimentalMirage
public fun floor(v: Half3): Half3 = Half3(call("floor", ShaderType.Half3, v.e))

/** The nearest whole number that is not larger. */
@ExperimentalMirage
public fun floor(v: Half4): Half4 = Half4(call("floor", ShaderType.Half4, v.e))

/** The nearest whole number that is not smaller. */
@ExperimentalMirage
public fun ceil(v: Float1): Float1 = Float1(call("ceil", ShaderType.Float1, v.e))

/** The nearest whole number that is not smaller. */
@ExperimentalMirage
public fun ceil(v: Float2): Float2 = Float2(call("ceil", ShaderType.Float2, v.e))

/** The nearest whole number that is not smaller. */
@ExperimentalMirage
public fun ceil(v: Float3): Float3 = Float3(call("ceil", ShaderType.Float3, v.e))

/** The nearest whole number that is not smaller. */
@ExperimentalMirage
public fun ceil(v: Float4): Float4 = Float4(call("ceil", ShaderType.Float4, v.e))

/** The nearest whole number that is not smaller. */
@ExperimentalMirage
public fun ceil(v: Half1): Half1 = Half1(call("ceil", ShaderType.Half1, v.e))

/** The nearest whole number that is not smaller. */
@ExperimentalMirage
public fun ceil(v: Half3): Half3 = Half3(call("ceil", ShaderType.Half3, v.e))

/** The nearest whole number that is not smaller. */
@ExperimentalMirage
public fun ceil(v: Half4): Half4 = Half4(call("ceil", ShaderType.Half4, v.e))

/** `v - floor(v)`. */
@ExperimentalMirage
public fun fract(v: Float1): Float1 = Float1(call("fract", ShaderType.Float1, v.e))

/** `v - floor(v)`. */
@ExperimentalMirage
public fun fract(v: Float2): Float2 = Float2(call("fract", ShaderType.Float2, v.e))

/** `v - floor(v)`. */
@ExperimentalMirage
public fun fract(v: Float3): Float3 = Float3(call("fract", ShaderType.Float3, v.e))

/** `v - floor(v)`. */
@ExperimentalMirage
public fun fract(v: Float4): Float4 = Float4(call("fract", ShaderType.Float4, v.e))

/** `v - floor(v)`. */
@ExperimentalMirage
public fun fract(v: Half1): Half1 = Half1(call("fract", ShaderType.Half1, v.e))

/** `v - floor(v)`. */
@ExperimentalMirage
public fun fract(v: Half3): Half3 = Half3(call("fract", ShaderType.Half3, v.e))

/** `v - floor(v)`. */
@ExperimentalMirage
public fun fract(v: Half4): Half4 = Half4(call("fract", ShaderType.Half4, v.e))

/** The square root. Undefined for a negative [v]. */
@ExperimentalMirage
public fun sqrt(v: Float1): Float1 = Float1(call("sqrt", ShaderType.Float1, v.e))

/** The square root. Undefined for a negative [v]. */
@ExperimentalMirage
public fun sqrt(v: Float2): Float2 = Float2(call("sqrt", ShaderType.Float2, v.e))

/** The square root. Undefined for a negative [v]. */
@ExperimentalMirage
public fun sqrt(v: Float3): Float3 = Float3(call("sqrt", ShaderType.Float3, v.e))

/** The square root. Undefined for a negative [v]. */
@ExperimentalMirage
public fun sqrt(v: Float4): Float4 = Float4(call("sqrt", ShaderType.Float4, v.e))

/** The square root. Undefined for a negative [v]. */
@ExperimentalMirage
public fun sqrt(v: Half1): Half1 = Half1(call("sqrt", ShaderType.Half1, v.e))

/** The square root. Undefined for a negative [v]. */
@ExperimentalMirage
public fun sqrt(v: Half3): Half3 = Half3(call("sqrt", ShaderType.Half3, v.e))

/** The square root. Undefined for a negative [v]. */
@ExperimentalMirage
public fun sqrt(v: Half4): Half4 = Half4(call("sqrt", ShaderType.Half4, v.e))

/** `1 / sqrt(v)`. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun inversesqrt(v: Float1): Float1 = Float1(call("inversesqrt", ShaderType.Float1, v.e))

/** `1 / sqrt(v)`. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun inversesqrt(v: Float2): Float2 = Float2(call("inversesqrt", ShaderType.Float2, v.e))

/** `1 / sqrt(v)`. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun inversesqrt(v: Float3): Float3 = Float3(call("inversesqrt", ShaderType.Float3, v.e))

/** `1 / sqrt(v)`. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun inversesqrt(v: Float4): Float4 = Float4(call("inversesqrt", ShaderType.Float4, v.e))

/** `1 / sqrt(v)`. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun inversesqrt(v: Half1): Half1 = Half1(call("inversesqrt", ShaderType.Half1, v.e))

/** `1 / sqrt(v)`. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun inversesqrt(v: Half3): Half3 = Half3(call("inversesqrt", ShaderType.Half3, v.e))

/** `1 / sqrt(v)`. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun inversesqrt(v: Half4): Half4 = Half4(call("inversesqrt", ShaderType.Half4, v.e))

/** `e` raised to [v]. */
@ExperimentalMirage
public fun exp(v: Float1): Float1 = Float1(call("exp", ShaderType.Float1, v.e))

/** `e` raised to [v]. */
@ExperimentalMirage
public fun exp(v: Float2): Float2 = Float2(call("exp", ShaderType.Float2, v.e))

/** `e` raised to [v]. */
@ExperimentalMirage
public fun exp(v: Float3): Float3 = Float3(call("exp", ShaderType.Float3, v.e))

/** `e` raised to [v]. */
@ExperimentalMirage
public fun exp(v: Float4): Float4 = Float4(call("exp", ShaderType.Float4, v.e))

/** `e` raised to [v]. */
@ExperimentalMirage
public fun exp(v: Half1): Half1 = Half1(call("exp", ShaderType.Half1, v.e))

/** `e` raised to [v]. */
@ExperimentalMirage
public fun exp(v: Half3): Half3 = Half3(call("exp", ShaderType.Half3, v.e))

/** `e` raised to [v]. */
@ExperimentalMirage
public fun exp(v: Half4): Half4 = Half4(call("exp", ShaderType.Half4, v.e))

/** `2` raised to [v]. */
@ExperimentalMirage
public fun exp2(v: Float1): Float1 = Float1(call("exp2", ShaderType.Float1, v.e))

/** `2` raised to [v]. */
@ExperimentalMirage
public fun exp2(v: Float2): Float2 = Float2(call("exp2", ShaderType.Float2, v.e))

/** `2` raised to [v]. */
@ExperimentalMirage
public fun exp2(v: Float3): Float3 = Float3(call("exp2", ShaderType.Float3, v.e))

/** `2` raised to [v]. */
@ExperimentalMirage
public fun exp2(v: Float4): Float4 = Float4(call("exp2", ShaderType.Float4, v.e))

/** `2` raised to [v]. */
@ExperimentalMirage
public fun exp2(v: Half1): Half1 = Half1(call("exp2", ShaderType.Half1, v.e))

/** `2` raised to [v]. */
@ExperimentalMirage
public fun exp2(v: Half3): Half3 = Half3(call("exp2", ShaderType.Half3, v.e))

/** `2` raised to [v]. */
@ExperimentalMirage
public fun exp2(v: Half4): Half4 = Half4(call("exp2", ShaderType.Half4, v.e))

/** The natural logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log(v: Float1): Float1 = Float1(call("log", ShaderType.Float1, v.e))

/** The natural logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log(v: Float2): Float2 = Float2(call("log", ShaderType.Float2, v.e))

/** The natural logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log(v: Float3): Float3 = Float3(call("log", ShaderType.Float3, v.e))

/** The natural logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log(v: Float4): Float4 = Float4(call("log", ShaderType.Float4, v.e))

/** The natural logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log(v: Half1): Half1 = Half1(call("log", ShaderType.Half1, v.e))

/** The natural logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log(v: Half3): Half3 = Half3(call("log", ShaderType.Half3, v.e))

/** The natural logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log(v: Half4): Half4 = Half4(call("log", ShaderType.Half4, v.e))

/** The base 2 logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log2(v: Float1): Float1 = Float1(call("log2", ShaderType.Float1, v.e))

/** The base 2 logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log2(v: Float2): Float2 = Float2(call("log2", ShaderType.Float2, v.e))

/** The base 2 logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log2(v: Float3): Float3 = Float3(call("log2", ShaderType.Float3, v.e))

/** The base 2 logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log2(v: Float4): Float4 = Float4(call("log2", ShaderType.Float4, v.e))

/** The base 2 logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log2(v: Half1): Half1 = Half1(call("log2", ShaderType.Half1, v.e))

/** The base 2 logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log2(v: Half3): Half3 = Half3(call("log2", ShaderType.Half3, v.e))

/** The base 2 logarithm. Undefined unless [v] is positive. */
@ExperimentalMirage
public fun log2(v: Half4): Half4 = Half4(call("log2", ShaderType.Half4, v.e))

/** Degrees to radians. */
@ExperimentalMirage
public fun radians(v: Float1): Float1 = Float1(call("radians", ShaderType.Float1, v.e))

/** Degrees to radians. */
@ExperimentalMirage
public fun radians(v: Float2): Float2 = Float2(call("radians", ShaderType.Float2, v.e))

/** Degrees to radians. */
@ExperimentalMirage
public fun radians(v: Float3): Float3 = Float3(call("radians", ShaderType.Float3, v.e))

/** Degrees to radians. */
@ExperimentalMirage
public fun radians(v: Float4): Float4 = Float4(call("radians", ShaderType.Float4, v.e))

/** Degrees to radians. */
@ExperimentalMirage
public fun radians(v: Half1): Half1 = Half1(call("radians", ShaderType.Half1, v.e))

/** Degrees to radians. */
@ExperimentalMirage
public fun radians(v: Half3): Half3 = Half3(call("radians", ShaderType.Half3, v.e))

/** Degrees to radians. */
@ExperimentalMirage
public fun radians(v: Half4): Half4 = Half4(call("radians", ShaderType.Half4, v.e))

/** Radians to degrees. */
@ExperimentalMirage
public fun degrees(v: Float1): Float1 = Float1(call("degrees", ShaderType.Float1, v.e))

/** Radians to degrees. */
@ExperimentalMirage
public fun degrees(v: Float2): Float2 = Float2(call("degrees", ShaderType.Float2, v.e))

/** Radians to degrees. */
@ExperimentalMirage
public fun degrees(v: Float3): Float3 = Float3(call("degrees", ShaderType.Float3, v.e))

/** Radians to degrees. */
@ExperimentalMirage
public fun degrees(v: Float4): Float4 = Float4(call("degrees", ShaderType.Float4, v.e))

/** Radians to degrees. */
@ExperimentalMirage
public fun degrees(v: Half1): Half1 = Half1(call("degrees", ShaderType.Half1, v.e))

/** Radians to degrees. */
@ExperimentalMirage
public fun degrees(v: Half3): Half3 = Half3(call("degrees", ShaderType.Half3, v.e))

/** Radians to degrees. */
@ExperimentalMirage
public fun degrees(v: Half4): Half4 = Half4(call("degrees", ShaderType.Half4, v.e))

/** The sine of [v] radians. */
@ExperimentalMirage
public fun sin(v: Float1): Float1 = Float1(call("sin", ShaderType.Float1, v.e))

/** The sine of [v] radians. */
@ExperimentalMirage
public fun sin(v: Float2): Float2 = Float2(call("sin", ShaderType.Float2, v.e))

/** The sine of [v] radians. */
@ExperimentalMirage
public fun sin(v: Float3): Float3 = Float3(call("sin", ShaderType.Float3, v.e))

/** The sine of [v] radians. */
@ExperimentalMirage
public fun sin(v: Float4): Float4 = Float4(call("sin", ShaderType.Float4, v.e))

/** The sine of [v] radians. */
@ExperimentalMirage
public fun sin(v: Half1): Half1 = Half1(call("sin", ShaderType.Half1, v.e))

/** The sine of [v] radians. */
@ExperimentalMirage
public fun sin(v: Half3): Half3 = Half3(call("sin", ShaderType.Half3, v.e))

/** The sine of [v] radians. */
@ExperimentalMirage
public fun sin(v: Half4): Half4 = Half4(call("sin", ShaderType.Half4, v.e))

/** The cosine of [v] radians. */
@ExperimentalMirage
public fun cos(v: Float1): Float1 = Float1(call("cos", ShaderType.Float1, v.e))

/** The cosine of [v] radians. */
@ExperimentalMirage
public fun cos(v: Float2): Float2 = Float2(call("cos", ShaderType.Float2, v.e))

/** The cosine of [v] radians. */
@ExperimentalMirage
public fun cos(v: Float3): Float3 = Float3(call("cos", ShaderType.Float3, v.e))

/** The cosine of [v] radians. */
@ExperimentalMirage
public fun cos(v: Float4): Float4 = Float4(call("cos", ShaderType.Float4, v.e))

/** The cosine of [v] radians. */
@ExperimentalMirage
public fun cos(v: Half1): Half1 = Half1(call("cos", ShaderType.Half1, v.e))

/** The cosine of [v] radians. */
@ExperimentalMirage
public fun cos(v: Half3): Half3 = Half3(call("cos", ShaderType.Half3, v.e))

/** The cosine of [v] radians. */
@ExperimentalMirage
public fun cos(v: Half4): Half4 = Half4(call("cos", ShaderType.Half4, v.e))

/** The tangent of [v] radians. */
@ExperimentalMirage
public fun tan(v: Float1): Float1 = Float1(call("tan", ShaderType.Float1, v.e))

/** The tangent of [v] radians. */
@ExperimentalMirage
public fun tan(v: Float2): Float2 = Float2(call("tan", ShaderType.Float2, v.e))

/** The tangent of [v] radians. */
@ExperimentalMirage
public fun tan(v: Float3): Float3 = Float3(call("tan", ShaderType.Float3, v.e))

/** The tangent of [v] radians. */
@ExperimentalMirage
public fun tan(v: Float4): Float4 = Float4(call("tan", ShaderType.Float4, v.e))

/** The tangent of [v] radians. */
@ExperimentalMirage
public fun tan(v: Half1): Half1 = Half1(call("tan", ShaderType.Half1, v.e))

/** The tangent of [v] radians. */
@ExperimentalMirage
public fun tan(v: Half3): Half3 = Half3(call("tan", ShaderType.Half3, v.e))

/** The tangent of [v] radians. */
@ExperimentalMirage
public fun tan(v: Half4): Half4 = Half4(call("tan", ShaderType.Half4, v.e))

/** The arc sine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun asin(v: Float1): Float1 = Float1(call("asin", ShaderType.Float1, v.e))

/** The arc sine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun asin(v: Float2): Float2 = Float2(call("asin", ShaderType.Float2, v.e))

/** The arc sine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun asin(v: Float3): Float3 = Float3(call("asin", ShaderType.Float3, v.e))

/** The arc sine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun asin(v: Float4): Float4 = Float4(call("asin", ShaderType.Float4, v.e))

/** The arc sine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun asin(v: Half1): Half1 = Half1(call("asin", ShaderType.Half1, v.e))

/** The arc sine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun asin(v: Half3): Half3 = Half3(call("asin", ShaderType.Half3, v.e))

/** The arc sine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun asin(v: Half4): Half4 = Half4(call("asin", ShaderType.Half4, v.e))

/** The arc cosine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun acos(v: Float1): Float1 = Float1(call("acos", ShaderType.Float1, v.e))

/** The arc cosine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun acos(v: Float2): Float2 = Float2(call("acos", ShaderType.Float2, v.e))

/** The arc cosine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun acos(v: Float3): Float3 = Float3(call("acos", ShaderType.Float3, v.e))

/** The arc cosine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun acos(v: Float4): Float4 = Float4(call("acos", ShaderType.Float4, v.e))

/** The arc cosine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun acos(v: Half1): Half1 = Half1(call("acos", ShaderType.Half1, v.e))

/** The arc cosine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun acos(v: Half3): Half3 = Half3(call("acos", ShaderType.Half3, v.e))

/** The arc cosine in radians. Undefined outside `-1..1`. */
@ExperimentalMirage
public fun acos(v: Half4): Half4 = Half4(call("acos", ShaderType.Half4, v.e))

/** The arc tangent in radians. */
@ExperimentalMirage
public fun atan(v: Float1): Float1 = Float1(call("atan", ShaderType.Float1, v.e))

/** The arc tangent in radians. */
@ExperimentalMirage
public fun atan(v: Float2): Float2 = Float2(call("atan", ShaderType.Float2, v.e))

/** The arc tangent in radians. */
@ExperimentalMirage
public fun atan(v: Float3): Float3 = Float3(call("atan", ShaderType.Float3, v.e))

/** The arc tangent in radians. */
@ExperimentalMirage
public fun atan(v: Float4): Float4 = Float4(call("atan", ShaderType.Float4, v.e))

/** The arc tangent in radians. */
@ExperimentalMirage
public fun atan(v: Half1): Half1 = Half1(call("atan", ShaderType.Half1, v.e))

/** The arc tangent in radians. */
@ExperimentalMirage
public fun atan(v: Half3): Half3 = Half3(call("atan", ShaderType.Half3, v.e))

/** The arc tangent in radians. */
@ExperimentalMirage
public fun atan(v: Half4): Half4 = Half4(call("atan", ShaderType.Half4, v.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float1, b: Float1): Float1 = Float1(call("min", ShaderType.Float1, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float1, b: Float): Float1 = Float1(call("min", ShaderType.Float1, a.e, lit(b)))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float, b: Float1): Float1 = Float1(call("min", ShaderType.Float1, lit(a), b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float1, b: Float1): Float1 = Float1(call("max", ShaderType.Float1, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float1, b: Float): Float1 = Float1(call("max", ShaderType.Float1, a.e, lit(b)))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float, b: Float1): Float1 = Float1(call("max", ShaderType.Float1, lit(a), b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float1, b: Float1): Float1 = Float1(call("mod", ShaderType.Float1, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float1, b: Float): Float1 = Float1(call("mod", ShaderType.Float1, a.e, lit(b)))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float, b: Float1): Float1 = Float1(call("mod", ShaderType.Float1, lit(a), b.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float1, x: Float1): Float1 =
  Float1(call("step", ShaderType.Float1, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float1, x: Float): Float1 =
  Float1(call("step", ShaderType.Float1, edge.e, lit(x)))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float, x: Float1): Float1 =
  Float1(call("step", ShaderType.Float1, lit(edge), x.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float1, lo: Float1, hi: Float1): Float1 =
  Float1(call("clamp", ShaderType.Float1, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float1, lo: Float1, hi: Float): Float1 =
  Float1(call("clamp", ShaderType.Float1, v.e, lo.e, lit(hi)))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float1, lo: Float, hi: Float1): Float1 =
  Float1(call("clamp", ShaderType.Float1, v.e, lit(lo), hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float1, lo: Float, hi: Float): Float1 =
  Float1(call("clamp", ShaderType.Float1, v.e, lit(lo), lit(hi)))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float, lo: Float1, hi: Float1): Float1 =
  Float1(call("clamp", ShaderType.Float1, lit(v), lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float, lo: Float1, hi: Float): Float1 =
  Float1(call("clamp", ShaderType.Float1, lit(v), lo.e, lit(hi)))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float, lo: Float, hi: Float1): Float1 =
  Float1(call("clamp", ShaderType.Float1, lit(v), lit(lo), hi.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float1, x: Float1): Float1 =
  Float1(call("smoothstep", ShaderType.Float1, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float1, x: Float): Float1 =
  Float1(call("smoothstep", ShaderType.Float1, lo.e, hi.e, lit(x)))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float, x: Float1): Float1 =
  Float1(call("smoothstep", ShaderType.Float1, lo.e, lit(hi), x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float, x: Float): Float1 =
  Float1(call("smoothstep", ShaderType.Float1, lo.e, lit(hi), lit(x)))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float1, x: Float1): Float1 =
  Float1(call("smoothstep", ShaderType.Float1, lit(lo), hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float1, x: Float): Float1 =
  Float1(call("smoothstep", ShaderType.Float1, lit(lo), hi.e, lit(x)))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float, x: Float1): Float1 =
  Float1(call("smoothstep", ShaderType.Float1, lit(lo), lit(hi), x.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float1, b: Float1, t: Float1): Float1 =
  Float1(call("mix", ShaderType.Float1, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float1, b: Float1, t: Float): Float1 =
  Float1(call("mix", ShaderType.Float1, a.e, b.e, lit(t)))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float1, b: Float, t: Float1): Float1 =
  Float1(call("mix", ShaderType.Float1, a.e, lit(b), t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float1, b: Float, t: Float): Float1 =
  Float1(call("mix", ShaderType.Float1, a.e, lit(b), lit(t)))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float, b: Float1, t: Float1): Float1 =
  Float1(call("mix", ShaderType.Float1, lit(a), b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float, b: Float1, t: Float): Float1 =
  Float1(call("mix", ShaderType.Float1, lit(a), b.e, lit(t)))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float, b: Float, t: Float1): Float1 =
  Float1(call("mix", ShaderType.Float1, lit(a), lit(b), t.e))

/** The angle of the point ([x], [y]) in radians, from -PI to PI. */
@ExperimentalMirage
public fun atan(y: Float1, x: Float1): Float1 = Float1(call("atan", ShaderType.Float1, y.e, x.e))

/** The angle of the point ([x], [y]) in radians, from -PI to PI. */
@ExperimentalMirage
public fun atan(y: Float1, x: Float): Float1 = Float1(call("atan", ShaderType.Float1, y.e, lit(x)))

/** The angle of the point ([x], [y]) in radians, from -PI to PI. */
@ExperimentalMirage
public fun atan(y: Float, x: Float1): Float1 = Float1(call("atan", ShaderType.Float1, lit(y), x.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float1, exponent: Float1): Float1 =
  Float1(call("pow", ShaderType.Float1, base.e, exponent.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float1, exponent: Float): Float1 =
  Float1(call("pow", ShaderType.Float1, base.e, lit(exponent)))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float, exponent: Float1): Float1 =
  Float1(call("pow", ShaderType.Float1, lit(base), exponent.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float2, b: Float2): Float2 = Float2(call("min", ShaderType.Float2, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float2, b: Float1): Float2 = Float2(call("min", ShaderType.Float2, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float2, b: Float): Float2 = Float2(call("min", ShaderType.Float2, a.e, lit(b)))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float2, b: Float2): Float2 = Float2(call("max", ShaderType.Float2, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float2, b: Float1): Float2 = Float2(call("max", ShaderType.Float2, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float2, b: Float): Float2 = Float2(call("max", ShaderType.Float2, a.e, lit(b)))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float2, b: Float2): Float2 = Float2(call("mod", ShaderType.Float2, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float2, b: Float1): Float2 = Float2(call("mod", ShaderType.Float2, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float2, b: Float): Float2 = Float2(call("mod", ShaderType.Float2, a.e, lit(b)))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float2, x: Float2): Float2 =
  Float2(call("step", ShaderType.Float2, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float1, x: Float2): Float2 =
  Float2(call("step", ShaderType.Float2, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float, x: Float2): Float2 =
  Float2(call("step", ShaderType.Float2, lit(edge), x.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float2, lo: Float2, hi: Float2): Float2 =
  Float2(call("clamp", ShaderType.Float2, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float2, lo: Float1, hi: Float1): Float2 =
  Float2(call("clamp", ShaderType.Float2, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float2, lo: Float1, hi: Float): Float2 =
  Float2(call("clamp", ShaderType.Float2, v.e, lo.e, lit(hi)))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float2, lo: Float, hi: Float1): Float2 =
  Float2(call("clamp", ShaderType.Float2, v.e, lit(lo), hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float2, lo: Float, hi: Float): Float2 =
  Float2(call("clamp", ShaderType.Float2, v.e, lit(lo), lit(hi)))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float2, hi: Float2, x: Float2): Float2 =
  Float2(call("smoothstep", ShaderType.Float2, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float1, x: Float2): Float2 =
  Float2(call("smoothstep", ShaderType.Float2, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float, x: Float2): Float2 =
  Float2(call("smoothstep", ShaderType.Float2, lo.e, lit(hi), x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float1, x: Float2): Float2 =
  Float2(call("smoothstep", ShaderType.Float2, lit(lo), hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float, x: Float2): Float2 =
  Float2(call("smoothstep", ShaderType.Float2, lit(lo), lit(hi), x.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float2, b: Float2, t: Float2): Float2 =
  Float2(call("mix", ShaderType.Float2, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float2, b: Float2, t: Float1): Float2 =
  Float2(call("mix", ShaderType.Float2, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float2, b: Float2, t: Float): Float2 =
  Float2(call("mix", ShaderType.Float2, a.e, b.e, lit(t)))

/** The angle of the point ([x], [y]) in radians, from -PI to PI. */
@ExperimentalMirage
public fun atan(y: Float2, x: Float2): Float2 = Float2(call("atan", ShaderType.Float2, y.e, x.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float2, exponent: Float2): Float2 =
  Float2(call("pow", ShaderType.Float2, base.e, exponent.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float2, exponent: Float1): Float2 =
  Float2(call("pow", ShaderType.Float2, base.e, call("float2", ShaderType.Float2, exponent.e)))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float2, exponent: Float): Float2 =
  Float2(call("pow", ShaderType.Float2, base.e, call("float2", ShaderType.Float2, lit(exponent))))

/** The length of [v]. */
@ExperimentalMirage
public fun length(v: Float2): Float1 = Float1(call("length", ShaderType.Float1, v.e))

/** The length of `a - b`. */
@ExperimentalMirage
public fun distance(a: Float2, b: Float2): Float1 =
  Float1(call("distance", ShaderType.Float1, a.e, b.e))

/** The dot product of [a] and [b]. */
@ExperimentalMirage
public fun dot(a: Float2, b: Float2): Float1 = Float1(call("dot", ShaderType.Float1, a.e, b.e))

/** [v] scaled to length 1. Undefined for a zero vector. */
@ExperimentalMirage
public fun normalize(v: Float2): Float2 = Float2(call("normalize", ShaderType.Float2, v.e))

/** [incident] mirrored at the surface whose unit [normal] is given. */
@ExperimentalMirage
public fun reflect(incident: Float2, normal: Float2): Float2 =
  Float2(call("reflect", ShaderType.Float2, incident.e, normal.e))

/**
 * [incident] bent at a surface; [eta] is the ratio of the refractive indices. Both vectors have
 * length 1.
 */
@ExperimentalMirage
public fun refract(incident: Float2, normal: Float2, eta: Float1): Float2 =
  Float2(call("refract", ShaderType.Float2, incident.e, normal.e, eta.e))

/**
 * [incident] bent at a surface; [eta] is the ratio of the refractive indices. Both vectors have
 * length 1.
 */
@ExperimentalMirage
public fun refract(incident: Float2, normal: Float2, eta: Float): Float2 =
  Float2(call("refract", ShaderType.Float2, incident.e, normal.e, lit(eta)))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float3, b: Float3): Float3 = Float3(call("min", ShaderType.Float3, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float3, b: Float1): Float3 = Float3(call("min", ShaderType.Float3, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float3, b: Float): Float3 = Float3(call("min", ShaderType.Float3, a.e, lit(b)))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float3, b: Float3): Float3 = Float3(call("max", ShaderType.Float3, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float3, b: Float1): Float3 = Float3(call("max", ShaderType.Float3, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float3, b: Float): Float3 = Float3(call("max", ShaderType.Float3, a.e, lit(b)))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float3, b: Float3): Float3 = Float3(call("mod", ShaderType.Float3, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float3, b: Float1): Float3 = Float3(call("mod", ShaderType.Float3, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float3, b: Float): Float3 = Float3(call("mod", ShaderType.Float3, a.e, lit(b)))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float3, x: Float3): Float3 =
  Float3(call("step", ShaderType.Float3, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float1, x: Float3): Float3 =
  Float3(call("step", ShaderType.Float3, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float, x: Float3): Float3 =
  Float3(call("step", ShaderType.Float3, lit(edge), x.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float3, lo: Float3, hi: Float3): Float3 =
  Float3(call("clamp", ShaderType.Float3, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float3, lo: Float1, hi: Float1): Float3 =
  Float3(call("clamp", ShaderType.Float3, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float3, lo: Float1, hi: Float): Float3 =
  Float3(call("clamp", ShaderType.Float3, v.e, lo.e, lit(hi)))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float3, lo: Float, hi: Float1): Float3 =
  Float3(call("clamp", ShaderType.Float3, v.e, lit(lo), hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float3, lo: Float, hi: Float): Float3 =
  Float3(call("clamp", ShaderType.Float3, v.e, lit(lo), lit(hi)))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float3, hi: Float3, x: Float3): Float3 =
  Float3(call("smoothstep", ShaderType.Float3, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float1, x: Float3): Float3 =
  Float3(call("smoothstep", ShaderType.Float3, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float, x: Float3): Float3 =
  Float3(call("smoothstep", ShaderType.Float3, lo.e, lit(hi), x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float1, x: Float3): Float3 =
  Float3(call("smoothstep", ShaderType.Float3, lit(lo), hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float, x: Float3): Float3 =
  Float3(call("smoothstep", ShaderType.Float3, lit(lo), lit(hi), x.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float3, b: Float3, t: Float3): Float3 =
  Float3(call("mix", ShaderType.Float3, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float3, b: Float3, t: Float1): Float3 =
  Float3(call("mix", ShaderType.Float3, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float3, b: Float3, t: Float): Float3 =
  Float3(call("mix", ShaderType.Float3, a.e, b.e, lit(t)))

/** The angle of the point ([x], [y]) in radians, from -PI to PI. */
@ExperimentalMirage
public fun atan(y: Float3, x: Float3): Float3 = Float3(call("atan", ShaderType.Float3, y.e, x.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float3, exponent: Float3): Float3 =
  Float3(call("pow", ShaderType.Float3, base.e, exponent.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float3, exponent: Float1): Float3 =
  Float3(call("pow", ShaderType.Float3, base.e, call("float3", ShaderType.Float3, exponent.e)))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float3, exponent: Float): Float3 =
  Float3(call("pow", ShaderType.Float3, base.e, call("float3", ShaderType.Float3, lit(exponent))))

/** The length of [v]. */
@ExperimentalMirage
public fun length(v: Float3): Float1 = Float1(call("length", ShaderType.Float1, v.e))

/** The length of `a - b`. */
@ExperimentalMirage
public fun distance(a: Float3, b: Float3): Float1 =
  Float1(call("distance", ShaderType.Float1, a.e, b.e))

/** The dot product of [a] and [b]. */
@ExperimentalMirage
public fun dot(a: Float3, b: Float3): Float1 = Float1(call("dot", ShaderType.Float1, a.e, b.e))

/** [v] scaled to length 1. Undefined for a zero vector. */
@ExperimentalMirage
public fun normalize(v: Float3): Float3 = Float3(call("normalize", ShaderType.Float3, v.e))

/** [incident] mirrored at the surface whose unit [normal] is given. */
@ExperimentalMirage
public fun reflect(incident: Float3, normal: Float3): Float3 =
  Float3(call("reflect", ShaderType.Float3, incident.e, normal.e))

/**
 * [incident] bent at a surface; [eta] is the ratio of the refractive indices. Both vectors have
 * length 1.
 */
@ExperimentalMirage
public fun refract(incident: Float3, normal: Float3, eta: Float1): Float3 =
  Float3(call("refract", ShaderType.Float3, incident.e, normal.e, eta.e))

/**
 * [incident] bent at a surface; [eta] is the ratio of the refractive indices. Both vectors have
 * length 1.
 */
@ExperimentalMirage
public fun refract(incident: Float3, normal: Float3, eta: Float): Float3 =
  Float3(call("refract", ShaderType.Float3, incident.e, normal.e, lit(eta)))

/** The cross product of [a] and [b]. */
@ExperimentalMirage
public fun cross(a: Float3, b: Float3): Float3 = Float3(call("cross", ShaderType.Float3, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float4, b: Float4): Float4 = Float4(call("min", ShaderType.Float4, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float4, b: Float1): Float4 = Float4(call("min", ShaderType.Float4, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float4, b: Float): Float4 = Float4(call("min", ShaderType.Float4, a.e, lit(b)))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float4, b: Float4): Float4 = Float4(call("max", ShaderType.Float4, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float4, b: Float1): Float4 = Float4(call("max", ShaderType.Float4, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float4, b: Float): Float4 = Float4(call("max", ShaderType.Float4, a.e, lit(b)))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float4, b: Float4): Float4 = Float4(call("mod", ShaderType.Float4, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float4, b: Float1): Float4 = Float4(call("mod", ShaderType.Float4, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float4, b: Float): Float4 = Float4(call("mod", ShaderType.Float4, a.e, lit(b)))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float4, x: Float4): Float4 =
  Float4(call("step", ShaderType.Float4, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float1, x: Float4): Float4 =
  Float4(call("step", ShaderType.Float4, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float, x: Float4): Float4 =
  Float4(call("step", ShaderType.Float4, lit(edge), x.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float4, lo: Float4, hi: Float4): Float4 =
  Float4(call("clamp", ShaderType.Float4, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float4, lo: Float1, hi: Float1): Float4 =
  Float4(call("clamp", ShaderType.Float4, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float4, lo: Float1, hi: Float): Float4 =
  Float4(call("clamp", ShaderType.Float4, v.e, lo.e, lit(hi)))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float4, lo: Float, hi: Float1): Float4 =
  Float4(call("clamp", ShaderType.Float4, v.e, lit(lo), hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float4, lo: Float, hi: Float): Float4 =
  Float4(call("clamp", ShaderType.Float4, v.e, lit(lo), lit(hi)))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float4, hi: Float4, x: Float4): Float4 =
  Float4(call("smoothstep", ShaderType.Float4, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float1, x: Float4): Float4 =
  Float4(call("smoothstep", ShaderType.Float4, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float, x: Float4): Float4 =
  Float4(call("smoothstep", ShaderType.Float4, lo.e, lit(hi), x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float1, x: Float4): Float4 =
  Float4(call("smoothstep", ShaderType.Float4, lit(lo), hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float, x: Float4): Float4 =
  Float4(call("smoothstep", ShaderType.Float4, lit(lo), lit(hi), x.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float4, b: Float4, t: Float4): Float4 =
  Float4(call("mix", ShaderType.Float4, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float4, b: Float4, t: Float1): Float4 =
  Float4(call("mix", ShaderType.Float4, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float4, b: Float4, t: Float): Float4 =
  Float4(call("mix", ShaderType.Float4, a.e, b.e, lit(t)))

/** The angle of the point ([x], [y]) in radians, from -PI to PI. */
@ExperimentalMirage
public fun atan(y: Float4, x: Float4): Float4 = Float4(call("atan", ShaderType.Float4, y.e, x.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float4, exponent: Float4): Float4 =
  Float4(call("pow", ShaderType.Float4, base.e, exponent.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float4, exponent: Float1): Float4 =
  Float4(call("pow", ShaderType.Float4, base.e, call("float4", ShaderType.Float4, exponent.e)))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float4, exponent: Float): Float4 =
  Float4(call("pow", ShaderType.Float4, base.e, call("float4", ShaderType.Float4, lit(exponent))))

/** The length of [v]. */
@ExperimentalMirage
public fun length(v: Float4): Float1 = Float1(call("length", ShaderType.Float1, v.e))

/** The length of `a - b`. */
@ExperimentalMirage
public fun distance(a: Float4, b: Float4): Float1 =
  Float1(call("distance", ShaderType.Float1, a.e, b.e))

/** The dot product of [a] and [b]. */
@ExperimentalMirage
public fun dot(a: Float4, b: Float4): Float1 = Float1(call("dot", ShaderType.Float1, a.e, b.e))

/** [v] scaled to length 1. Undefined for a zero vector. */
@ExperimentalMirage
public fun normalize(v: Float4): Float4 = Float4(call("normalize", ShaderType.Float4, v.e))

/** [incident] mirrored at the surface whose unit [normal] is given. */
@ExperimentalMirage
public fun reflect(incident: Float4, normal: Float4): Float4 =
  Float4(call("reflect", ShaderType.Float4, incident.e, normal.e))

/**
 * [incident] bent at a surface; [eta] is the ratio of the refractive indices. Both vectors have
 * length 1.
 */
@ExperimentalMirage
public fun refract(incident: Float4, normal: Float4, eta: Float1): Float4 =
  Float4(call("refract", ShaderType.Float4, incident.e, normal.e, eta.e))

/**
 * [incident] bent at a surface; [eta] is the ratio of the refractive indices. Both vectors have
 * length 1.
 */
@ExperimentalMirage
public fun refract(incident: Float4, normal: Float4, eta: Float): Float4 =
  Float4(call("refract", ShaderType.Float4, incident.e, normal.e, lit(eta)))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Half1, b: Half1): Half1 = Half1(call("min", ShaderType.Half1, a.e, b.e))

/**
 * The smaller of [a] and [b]. The result is a half. Use `float1(value)` on the half value to
 * compute a position or a time.
 */
@ExperimentalMirage
public fun min(a: Half1, b: Float1): Half1 = Half1(call("min", ShaderType.Half1, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Half1, b: Float): Half1 = Half1(call("min", ShaderType.Half1, a.e, lit(b)))

/**
 * The smaller of [a] and [b]. The result is a half. Use `float1(value)` on the half value to
 * compute a position or a time.
 */
@ExperimentalMirage
public fun min(a: Float1, b: Half1): Half1 = Half1(call("min", ShaderType.Half1, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Float, b: Half1): Half1 = Half1(call("min", ShaderType.Half1, lit(a), b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Half1, b: Half1): Half1 = Half1(call("max", ShaderType.Half1, a.e, b.e))

/**
 * The larger of [a] and [b]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun max(a: Half1, b: Float1): Half1 = Half1(call("max", ShaderType.Half1, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Half1, b: Float): Half1 = Half1(call("max", ShaderType.Half1, a.e, lit(b)))

/**
 * The larger of [a] and [b]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun max(a: Float1, b: Half1): Half1 = Half1(call("max", ShaderType.Half1, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Float, b: Half1): Half1 = Half1(call("max", ShaderType.Half1, lit(a), b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Half1, b: Half1): Half1 = Half1(call("mod", ShaderType.Half1, a.e, b.e))

/**
 * `a - b * floor(a / b)`, which has the sign of [b]. The result is a half. Use `float1(value)` on
 * the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun mod(a: Half1, b: Float1): Half1 = Half1(call("mod", ShaderType.Half1, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Half1, b: Float): Half1 = Half1(call("mod", ShaderType.Half1, a.e, lit(b)))

/**
 * `a - b * floor(a / b)`, which has the sign of [b]. The result is a half. Use `float1(value)` on
 * the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun mod(a: Float1, b: Half1): Half1 = Half1(call("mod", ShaderType.Half1, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Float, b: Half1): Half1 = Half1(call("mod", ShaderType.Half1, lit(a), b.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Half1, x: Half1): Half1 = Half1(call("step", ShaderType.Half1, edge.e, x.e))

/**
 * `0` where [x] is less than [edge], else `1`. The result is a half. Use `float1(value)` on the
 * half value to compute a position or a time.
 */
@ExperimentalMirage
public fun step(edge: Half1, x: Float1): Half1 = Half1(call("step", ShaderType.Half1, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Half1, x: Float): Half1 =
  Half1(call("step", ShaderType.Half1, edge.e, lit(x)))

/**
 * `0` where [x] is less than [edge], else `1`. The result is a half. Use `float1(value)` on the
 * half value to compute a position or a time.
 */
@ExperimentalMirage
public fun step(edge: Float1, x: Half1): Half1 = Half1(call("step", ShaderType.Half1, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float, x: Half1): Half1 =
  Half1(call("step", ShaderType.Half1, lit(edge), x.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half1, lo: Half1, hi: Half1): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lo.e, hi.e))

/**
 * [v] limited to [lo]..[hi]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun clamp(v: Half1, lo: Half1, hi: Float1): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half1, lo: Half1, hi: Float): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lo.e, lit(hi)))

/**
 * [v] limited to [lo]..[hi]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun clamp(v: Half1, lo: Float1, hi: Half1): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lo.e, hi.e))

/**
 * [v] limited to [lo]..[hi]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun clamp(v: Half1, lo: Float1, hi: Float1): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lo.e, hi.e))

/**
 * [v] limited to [lo]..[hi]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun clamp(v: Half1, lo: Float1, hi: Float): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lo.e, lit(hi)))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half1, lo: Float, hi: Half1): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lit(lo), hi.e))

/**
 * [v] limited to [lo]..[hi]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun clamp(v: Half1, lo: Float, hi: Float1): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lit(lo), hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half1, lo: Float, hi: Float): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lit(lo), lit(hi)))

/**
 * [v] limited to [lo]..[hi]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun clamp(v: Float1, lo: Half1, hi: Half1): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lo.e, hi.e))

/**
 * [v] limited to [lo]..[hi]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun clamp(v: Float1, lo: Half1, hi: Float1): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lo.e, hi.e))

/**
 * [v] limited to [lo]..[hi]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun clamp(v: Float1, lo: Half1, hi: Float): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lo.e, lit(hi)))

/**
 * [v] limited to [lo]..[hi]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun clamp(v: Float1, lo: Float1, hi: Half1): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lo.e, hi.e))

/**
 * [v] limited to [lo]..[hi]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun clamp(v: Float1, lo: Float, hi: Half1): Half1 =
  Half1(call("clamp", ShaderType.Half1, v.e, lit(lo), hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float, lo: Half1, hi: Half1): Half1 =
  Half1(call("clamp", ShaderType.Half1, lit(v), lo.e, hi.e))

/**
 * [v] limited to [lo]..[hi]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun clamp(v: Float, lo: Half1, hi: Float1): Half1 =
  Half1(call("clamp", ShaderType.Half1, lit(v), lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float, lo: Half1, hi: Float): Half1 =
  Half1(call("clamp", ShaderType.Half1, lit(v), lo.e, lit(hi)))

/**
 * [v] limited to [lo]..[hi]. The result is a half. Use `float1(value)` on the half value to compute
 * a position or a time.
 */
@ExperimentalMirage
public fun clamp(v: Float, lo: Float1, hi: Half1): Half1 =
  Half1(call("clamp", ShaderType.Half1, lit(v), lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Float, lo: Float, hi: Half1): Half1 =
  Half1(call("clamp", ShaderType.Half1, lit(v), lit(lo), hi.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Half1, x: Half1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, hi.e, x.e))

/**
 * `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. The
 * result is a half. Use `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Half1, x: Float1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Half1, x: Float): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, hi.e, lit(x)))

/**
 * `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. The
 * result is a half. Use `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Float1, x: Half1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, hi.e, x.e))

/**
 * `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. The
 * result is a half. Use `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Float1, x: Float1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, hi.e, x.e))

/**
 * `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. The
 * result is a half. Use `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Float1, x: Float): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, hi.e, lit(x)))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Float, x: Half1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, lit(hi), x.e))

/**
 * `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. The
 * result is a half. Use `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Float, x: Float1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, lit(hi), x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Float, x: Float): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, lit(hi), lit(x)))

/**
 * `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. The
 * result is a half. Use `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Half1, x: Half1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, hi.e, x.e))

/**
 * `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. The
 * result is a half. Use `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Half1, x: Float1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, hi.e, x.e))

/**
 * `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. The
 * result is a half. Use `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Half1, x: Float): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, hi.e, lit(x)))

/**
 * `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. The
 * result is a half. Use `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float1, x: Half1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, hi.e, x.e))

/**
 * `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. The
 * result is a half. Use `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float, x: Half1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lo.e, lit(hi), x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Half1, x: Half1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lit(lo), hi.e, x.e))

/**
 * `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. The
 * result is a half. Use `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Half1, x: Float1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lit(lo), hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Half1, x: Float): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lit(lo), hi.e, lit(x)))

/**
 * `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. The
 * result is a half. Use `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float1, x: Half1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lit(lo), hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float, x: Half1): Half1 =
  Half1(call("smoothstep", ShaderType.Half1, lit(lo), lit(hi), x.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Half1, b: Half1, t: Half1): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, b.e, t.e))

/**
 * `a * (1 - t) + b * t`. The result is a half. Use `float1(value)` on the half value to compute a
 * position or a time.
 */
@ExperimentalMirage
public fun mix(a: Half1, b: Half1, t: Float1): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Half1, b: Half1, t: Float): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, b.e, lit(t)))

/**
 * `a * (1 - t) + b * t`. The result is a half. Use `float1(value)` on the half value to compute a
 * position or a time.
 */
@ExperimentalMirage
public fun mix(a: Half1, b: Float1, t: Half1): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, b.e, t.e))

/**
 * `a * (1 - t) + b * t`. The result is a half. Use `float1(value)` on the half value to compute a
 * position or a time.
 */
@ExperimentalMirage
public fun mix(a: Half1, b: Float1, t: Float1): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, b.e, t.e))

/**
 * `a * (1 - t) + b * t`. The result is a half. Use `float1(value)` on the half value to compute a
 * position or a time.
 */
@ExperimentalMirage
public fun mix(a: Half1, b: Float1, t: Float): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, b.e, lit(t)))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Half1, b: Float, t: Half1): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, lit(b), t.e))

/**
 * `a * (1 - t) + b * t`. The result is a half. Use `float1(value)` on the half value to compute a
 * position or a time.
 */
@ExperimentalMirage
public fun mix(a: Half1, b: Float, t: Float1): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, lit(b), t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Half1, b: Float, t: Float): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, lit(b), lit(t)))

/**
 * `a * (1 - t) + b * t`. The result is a half. Use `float1(value)` on the half value to compute a
 * position or a time.
 */
@ExperimentalMirage
public fun mix(a: Float1, b: Half1, t: Half1): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, b.e, t.e))

/**
 * `a * (1 - t) + b * t`. The result is a half. Use `float1(value)` on the half value to compute a
 * position or a time.
 */
@ExperimentalMirage
public fun mix(a: Float1, b: Half1, t: Float1): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, b.e, t.e))

/**
 * `a * (1 - t) + b * t`. The result is a half. Use `float1(value)` on the half value to compute a
 * position or a time.
 */
@ExperimentalMirage
public fun mix(a: Float1, b: Half1, t: Float): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, b.e, lit(t)))

/**
 * `a * (1 - t) + b * t`. The result is a half. Use `float1(value)` on the half value to compute a
 * position or a time.
 */
@ExperimentalMirage
public fun mix(a: Float1, b: Float1, t: Half1): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, b.e, t.e))

/**
 * `a * (1 - t) + b * t`. The result is a half. Use `float1(value)` on the half value to compute a
 * position or a time.
 */
@ExperimentalMirage
public fun mix(a: Float1, b: Float, t: Half1): Half1 =
  Half1(call("mix", ShaderType.Half1, a.e, lit(b), t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float, b: Half1, t: Half1): Half1 =
  Half1(call("mix", ShaderType.Half1, lit(a), b.e, t.e))

/**
 * `a * (1 - t) + b * t`. The result is a half. Use `float1(value)` on the half value to compute a
 * position or a time.
 */
@ExperimentalMirage
public fun mix(a: Float, b: Half1, t: Float1): Half1 =
  Half1(call("mix", ShaderType.Half1, lit(a), b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float, b: Half1, t: Float): Half1 =
  Half1(call("mix", ShaderType.Half1, lit(a), b.e, lit(t)))

/**
 * `a * (1 - t) + b * t`. The result is a half. Use `float1(value)` on the half value to compute a
 * position or a time.
 */
@ExperimentalMirage
public fun mix(a: Float, b: Float1, t: Half1): Half1 =
  Half1(call("mix", ShaderType.Half1, lit(a), b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Float, b: Float, t: Half1): Half1 =
  Half1(call("mix", ShaderType.Half1, lit(a), lit(b), t.e))

/** The angle of the point ([x], [y]) in radians, from -PI to PI. */
@ExperimentalMirage
public fun atan(y: Half1, x: Half1): Half1 = Half1(call("atan", ShaderType.Half1, y.e, x.e))

/**
 * The angle of the point ([x], [y]) in radians, from -PI to PI. The result is a half. Use
 * `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun atan(y: Half1, x: Float1): Half1 = Half1(call("atan", ShaderType.Half1, y.e, x.e))

/** The angle of the point ([x], [y]) in radians, from -PI to PI. */
@ExperimentalMirage
public fun atan(y: Half1, x: Float): Half1 = Half1(call("atan", ShaderType.Half1, y.e, lit(x)))

/**
 * The angle of the point ([x], [y]) in radians, from -PI to PI. The result is a half. Use
 * `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun atan(y: Float1, x: Half1): Half1 = Half1(call("atan", ShaderType.Half1, y.e, x.e))

/** The angle of the point ([x], [y]) in radians, from -PI to PI. */
@ExperimentalMirage
public fun atan(y: Float, x: Half1): Half1 = Half1(call("atan", ShaderType.Half1, lit(y), x.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Half1, exponent: Half1): Half1 =
  Half1(call("pow", ShaderType.Half1, base.e, exponent.e))

/**
 * [base] raised to [exponent]. Undefined for a negative [base]. The result is a half. Use
 * `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun pow(base: Half1, exponent: Float1): Half1 =
  Half1(call("pow", ShaderType.Half1, base.e, exponent.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Half1, exponent: Float): Half1 =
  Half1(call("pow", ShaderType.Half1, base.e, lit(exponent)))

/**
 * [base] raised to [exponent]. Undefined for a negative [base]. The result is a half. Use
 * `float1(value)` on the half value to compute a position or a time.
 */
@ExperimentalMirage
public fun pow(base: Float1, exponent: Half1): Half1 =
  Half1(call("pow", ShaderType.Half1, base.e, exponent.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Float, exponent: Half1): Half1 =
  Half1(call("pow", ShaderType.Half1, lit(base), exponent.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Half3, b: Half3): Half3 = Half3(call("min", ShaderType.Half3, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Half3, b: Half1): Half3 = Half3(call("min", ShaderType.Half3, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Half3, b: Float1): Half3 = Half3(call("min", ShaderType.Half3, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Half3, b: Float): Half3 = Half3(call("min", ShaderType.Half3, a.e, lit(b)))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Half3, b: Half3): Half3 = Half3(call("max", ShaderType.Half3, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Half3, b: Half1): Half3 = Half3(call("max", ShaderType.Half3, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Half3, b: Float1): Half3 = Half3(call("max", ShaderType.Half3, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Half3, b: Float): Half3 = Half3(call("max", ShaderType.Half3, a.e, lit(b)))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Half3, b: Half3): Half3 = Half3(call("mod", ShaderType.Half3, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Half3, b: Half1): Half3 = Half3(call("mod", ShaderType.Half3, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Half3, b: Float1): Half3 = Half3(call("mod", ShaderType.Half3, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Half3, b: Float): Half3 = Half3(call("mod", ShaderType.Half3, a.e, lit(b)))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Half3, x: Half3): Half3 = Half3(call("step", ShaderType.Half3, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Half1, x: Half3): Half3 = Half3(call("step", ShaderType.Half3, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float1, x: Half3): Half3 = Half3(call("step", ShaderType.Half3, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float, x: Half3): Half3 =
  Half3(call("step", ShaderType.Half3, lit(edge), x.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half3, lo: Half3, hi: Half3): Half3 =
  Half3(call("clamp", ShaderType.Half3, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half3, lo: Half1, hi: Half1): Half3 =
  Half3(call("clamp", ShaderType.Half3, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half3, lo: Half1, hi: Float1): Half3 =
  Half3(call("clamp", ShaderType.Half3, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half3, lo: Half1, hi: Float): Half3 =
  Half3(call("clamp", ShaderType.Half3, v.e, lo.e, lit(hi)))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half3, lo: Float1, hi: Half1): Half3 =
  Half3(call("clamp", ShaderType.Half3, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half3, lo: Float1, hi: Float1): Half3 =
  Half3(call("clamp", ShaderType.Half3, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half3, lo: Float1, hi: Float): Half3 =
  Half3(call("clamp", ShaderType.Half3, v.e, lo.e, lit(hi)))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half3, lo: Float, hi: Half1): Half3 =
  Half3(call("clamp", ShaderType.Half3, v.e, lit(lo), hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half3, lo: Float, hi: Float1): Half3 =
  Half3(call("clamp", ShaderType.Half3, v.e, lit(lo), hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half3, lo: Float, hi: Float): Half3 =
  Half3(call("clamp", ShaderType.Half3, v.e, lit(lo), lit(hi)))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Half3, hi: Half3, x: Half3): Half3 =
  Half3(call("smoothstep", ShaderType.Half3, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Half1, x: Half3): Half3 =
  Half3(call("smoothstep", ShaderType.Half3, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Float1, x: Half3): Half3 =
  Half3(call("smoothstep", ShaderType.Half3, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Float, x: Half3): Half3 =
  Half3(call("smoothstep", ShaderType.Half3, lo.e, lit(hi), x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Half1, x: Half3): Half3 =
  Half3(call("smoothstep", ShaderType.Half3, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float1, x: Half3): Half3 =
  Half3(call("smoothstep", ShaderType.Half3, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float, x: Half3): Half3 =
  Half3(call("smoothstep", ShaderType.Half3, lo.e, lit(hi), x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Half1, x: Half3): Half3 =
  Half3(call("smoothstep", ShaderType.Half3, lit(lo), hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float1, x: Half3): Half3 =
  Half3(call("smoothstep", ShaderType.Half3, lit(lo), hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float, x: Half3): Half3 =
  Half3(call("smoothstep", ShaderType.Half3, lit(lo), lit(hi), x.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Half3, b: Half3, t: Half3): Half3 =
  Half3(call("mix", ShaderType.Half3, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Half3, b: Half3, t: Half1): Half3 =
  Half3(call("mix", ShaderType.Half3, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Half3, b: Half3, t: Float1): Half3 =
  Half3(call("mix", ShaderType.Half3, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Half3, b: Half3, t: Float): Half3 =
  Half3(call("mix", ShaderType.Half3, a.e, b.e, lit(t)))

/** The angle of the point ([x], [y]) in radians, from -PI to PI. */
@ExperimentalMirage
public fun atan(y: Half3, x: Half3): Half3 = Half3(call("atan", ShaderType.Half3, y.e, x.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Half3, exponent: Half3): Half3 =
  Half3(call("pow", ShaderType.Half3, base.e, exponent.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Half3, exponent: Half1): Half3 =
  Half3(call("pow", ShaderType.Half3, base.e, call("half3", ShaderType.Half3, exponent.e)))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Half3, exponent: Float1): Half3 =
  Half3(call("pow", ShaderType.Half3, base.e, call("half3", ShaderType.Half3, exponent.e)))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Half3, exponent: Float): Half3 =
  Half3(call("pow", ShaderType.Half3, base.e, call("half3", ShaderType.Half3, lit(exponent))))

/** The length of [v]. */
@ExperimentalMirage
public fun length(v: Half3): Half1 = Half1(call("length", ShaderType.Half1, v.e))

/** The length of `a - b`. */
@ExperimentalMirage
public fun distance(a: Half3, b: Half3): Half1 = Half1(call("distance", ShaderType.Half1, a.e, b.e))

/** The dot product of [a] and [b]. */
@ExperimentalMirage
public fun dot(a: Half3, b: Half3): Half1 = Half1(call("dot", ShaderType.Half1, a.e, b.e))

/** [v] scaled to length 1. Undefined for a zero vector. */
@ExperimentalMirage
public fun normalize(v: Half3): Half3 = Half3(call("normalize", ShaderType.Half3, v.e))

/** [incident] mirrored at the surface whose unit [normal] is given. */
@ExperimentalMirage
public fun reflect(incident: Half3, normal: Half3): Half3 =
  Half3(call("reflect", ShaderType.Half3, incident.e, normal.e))

/**
 * [incident] bent at a surface; [eta] is the ratio of the refractive indices. Both vectors have
 * length 1.
 */
@ExperimentalMirage
public fun refract(incident: Half3, normal: Half3, eta: Half1): Half3 =
  Half3(call("refract", ShaderType.Half3, incident.e, normal.e, eta.e))

/**
 * [incident] bent at a surface; [eta] is the ratio of the refractive indices. Both vectors have
 * length 1.
 */
@ExperimentalMirage
public fun refract(incident: Half3, normal: Half3, eta: Float1): Half3 =
  Half3(call("refract", ShaderType.Half3, incident.e, normal.e, eta.e))

/**
 * [incident] bent at a surface; [eta] is the ratio of the refractive indices. Both vectors have
 * length 1.
 */
@ExperimentalMirage
public fun refract(incident: Half3, normal: Half3, eta: Float): Half3 =
  Half3(call("refract", ShaderType.Half3, incident.e, normal.e, lit(eta)))

/** The cross product of [a] and [b]. */
@ExperimentalMirage
public fun cross(a: Half3, b: Half3): Half3 = Half3(call("cross", ShaderType.Half3, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Half4, b: Half4): Half4 = Half4(call("min", ShaderType.Half4, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Half4, b: Half1): Half4 = Half4(call("min", ShaderType.Half4, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Half4, b: Float1): Half4 = Half4(call("min", ShaderType.Half4, a.e, b.e))

/** The smaller of [a] and [b]. */
@ExperimentalMirage
public fun min(a: Half4, b: Float): Half4 = Half4(call("min", ShaderType.Half4, a.e, lit(b)))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Half4, b: Half4): Half4 = Half4(call("max", ShaderType.Half4, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Half4, b: Half1): Half4 = Half4(call("max", ShaderType.Half4, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Half4, b: Float1): Half4 = Half4(call("max", ShaderType.Half4, a.e, b.e))

/** The larger of [a] and [b]. */
@ExperimentalMirage
public fun max(a: Half4, b: Float): Half4 = Half4(call("max", ShaderType.Half4, a.e, lit(b)))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Half4, b: Half4): Half4 = Half4(call("mod", ShaderType.Half4, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Half4, b: Half1): Half4 = Half4(call("mod", ShaderType.Half4, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Half4, b: Float1): Half4 = Half4(call("mod", ShaderType.Half4, a.e, b.e))

/** `a - b * floor(a / b)`, which has the sign of [b]. */
@ExperimentalMirage
public fun mod(a: Half4, b: Float): Half4 = Half4(call("mod", ShaderType.Half4, a.e, lit(b)))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Half4, x: Half4): Half4 = Half4(call("step", ShaderType.Half4, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Half1, x: Half4): Half4 = Half4(call("step", ShaderType.Half4, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float1, x: Half4): Half4 = Half4(call("step", ShaderType.Half4, edge.e, x.e))

/** `0` where [x] is less than [edge], else `1`. */
@ExperimentalMirage
public fun step(edge: Float, x: Half4): Half4 =
  Half4(call("step", ShaderType.Half4, lit(edge), x.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half4, lo: Half4, hi: Half4): Half4 =
  Half4(call("clamp", ShaderType.Half4, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half4, lo: Half1, hi: Half1): Half4 =
  Half4(call("clamp", ShaderType.Half4, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half4, lo: Half1, hi: Float1): Half4 =
  Half4(call("clamp", ShaderType.Half4, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half4, lo: Half1, hi: Float): Half4 =
  Half4(call("clamp", ShaderType.Half4, v.e, lo.e, lit(hi)))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half4, lo: Float1, hi: Half1): Half4 =
  Half4(call("clamp", ShaderType.Half4, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half4, lo: Float1, hi: Float1): Half4 =
  Half4(call("clamp", ShaderType.Half4, v.e, lo.e, hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half4, lo: Float1, hi: Float): Half4 =
  Half4(call("clamp", ShaderType.Half4, v.e, lo.e, lit(hi)))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half4, lo: Float, hi: Half1): Half4 =
  Half4(call("clamp", ShaderType.Half4, v.e, lit(lo), hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half4, lo: Float, hi: Float1): Half4 =
  Half4(call("clamp", ShaderType.Half4, v.e, lit(lo), hi.e))

/** [v] limited to [lo]..[hi]. */
@ExperimentalMirage
public fun clamp(v: Half4, lo: Float, hi: Float): Half4 =
  Half4(call("clamp", ShaderType.Half4, v.e, lit(lo), lit(hi)))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Half4, hi: Half4, x: Half4): Half4 =
  Half4(call("smoothstep", ShaderType.Half4, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Half1, x: Half4): Half4 =
  Half4(call("smoothstep", ShaderType.Half4, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Float1, x: Half4): Half4 =
  Half4(call("smoothstep", ShaderType.Half4, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Half1, hi: Float, x: Half4): Half4 =
  Half4(call("smoothstep", ShaderType.Half4, lo.e, lit(hi), x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Half1, x: Half4): Half4 =
  Half4(call("smoothstep", ShaderType.Half4, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float1, x: Half4): Half4 =
  Half4(call("smoothstep", ShaderType.Half4, lo.e, hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float1, hi: Float, x: Half4): Half4 =
  Half4(call("smoothstep", ShaderType.Half4, lo.e, lit(hi), x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Half1, x: Half4): Half4 =
  Half4(call("smoothstep", ShaderType.Half4, lit(lo), hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float1, x: Half4): Half4 =
  Half4(call("smoothstep", ShaderType.Half4, lit(lo), hi.e, x.e))

/** `0` up to [lo], `1` from [hi], and a smooth curve between. [lo] must be less than [hi]. */
@ExperimentalMirage
public fun smoothstep(lo: Float, hi: Float, x: Half4): Half4 =
  Half4(call("smoothstep", ShaderType.Half4, lit(lo), lit(hi), x.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Half4, b: Half4, t: Half4): Half4 =
  Half4(call("mix", ShaderType.Half4, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Half4, b: Half4, t: Half1): Half4 =
  Half4(call("mix", ShaderType.Half4, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Half4, b: Half4, t: Float1): Half4 =
  Half4(call("mix", ShaderType.Half4, a.e, b.e, t.e))

/** `a * (1 - t) + b * t`. */
@ExperimentalMirage
public fun mix(a: Half4, b: Half4, t: Float): Half4 =
  Half4(call("mix", ShaderType.Half4, a.e, b.e, lit(t)))

/** The angle of the point ([x], [y]) in radians, from -PI to PI. */
@ExperimentalMirage
public fun atan(y: Half4, x: Half4): Half4 = Half4(call("atan", ShaderType.Half4, y.e, x.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Half4, exponent: Half4): Half4 =
  Half4(call("pow", ShaderType.Half4, base.e, exponent.e))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Half4, exponent: Half1): Half4 =
  Half4(call("pow", ShaderType.Half4, base.e, call("half4", ShaderType.Half4, exponent.e)))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Half4, exponent: Float1): Half4 =
  Half4(call("pow", ShaderType.Half4, base.e, call("half4", ShaderType.Half4, exponent.e)))

/** [base] raised to [exponent]. Undefined for a negative [base]. */
@ExperimentalMirage
public fun pow(base: Half4, exponent: Float): Half4 =
  Half4(call("pow", ShaderType.Half4, base.e, call("half4", ShaderType.Half4, lit(exponent))))

/** The length of [v]. */
@ExperimentalMirage
public fun length(v: Half4): Half1 = Half1(call("length", ShaderType.Half1, v.e))

/** The length of `a - b`. */
@ExperimentalMirage
public fun distance(a: Half4, b: Half4): Half1 = Half1(call("distance", ShaderType.Half1, a.e, b.e))

/** The dot product of [a] and [b]. */
@ExperimentalMirage
public fun dot(a: Half4, b: Half4): Half1 = Half1(call("dot", ShaderType.Half1, a.e, b.e))

/** [v] scaled to length 1. Undefined for a zero vector. */
@ExperimentalMirage
public fun normalize(v: Half4): Half4 = Half4(call("normalize", ShaderType.Half4, v.e))

/** [incident] mirrored at the surface whose unit [normal] is given. */
@ExperimentalMirage
public fun reflect(incident: Half4, normal: Half4): Half4 =
  Half4(call("reflect", ShaderType.Half4, incident.e, normal.e))

/**
 * [incident] bent at a surface; [eta] is the ratio of the refractive indices. Both vectors have
 * length 1.
 */
@ExperimentalMirage
public fun refract(incident: Half4, normal: Half4, eta: Half1): Half4 =
  Half4(call("refract", ShaderType.Half4, incident.e, normal.e, eta.e))

/**
 * [incident] bent at a surface; [eta] is the ratio of the refractive indices. Both vectors have
 * length 1.
 */
@ExperimentalMirage
public fun refract(incident: Half4, normal: Half4, eta: Float1): Half4 =
  Half4(call("refract", ShaderType.Half4, incident.e, normal.e, eta.e))

/**
 * [incident] bent at a surface; [eta] is the ratio of the refractive indices. Both vectors have
 * length 1.
 */
@ExperimentalMirage
public fun refract(incident: Half4, normal: Half4, eta: Float): Half4 =
  Half4(call("refract", ShaderType.Half4, incident.e, normal.e, lit(eta)))

private fun lit(value: Float): Expression = Literal(value)

private fun call(name: String, type: ShaderType, vararg args: Expression): Expression =
  Call(name, args.toList(), type)
