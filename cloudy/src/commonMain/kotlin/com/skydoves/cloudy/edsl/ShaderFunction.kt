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
import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadOnlyProperty

/**
 * Names a value type of the shader, such as `Float2`, where a type is needed as an argument:
 * `shaderFunction(Float2, Float1) { p -> ... }`. The companion objects of the value types are the only
 * instances.
 */
@ExperimentalMirage
public abstract class ShaderValueType<T> internal constructor(
  internal val shaderType: ShaderType,
  internal val wrap: (Expression) -> T,
  internal val unwrap: (T) -> Expression,
)

/**
 * Captures the property name of `val <name> by shaderFunction(...) { ... }` and, on first call, traces
 * the body into a user-defined [HelperFunction] named after the property (deduped by [defineHelper]).
 * Subsequent calls just emit another [Call] to the already-declared helper, so a Kotlin variable that the body
 * reads keeps the value it had at the first call in the shader. Pass a value that changes between calls as a parameter.
 *
 * The captured name is guarded against [MirageReservedNames] at declaration time — a
 * `val mix by shaderFunction` would shadow a builtin and silently miscompile, so it fails loudly with
 * [MirageDiagnosticCode.RESERVED_IDENTIFIER] instead. A name already taken by a uniform or by a helper
 * with a different body fails with the same code, and a helper that calls itself (directly or through
 * another helper) with [MirageDiagnosticCode.FUNCTION_CYCLE]. The declared return type ([returnType]) is
 * cross-checked against the type the traced body actually produced; a mismatch (which Kotlin's generics
 * usually reject at compile time, but this catches when a body's value type is widened) raises
 * [MirageDiagnosticCode.FUNCTION_RETURN_TYPE_MISMATCH].
 */
@ExperimentalMirage
public fun <A, R> shaderFunction(
  param: ShaderValueType<A>,
  returns: ShaderValueType<R>,
  body: (A) -> R,
): PropertyDelegateProvider<
  Any?,
  ReadOnlyProperty<
    Any?,
    (
      A,
    ) -> R,
    >,
  > =
  PropertyDelegateProvider { _, property ->
    val name = reservedGuard(property.name)
    val declaration = Any()
    callable { a ->
      val node = defineHelper(
        name = name,
        declaration = declaration,
        params = listOf("p0" to param.shaderType),
        returnType = returns.shaderType,
        args = listOf(param.unwrap(a)),
      ) {
        val result = body(param.wrap(functionArgument("p0", param.shaderType)))
        checkReturnType(name, returns.shaderType, returns.unwrap(result))
      }
      returns.wrap(node)
    }
  }

@ExperimentalMirage
public fun <A, B, R> shaderFunction(
  param0: ShaderValueType<A>,
  param1: ShaderValueType<B>,
  returns: ShaderValueType<R>,
  body: (A, B) -> R,
): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, (A, B) -> R>> =
  PropertyDelegateProvider { _, property ->
    val name = reservedGuard(property.name)
    val declaration = Any()
    callable { a, b ->
      val node = defineHelper(
        name = name,
        declaration = declaration,
        params = listOf("p0" to param0.shaderType, "p1" to param1.shaderType),
        returnType = returns.shaderType,
        args = listOf(param0.unwrap(a), param1.unwrap(b)),
      ) {
        val result = body(
          param0.wrap(functionArgument("p0", param0.shaderType)),
          param1.wrap(functionArgument("p1", param1.shaderType)),
        )
        checkReturnType(name, returns.shaderType, returns.unwrap(result))
      }
      returns.wrap(node)
    }
  }

@ExperimentalMirage
public fun <A, B, C, R> shaderFunction(
  param0: ShaderValueType<A>,
  param1: ShaderValueType<B>,
  param2: ShaderValueType<C>,
  returns: ShaderValueType<R>,
  body: (A, B, C) -> R,
): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, (A, B, C) -> R>> =
  PropertyDelegateProvider { _, property ->
    val name = reservedGuard(property.name)
    val declaration = Any()
    callable { a, b, c ->
      val node = defineHelper(
        name = name,
        declaration = declaration,
        params = listOf(
          "p0" to param0.shaderType,
          "p1" to param1.shaderType,
          "p2" to param2.shaderType,
        ),
        returnType = returns.shaderType,
        args = listOf(param0.unwrap(a), param1.unwrap(b), param2.unwrap(c)),
      ) {
        val result = body(
          param0.wrap(functionArgument("p0", param0.shaderType)),
          param1.wrap(functionArgument("p1", param1.shaderType)),
          param2.wrap(functionArgument("p2", param2.shaderType)),
        )
        checkReturnType(name, returns.shaderType, returns.unwrap(result))
      }
      returns.wrap(node)
    }
  }

/** The 4-parameter arity of the 1-param [shaderFunction] overload; same tracing contract. */
@ExperimentalMirage
public fun <A, B, C, D, R> shaderFunction(
  param0: ShaderValueType<A>,
  param1: ShaderValueType<B>,
  param2: ShaderValueType<C>,
  param3: ShaderValueType<D>,
  returns: ShaderValueType<R>,
  body: (A, B, C, D) -> R,
): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, (A, B, C, D) -> R>> =
  PropertyDelegateProvider { _, property ->
    val name = reservedGuard(property.name)
    val declaration = Any()
    callable { a, b, c, d ->
      val node = defineHelper(
        name = name,
        declaration = declaration,
        params = listOf(
          "p0" to param0.shaderType,
          "p1" to param1.shaderType,
          "p2" to param2.shaderType,
          "p3" to param3.shaderType,
        ),
        returnType = returns.shaderType,
        args = listOf(param0.unwrap(a), param1.unwrap(b), param2.unwrap(c), param3.unwrap(d)),
      ) {
        val result = body(
          param0.wrap(functionArgument("p0", param0.shaderType)),
          param1.wrap(functionArgument("p1", param1.shaderType)),
          param2.wrap(functionArgument("p2", param2.shaderType)),
          param3.wrap(functionArgument("p3", param3.shaderType)),
        )
        checkReturnType(name, returns.shaderType, returns.unwrap(result))
      }
      returns.wrap(node)
    }
  }

/**
 * The 5-parameter arity of the 1-param [shaderFunction] overload; same tracing contract. The widest arity,
 * enough for a position, a time and three weights.
 */
@ExperimentalMirage
public fun <A, B, C, D, E, R> shaderFunction(
  param0: ShaderValueType<A>,
  param1: ShaderValueType<B>,
  param2: ShaderValueType<C>,
  param3: ShaderValueType<D>,
  param4: ShaderValueType<E>,
  returns: ShaderValueType<R>,
  body: (A, B, C, D, E) -> R,
): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, (A, B, C, D, E) -> R>> =
  PropertyDelegateProvider { _, property ->
    val name = reservedGuard(property.name)
    val declaration = Any()
    callable { a, b, c, d, e ->
      val node = defineHelper(
        name = name,
        declaration = declaration,
        params = listOf(
          "p0" to param0.shaderType,
          "p1" to param1.shaderType,
          "p2" to param2.shaderType,
          "p3" to param3.shaderType,
          "p4" to param4.shaderType,
        ),
        returnType = returns.shaderType,
        args = listOf(
          param0.unwrap(a),
          param1.unwrap(b),
          param2.unwrap(c),
          param3.unwrap(d),
          param4.unwrap(e),
        ),
      ) {
        val result = body(
          param0.wrap(functionArgument("p0", param0.shaderType)),
          param1.wrap(functionArgument("p1", param1.shaderType)),
          param2.wrap(functionArgument("p2", param2.shaderType)),
          param3.wrap(functionArgument("p3", param3.shaderType)),
          param4.wrap(functionArgument("p4", param4.shaderType)),
        )
        checkReturnType(name, returns.shaderType, returns.unwrap(result))
      }
      returns.wrap(node)
    }
  }

/** A property that reads as [function]. */
private fun <F> callable(function: F): ReadOnlyProperty<Any?, F> =
  ReadOnlyProperty { _, _ -> function }

/** Fails with [MirageDiagnosticCode.RESERVED_IDENTIFIER] if a shader function cannot be called [name]. */
private fun reservedGuard(name: String): String {
  if (!MirageReservedNames.isIdentifier(name)) throw notAnIdentifier("shader function", name)
  if (MirageReservedNames.isReserved(name)) {
    throw MirageShaderException(
      MirageDiagnosticCode.RESERVED_IDENTIFIER,
      "shader function name '$name' is reserved by the shader language or the emitter",
      "rename it, e.g. '${name}Fn'",
    )
  }
  return name
}

/**
 * Verifies the type the traced body produced matches the declared return type, then returns the node.
 * Kotlin's generics reject most mismatches at compile time; this defends the case where a value type is
 * widened (e.g. a body inferred as a supertype) so the emitted `float2 f(...) { return <half3>; }` never
 * ships a type error to the GPU compiler.
 */
private fun checkReturnType(name: String, declared: ShaderType, produced: Expression): Expression {
  if (produced.type != declared) {
    throw MirageShaderException(
      MirageDiagnosticCode.FUNCTION_RETURN_TYPE_MISMATCH,
      "shader function '$name' declares ${declared.name} but its body produced ${produced.type.name}",
      "make the body's final expression a ${declared.name}, or change the declared return type",
    )
  }
  return produced
}
