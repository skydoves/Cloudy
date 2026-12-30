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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.MirageDiagnosticCode.FUNCTION_RETURN_TYPE_MISMATCH
import com.skydoves.cloudy.edsl.MirageDiagnosticCode.INVALID_LOOP_BOUND
import com.skydoves.cloudy.edsl.MirageDiagnosticCode.KOTLIN_EQUALS_IN_BODY
import com.skydoves.cloudy.edsl.MirageDiagnosticCode.NON_FINITE_LITERAL
import com.skydoves.cloudy.edsl.MirageDiagnosticCode.UNIFORM_VALUE_IN_BODY
import com.skydoves.cloudy.edsl.MirageDiagnosticCode.VALUE_OUT_OF_SCOPE
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.jetbrains.skia.RuntimeEffect

/** Mistakes that compile as Kotlin and would draw something else, or fail later in the GPU compiler. */
internal class MirageBodyMistakesTest :
  FunSpec({

    fun build(body: Uniforms.(xy: Float2) -> Half4) {
      val shader = MirageShader.generate("mistake", ::Uniforms, body)
      RuntimeEffect.makeForShader(MirageCompiler.compile(shader, Dialect.Sksl).source).close()
    }

    fun fails(code: MirageDiagnosticCode, hint: String, body: Uniforms.(xy: Float2) -> Half4) {
      val ex = shouldThrow<MirageShaderException> { build(body) }
      ex.code shouldBe code
      ex.hint shouldContain hint
    }

    fun gray(v: Float1) = half4(half(v))

    test("a guard in a function that returns another type fails") {
      fails(FUNCTION_RETURN_TYPE_MISMATCH, "select") { xy ->
        val edge by shaderFunction(Float2, Float1) { p ->
          guard(p.x greaterThan 1f) { half4(0f) }
          p.y
        }
        gray(edge(xy))
      }
    }

    test("a guard in a function that returns a color works") {
      build { xy ->
        val tone by shaderFunction(Float2, Half4) { p ->
          guard(p.x greaterThan 1f) { half4(0f) }
          half4(half(p.y))
        }
        tone(xy)
      }
    }

    for (number in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
      test("the number $number fails") {
        fails(NON_FINITE_LITERAL, "calculation") { xy -> gray(xy.x * number) }
        fails(NON_FINITE_LITERAL, "calculation") { gray(float2(number, 0f).x) }
        fails(NON_FINITE_LITERAL, "calculation") { gray(offset(Offset(0f, number)).x) }
      }
    }

    test("the largest and the smallest numbers work") {
      for (number in listOf(Float.MAX_VALUE, 1e20f, 1.17549435E-38f, 1e-40f, Float.MIN_VALUE, 0f)) {
        build { xy -> gray(xy.x * number + xy.y * -number) }
      }
    }

    fun looping(maxIterations: Int): Uniforms.(Float2) -> Half4 = { xy ->
      var v by local(xy.x)
      loop(count = float1(2f), maxIterations = maxIterations) { v = v + 1f }
      gray(v)
    }

    test("a loop that a shader cannot run fails") {
      for (bound in listOf(0, -1, Int.MIN_VALUE, 100_000, Int.MAX_VALUE)) {
        fails(INVALID_LOOP_BOUND, "1 to 99999", looping(bound))
      }
      build(looping(1))
      build(looping(99_999))
    }

    test("a negative unroll fails and an empty one does nothing") {
      fails(INVALID_LOOP_BOUND, "0 or more") { xy ->
        unroll(-1) {}
        gray(xy.x)
      }
      build { xy ->
        unroll(0) {}
        gray(xy.x)
      }
    }

    test("the value of a uniform cannot be used in a body") {
      val uses = listOf<Uniforms.() -> Any?>(
        { scalar.value },
        { point.value },
        { extent.value },
        { count.value },
        { three.value },
        { four.value },
        { list.value },
        { tint.value },
        { image.value },
        { image.tileMode },
        { scalar(2f) },
        { point(1f, 2f) },
        { count(2) },
        { three(1f, 2f, 3f) },
        { tint(Color.Red) },
      )
      for (use in uses) {
        fails(UNIFORM_VALUE_IN_BODY, "the uniform itself") { xy ->
          use()
          gray(xy.x)
        }
      }
    }

    test("the value of a uniform of something else is refused, too") {
      val live = Uniforms()
      val uses = listOf<() -> Unit>(
        { live.scalar.value },
        { live.scalar.value = 2f },
        // Such as an object that this body is the first to use.
        { Uniforms().scalar.value },
      )
      for (use in uses) {
        fails(UNIFORM_VALUE_IN_BODY, "the uniform itself") { xy ->
          use()
          gray(xy.x)
        }
      }
    }

    test("the value of a uniform can be used outside of a body") {
      val uniforms = Uniforms()
      uniforms.scalar(2f)
      uniforms.scalar.value shouldBe 2f
      uniforms.count.value += 1
      uniforms.count.value shouldBe 3
    }

    test("two shader values cannot be compared in Kotlin") {
      val comparisons = listOf<Uniforms.(Float2) -> Boolean>(
        { it.x == it.y },
        { it.x != it.y },
        { scalar == it.x },
        { it.x == scalar },
        { point == extent },
        { tint == half4(0f) },
        { (it.x greaterThan 1f) == (it.y greaterThan 1f) },
        { it.x in listOf(it.y) },
        { count == other },
      )
      for (compare in comparisons) {
        fails(KOTLIN_EQUALS_IN_BODY, "equalTo") { xy ->
          if (compare(xy)) gray(xy.x) else gray(xy.y)
        }
      }
    }

    test("shader values can be put in a list or a set, and be compared to null") {
      build { xy ->
        val all: List<Float1?> = listOf(xy.x, scalar, null)
        val kept = all.filter { it != null }.toSet()
        gray(kept.filterNotNull().reduce { a, b -> a + b })
      }
    }

    test("the uniforms of another object cannot be read") {
      val another = Uniforms()
      val reads = listOf<(Float2) -> Float1>(
        { another.scalar },
        { another.point.x },
        { another.extent.x },
        { another.count.toFloat1() },
        { another.three.x },
        { another.four.x },
        { another.list[1] },
        { float1(another.tint.r) },
        { float1(another.image.eval(it).r) },
        { another.twice },
        { xy ->
          var sum by local(xy.x)
          loop(count = float1(2f), maxIterations = 2) { i -> sum = sum + another.list[i] }
          sum
        },
        { xy ->
          val scaled by shaderFunction(Float1, Float1) { it * another.scalar }
          scaled(xy.x)
        },
      )
      for (read in reads) fails(VALUE_OUT_OF_SCOPE, "receiver") { xy -> gray(read(xy)) }
    }

    test("a body can ask which array or texture it got") {
      build { xy ->
        val images = listOf(image, Uniforms().image)
        images.indexOf(image) shouldBe 0
        (images[1] == image) shouldBe false
        (list == list) shouldBe true
        gray(xy.x)
      }
    }

    test("shaders can share a class, an object or a function of uniforms") {
      fun Uniforms.shade(xy: Float2) = gray(xy.x * scalar + twice + list[0] + count.toFloat1())
      build { xy -> shade(xy) }
      build { xy -> with(this) { shade(xy) } }
      val shared = Uniforms()
      repeat(2) {
        val shader = MirageShader.generate("shared", {
          shared
        }) { xy -> gray(shared.scalar + xy.x) }
        RuntimeEffect.makeForShader(MirageCompiler.compile(shader, Dialect.Sksl).source).close()
      }
    }

    test("an index outside of an array fails") {
      fails(INVALID_LOOP_BOUND, "from 0 to 1") { gray(list[2]) }
      fails(INVALID_LOOP_BOUND, "from 0 to 1") { gray(list[-1]) }
    }

    test("a division by the number zero fails") {
      val divisions = listOf<(Float2) -> Float1>(
        { it.x / 0f },
        { it.x / 1e-40f },
        { (it / float2(1f, 0f)).x },
        { (it / float2(it.x, 0f)).x },
        { float1(half4(1f).r / half(0f)) },
        { 1f / (float1(2f) - float1(2f)) },
        { it.x / (it.x * 0f) },
        { it.x / -float1(0f) },
        { it.x / -0f },
        { it.x / float2(1f, 0f).y },
        { it.x / float3(it, 0f).z },
        { (it / float3(0f, it).xz).x },
        { (it / -float2(it.x, 0f)).y },
      )
      for (divide in divisions) {
        fails(NON_FINITE_LITERAL, "divisor") { xy -> gray(divide(xy)) }
      }
    }

    test("a division by anything else works") {
      build { xy ->
        var zero by local(float1(0f))
        zero = zero + 1f
        var step = float1(0.5f)
        repeat(200) { step = step * step + step }
        val partly = xy.x / float3(xy, 0f).x + xy.x / float1(half4(0f, 0f, 0f, 1f).a)
        gray(
          partly + 0f / xy.x + xy.x / 2f + (xy / float2(1f, 2f)).y + xy.x / zero +
            xy.y / (xy.x * 0.5f + 1f),
        )
      }
    }

    test("a part of a vector of numbers works") {
      build { xy ->
        val v = float3(1f, 0f, 0.5f)
        gray(v.zx.y + v.y * xy.x + float1(half4(0f, 1f, 0f, 1f).g))
      }
    }

    test("outside of a body, a shader value equals only itself") {
      val uniforms = Uniforms()
      (uniforms.count == uniforms.count) shouldBe true
      uniforms.count.equals(Uniforms().count) shouldBe false
      (uniforms.scalar == uniforms.scalar) shouldBe true
      uniforms.scalar.equals(Uniforms().scalar) shouldBe false
      uniforms.scalar.hashCode() shouldBe uniforms.scalar.hashCode()
    }
  })

private class Uniforms : ShaderUniforms() {
  val scalar by uniform(1f)
  val point by uniform(Offset(1f, 2f))
  val extent by uniform(androidx.compose.ui.geometry.Size(1f, 2f))
  val count by uniform(2)
  val three by uniform3(floatArrayOf(1f, 2f, 3f))
  val four by uniform4(floatArrayOf(1f, 2f, 3f, 4f))
  val list by uniform(floatArrayOf(1f, 2f))
  val tint by uniformColor(Color.Blue)
  val image by texture()
  val other by uniform(2)
  val twice = scalar * 2f
}
