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
  helperProperty(
    returns,
    listOf(param),
    body = { (a) -> body(param.wrap(a)) },
  ) { call -> { a -> call(listOf(param.unwrap(a))) } }

@ExperimentalMirage
public fun <A, B, R> shaderFunction(
  param0: ShaderValueType<A>,
  param1: ShaderValueType<B>,
  returns: ShaderValueType<R>,
  body: (A, B) -> R,
): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, (A, B) -> R>> = helperProperty(
  returns,
  listOf(param0, param1),
  body = { (a, b) -> body(param0.wrap(a), param1.wrap(b)) },
) { call -> { a, b -> call(listOf(param0.unwrap(a), param1.unwrap(b))) } }

@ExperimentalMirage
public fun <A, B, C, R> shaderFunction(
  param0: ShaderValueType<A>,
  param1: ShaderValueType<B>,
  param2: ShaderValueType<C>,
  returns: ShaderValueType<R>,
  body: (A, B, C) -> R,
): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, (A, B, C) -> R>> = helperProperty(
  returns,
  listOf(param0, param1, param2),
  body = { (a, b, c) -> body(param0.wrap(a), param1.wrap(b), param2.wrap(c)) },
) { call -> { a, b, c -> call(listOf(param0.unwrap(a), param1.unwrap(b), param2.unwrap(c))) } }

@ExperimentalMirage
public fun <A, B, C, D, R> shaderFunction(
  param0: ShaderValueType<A>,
  param1: ShaderValueType<B>,
  param2: ShaderValueType<C>,
  param3: ShaderValueType<D>,
  returns: ShaderValueType<R>,
  body: (A, B, C, D) -> R,
): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, (A, B, C, D) -> R>> = helperProperty(
  returns,
  listOf(param0, param1, param2, param3),
  body = { (a, b, c, d) -> body(param0.wrap(a), param1.wrap(b), param2.wrap(c), param3.wrap(d)) },
) { call ->
  { a, b, c, d ->
    call(listOf(param0.unwrap(a), param1.unwrap(b), param2.unwrap(c), param3.unwrap(d)))
  }
}

@ExperimentalMirage
public fun <A, B, C, D, E, R> shaderFunction(
  param0: ShaderValueType<A>,
  param1: ShaderValueType<B>,
  param2: ShaderValueType<C>,
  param3: ShaderValueType<D>,
  param4: ShaderValueType<E>,
  returns: ShaderValueType<R>,
  body: (A, B, C, D, E) -> R,
): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, (A, B, C, D, E) -> R>> = helperProperty(
  returns,
  listOf(param0, param1, param2, param3, param4),
  body = { (a, b, c, d, e) ->
    body(param0.wrap(a), param1.wrap(b), param2.wrap(c), param3.wrap(d), param4.wrap(e))
  },
) { call ->
  { a, b, c, d, e ->
    call(
      listOf(
        param0.unwrap(a),
        param1.unwrap(b),
        param2.unwrap(c),
        param3.unwrap(d),
        param4.unwrap(e),
      ),
    )
  }
}

/** What the parameters of a shader function are called in the source. */
internal val HELPER_PARAMETERS: List<String> = List(5) { "p$it" }

/**
 * A property that declares a shader function with its own name. [body] gets the parameters, and [function] makes
 * the Kotlin function from one that takes the arguments as a list.
 */
private fun <R, F> helperProperty(
  returns: ShaderValueType<R>,
  params: List<ShaderValueType<*>>,
  body: (List<Expression>) -> R,
  function: (call: (List<Expression>) -> R) -> F,
): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, F>> =
  PropertyDelegateProvider { _, property ->
    check(params.size <= HELPER_PARAMETERS.size) { "a parameter has no name" }
    val name = reservedGuard(property.name)
    val declaration = Any()
    val named = HELPER_PARAMETERS.zip(params) { parameter, type -> parameter to type.shaderType }
    val callable = function { args ->
      val node = defineHelper(
        name = name,
        declaration = declaration,
        params = named,
        returnType = returns.shaderType,
        args = args,
      ) {
        val result = body(named.map { (parameter, type) -> functionArgument(parameter, type) })
        checkReturnType(name, returns.shaderType, returns.unwrap(result))
      }
      returns.wrap(node)
    }
    ReadOnlyProperty { _, _ -> callable }
  }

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
