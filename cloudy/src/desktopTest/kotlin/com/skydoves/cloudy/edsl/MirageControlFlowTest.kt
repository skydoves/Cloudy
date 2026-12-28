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
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.MirageDiagnosticCode.EMPTY_BLOCK
import com.skydoves.cloudy.edsl.MirageDiagnosticCode.INVALID_LOOP_BOUND
import com.skydoves.cloudy.edsl.MirageDiagnosticCode.MISPLACED_ELSE
import com.skydoves.cloudy.edsl.MirageDiagnosticCode.VALUE_OUT_OF_SCOPE
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

internal class MirageControlFlowTest :
  FunSpec({

    test("a comparison written as a function keeps the order of its arguments") {
      val comparisons: List<Pair<String, (Float2) -> Bool>> = listOf(
        "(xy.x < xy.y)" to { xy -> lessThan(xy.x, xy.y) },
        "(0.5 < xy.y)" to { xy -> lessThan(0.5f, xy.y) },
        "(0.5 <= xy.y)" to { xy -> lessThanEqual(0.5f, xy.y) },
        "(xy.x > 0.5)" to { xy -> greaterThan(xy.x, 0.5f) },
        "(0.5 >= xy.y)" to { xy -> greaterThanEqual(0.5f, xy.y) },
        "(xy.x == xy.y)" to { xy -> equalTo(xy.x, xy.y) },
        "(xy.x != 0.5)" to { xy -> notEqualTo(xy.x, 0.5f) },
      )
      for ((source, comparison) in comparisons) {
        kernel { xy -> gray(select(comparison(xy), 1f, 0f)) } shouldContain source
      }
    }

    test("a Kotlin for and an ordinary var add up like unroll and a local") {
      val plain = kernel { xy ->
        var sum = float1(0f)
        for (i in 0 until 3) sum += xy.x * i.toFloat()
        gray(sum)
      }
      plain shouldContain "((0.0 + (_t0 * 0.0)) + (_t0 * 1.0)) + (_t0 * 2.0)"
    }

    test("Else becomes the else block of its If") {
      kernel { xy ->
        var v by local(xy.x)
        If(xy.x greaterThan 1f) { v = xy.y } Else { v = v + 1f }
        gray(v)
      } shouldContain """
        |    if ((_t0 > 1.0)) {
        |        _v0 = xy.y;
        |    } else {
        |        _v0 = (_v0 + 1.0);
        |    }
      """.trimMargin()
    }

    test("an Else has to follow its If directly") {
      fails(MISPLACED_ELSE) { xy ->
        var v by local(xy.x)
        val first = If(xy.x greaterThan 1f) { v = xy.y }
        v = v + 1f
        first Else { v = xy.x }
        gray(v)
      }
      fails(MISPLACED_ELSE) { xy ->
        var v by local(xy.x)
        val first = If(xy.x greaterThan 1f) { v = xy.y }
        first Else { v = xy.x }
        first Else { v = xy.x }
        gray(v)
      }
      lateinit var ofOther: IfStatement
      kernel { xy ->
        var v by local(xy.x)
        ofOther = If(xy.x greaterThan 1f) { v = xy.y }
        gray(v)
      }
      fails(MISPLACED_ELSE) { xy ->
        var v by local(xy.x)
        If(xy.x greaterThan 1f) { v = xy.y }
        ofOther Else { v = xy.x }
        gray(v)
      }
    }

    test("an Else inside another block does not belong to the If before that block") {
      val blocks = listOf<(Float2, () -> Unit) -> Unit>(
        { xy, block -> If(xy.x greaterThan 2f, block) },
        { xy, block -> loop(xy.x, 2) { block() } },
        { xy, block ->
          guard(xy.x greaterThan 2f) {
            block()
            half4(0f)
          }
        },
        { xy, block ->
          branch(xy.x greaterThan 2f) {
            block()
            xy.x
          } Else { xy.y }
        },
        { xy, block ->
          When<Float1> {
            (xy.x greaterThan 2f) then {
              block()
              xy.x
            }
            otherwise { xy.y }
          }
        },
      )
      blocks.forEach { inBlock ->
        fails(MISPLACED_ELSE) { xy ->
          var v by local(xy.x)
          val first = If(xy.x greaterThan 1f) { v = xy.y }
          inBlock(xy) {
            first Else { v = xy.x }
            v = v + 1f
          }
          gray(v)
        }
      }
    }

    test("an If at the end of a block does not take the Else of the If around it") {
      kernel { xy ->
        var v by local(xy.x)
        If(xy.x lessThan 1f) {
          v = xy.y
          If(xy.y lessThan 1f) { v = v + 1f }
        } Else { v = v + 2f }
        gray(v)
      } shouldContain """
        |        }
        |    } else {
        |        _v0 = (_v0 + 2.0);
        |    }
      """.trimMargin()
    }

    test("an Else without effect fails, and a caught failure leaves no If behind") {
      fails(EMPTY_BLOCK) { xy ->
        var v by local(xy.x)
        If(xy.x greaterThan 1f) { v = xy.y } Else { }
        gray(v)
      }
      kernel { xy ->
        var v by local(xy.x)
        runCatching { If(xy.x greaterThan 1f) { v = xy.y } Else { error("stop") } }
        gray(v)
      } shouldNotContain "if ("
    }

    test("a loop index reads an array with the counter of its own loop") {
      val source = kernel { xy ->
        var sum by local(xy.x)
        loop(count = float1(4f), maxIterations = 4) { i ->
          loop(count = float1(2f), maxIterations = 2) { sum = sum + weights[i] }
        }
        gray(sum)
      }
      val outer = Regex("""for \(int (_i\d+) = 0""").find(source)!!.groupValues[1]
      source shouldContain "weights[$outer]"
      Regex("""for \(int (_i\d+) = 0""").findAll(source).map {
        it.groupValues[1]
      }.toSet().size shouldBe
        2
    }

    test("a loop longer than the array fails") {
      fails(INVALID_LOOP_BOUND) { xy ->
        var sum by local(xy.x)
        loop(count = float1(4f), maxIterations = 5) { i -> sum = sum + weights[i] }
        gray(sum)
      }
    }

    test("a loop index does not leave its loop or enter a function") {
      fails(VALUE_OUT_OF_SCOPE) { xy ->
        var sum by local(xy.x)
        lateinit var kept: LoopIndex
        loop(count = float1(4f), maxIterations = 4) { i ->
          kept = i
          sum = sum + i
        }
        gray(sum + weights[kept])
      }
      fails(VALUE_OUT_OF_SCOPE) { xy ->
        var sum by local(xy.x)
        loop(count = float1(4f), maxIterations = 4) { i ->
          val f by shaderFunction(Float1, Float1) { p -> p + weights[i] }
          sum = sum + f(i)
        }
        gray(sum)
      }
    }

    test("a shader function with loops can be declared again by each call") {
      fun MixUniforms.blurred(p: Float1): Float1 {
        val f by shaderFunction(Float1, Float1) { v ->
          var sum by local(v)
          loop(count = float1(4f), maxIterations = 4) { i -> sum = sum + weights[i] }
          sum
        }
        return f(p)
      }
      kernel { xy -> gray(blurred(xy.x) + blurred(xy.y)) } shouldContain "weights["
    }

    test("a branch can choose between uniforms, loop indices and conditions") {
      kernel { xy ->
        var sum by local(xy.x)
        val picked = branch<Float1>(xy.x greaterThan 1f) { gain } Else { other }
        loop(count = float1(4f), maxIterations = 4) { i ->
          val index = branch<Float1>(xy.x greaterThan 1f) { i } Else { i }
          val mixed = branch(xy.x greaterThan 1f) { i } Else { i * 2f }
          val chosen = When {
            (xy.x greaterThan 1f) then { i }
            otherwise { xy.y }
          }
          sum = sum + index + mixed + chosen
        }
        val isLeft = branch(xy.y greaterThan 1f) { xy.x lessThan 3f } Else { xy.x lessThan 4f }
        gray(sum + picked + select(isLeft, 1f, 0f))
      } shouldContain "bool _v"
    }
  })

private class MixUniforms : ShaderUniforms() {
  val gain by uniform(1f)
  val other by uniform(2f)
  val weights by uniform(floatArrayOf(1f, 2f, 3f, 4f))
}

private fun gray(v: Float1): Half4 = half4(half3(float3(v, v, v)), half(1f))

private fun kernel(body: MixUniforms.(Float2) -> Half4): String =
  MirageShader.generate("flow", ::MixUniforms, body).agsl

private fun fails(code: MirageDiagnosticCode, body: MixUniforms.(Float2) -> Half4) {
  shouldThrow<MirageShaderException> { kernel(body) }.code shouldBe code
}
