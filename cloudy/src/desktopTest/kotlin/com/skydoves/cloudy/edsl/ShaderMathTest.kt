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
import com.skydoves.cloudy.ImageFilterScope
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.corpus.Glslang
import com.skydoves.cloudy.internal.translateAgsl
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.jetbrains.skia.RuntimeEffect
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/** Compiles a call of every function in `ShaderMath.kt`, with Skia and as GLSL ES. */
internal class ShaderMathTest :
  FunSpec({

    test("the file has functions to compile") {
      functions.size shouldBeGreaterThan 500
    }

    test("every result has the type that its Kotlin function declares") {
      functions.filter { it.call().e.type.name != it.returnType.simpleName }.shouldBeEmpty()
    }

    test("a member of the scope of a body records what the function does") {
      lateinit var scope: ImageFilterScope
      MirageShader.imageFilter {
        scope = this
        content(xy)
      }
      val members = ShaderFunctions::class.java.declaredMethods
        .filter {
          Modifier.isPublic(it.modifiers) && !it.isSynthetic
        }.associateBy { it.signature() }
      members.keys shouldBe functions.map { it.signature() }.toSet()
      functions.filter {
        it.call().e != members.getValue(it.signature()).call(scope).e
      }.shouldBeEmpty()
    }

    for ((index, group) in functions.chunked(GROUP).withIndex()) {
      test("Skia compiles group $index") {
        RuntimeEffect.makeForShader(shaderCalling(group)).close()
      }

      test("the GLSL ES translation of group $index compiles").config(enabled = Glslang.isUsable) {
        Glslang.errorOf(translateAgsl(shaderCalling(group)).fragmentShader()) shouldBe null
      }
    }
  })

private const val GROUP = 60

private val functions: List<Method> =
  Class.forName("com.skydoves.cloudy.edsl.ShaderMathKt").declaredMethods
    .filter { Modifier.isPublic(it.modifiers) && !it.isSynthetic }
    .sortedBy { it.toString() }

/** Calls the function with a shader variable for every parameter, or `0.5` for a Kotlin Float. */
private fun Method.call(receiver: Any? = null): ShaderValue {
  val arguments = parameterTypes.map { type ->
    if (type == Float::class.java) 0.5f else variable(ShaderType.valueOf(type.simpleName))
  }
  return invoke(receiver, *arguments.toTypedArray()) as ShaderValue
}

private fun Method.signature() = "$name(${parameterTypes.joinToString { it.simpleName }})"

private fun variable(type: ShaderType): ShaderValue = when (type) {
  ShaderType.Bool -> Bool(VarRef("vBool", type))
  else -> wrapNode(type, VarRef("v${type.name}", type))
}

private fun shaderCalling(functions: List<Method>): String {
  val xy = Argument("xy", ShaderType.Float2)
  val x = Swizzle(xy, "x", ShaderType.Float1)
  val variables = ShaderType.entries.map { type ->
    val value = when (type) {
      ShaderType.Bool -> Comparison(">", x, Literal(1f))
      ShaderType.Float2 -> xy
      else -> Call(constructorOf(type), listOf(x), type)
    }
    Assign("v${type.name}", value)
  }
  val results = functions.mapIndexed { index, function -> Assign("r$index", function.call().e) }
  val module = ShaderModule(variables + results, SampleContent(xy))
  return "uniform shader content;\n" + emitMain(module, emptyList(), declaresContent = true)
}

private fun constructorOf(type: ShaderType): String = type.name.lowercase().removeSuffix("1")
