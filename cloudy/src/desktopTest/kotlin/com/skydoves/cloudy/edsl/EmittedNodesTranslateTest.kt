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
import com.skydoves.cloudy.corpus.Glslang
import com.skydoves.cloudy.internal.FrameUniform
import com.skydoves.cloudy.internal.translateAgsl
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File
import java.lang.reflect.Modifier

/** The GLSL ES translation must know every construct that a traced shader can emit. */
internal class EmittedNodesTranslateTest :
  FunSpec({

    test("there is a sample of every expression and statement") {
      val sampled = (
        SAMPLES.map {
          it::class.java
        } + SampleTexture::class.java +
          // Only a loop has the counter that it prints, so the sample of a loop has one inside.
          UniformLoopIndexRef::class.java
        ).map { it.simpleName }
      // A finished trace has none of these: resolveReads replaces them.
      val beforeResolving = setOf("VariableRead", "ReadMark")
      (nodeTypes().map { it.simpleName } - beforeResolving).sorted() shouldBe
        sampled.distinct().sorted()
    }

    for (sample in SAMPLES) {
      test("$sample translates").config(enabled = Glslang.isUsable) {
        val module = when (sample) {
          is Statement -> ShaderModule(listOf(Assign("v", ONE), sample), COLOR)

          is Expression -> ShaderModule(
            listOf(DeclareLocal("v", ShaderType.Float1), Assign("used", sample)),
            COLOR,
          )

          else -> error("not a node: $sample")
        }
        val main =
          emitMain(module, listOf("gain", "weights"), declaresContent = true)
        val source = UNIFORMS + main
        Glslang.errorOf(translateAgsl(source).fragmentShader()) shouldBe null
      }
    }
  })

private const val UNIFORMS = "uniform shader content;\nuniform float2 mirageResolution;\n" +
  "uniform float gain;\nuniform float weights[4];\n"

private val ONE = Literal(1f)
private val XY = Argument("xy", ShaderType.Float2)
private val X = Swizzle(XY, "x", ShaderType.Float1)
private val COLOR = SampleContent(XY)
private val IS_RIGHT = Comparison(">", X, ONE)

private val SAMPLES: List<Any> = listOf(
  ONE,
  UniformRef(0, ShaderType.Float1),
  UniformIndexRef(1, 2),
  StandardUniform(FrameUniform.Resolution),
  XY,
  X,
  IS_RIGHT,
  COLOR,
  VarRef("v", ShaderType.Float1),
  Select(IS_RIGHT, ONE, X, ShaderType.Float1),
  Assign("w", COLOR),
  DeclareLocal("w", ShaderType.Half3),
  Reassign("v", X),
  EarlyReturn(IS_RIGHT, listOf(Reassign("v", X)), COLOR),
  IfBlock(IS_RIGHT, listOf(Reassign("v", X)), elseBody = listOf(Reassign("v", ONE))),
  LoopStatement(X, 4, "n", listOf(Reassign("v", VarRef("n", ShaderType.Float1)))),
  LoopStatement(
    X,
    4,
    "n",
    listOf(Reassign("v", UniformLoopIndexRef(1, VarRef("n", ShaderType.Float1)))),
  ),
) + listOf("+", "-", "*", "/").map { Binary(it, XY, X, ShaderType.Float2) } +
  listOf("<", "<=", ">=", "==", "!=").map { Comparison(it, X, ONE) } +
  listOf("&&", "||").map { Comparison(it, IS_RIGHT, IS_RIGHT) } +
  Unary("!", IS_RIGHT, ShaderType.Bool) +
  Unary("-", XY, ShaderType.Float2) +
  Call("half3", listOf(ONE), ShaderType.Half3)

/** The concrete [Expression] and [Statement] classes, read from the compiled package. */
private fun nodeTypes(): List<Class<*>> {
  val marker = Expression::class.java
  val packagePath = marker.packageName.replace('.', '/')
  val directory = File(marker.protectionDomain.codeSource.location.toURI()).resolve(packagePath)
  return directory.listFiles().orEmpty()
    .filter { it.extension == "class" }
    .map {
      Class.forName("${marker.packageName}.${it.nameWithoutExtension}", false, marker.classLoader)
    }
    .filter { marker.isAssignableFrom(it) || Statement::class.java.isAssignableFrom(it) }
    .filterNot { Modifier.isAbstract(it.modifiers) }
}
