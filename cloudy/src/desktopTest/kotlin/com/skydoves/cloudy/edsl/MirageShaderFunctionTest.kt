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
import com.skydoves.cloudy.UniformFloat
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Shader
import kotlin.reflect.KProperty

private const val RASTER = 32

/**
 * F5 `shaderFunction`: a user helper declared with `val <name> by shaderFunction(...)` is emitted as a
 * real GLSL function named after the property and called from the kernel. Reserved builtin names are
 * rejected, and a declared/traced return-type mismatch is a diagnostic.
 */
internal class MirageShaderFunctionTest :
  FunSpec({

    test("a user shaderFunction is emitted as a named GLSL function the kernel calls") {
      val kernel = MirageShader.generate("rings", ::EmptyUniforms) { xy ->
        val sdCircle by shaderFunction(Float2Type, Float1Type) { p -> length(p) - 0.5f }
        val d = sdCircle(xy)
        half4(half3(float3(d, d, d)), half(1f))
      }.agsl

      kernel shouldContain "float sdCircle(float2 p0)"
      kernel shouldContain "sdCircle(xy)"
    }

    test("nested shaderFunction calls emit dependency-first (callee declared before caller)") {
      // 3-level nesting mirroring RainyWindow's drops -> dropLayer2 -> n13:
      // a 5-param helper calls a 2-param helper, which calls a 1-param helper.
      val kernel = MirageShader.generate("nested", ::EmptyUniforms) { xy ->
        val leaf by shaderFunction(Float1Type, Float1Type) { p -> p * 2f }
        val mid by shaderFunction(Float2Type, Float1Type, Float1Type) { uv, t ->
          leaf(uv.x) + t
        }
        val top by shaderFunction(
          Float2Type,
          Float1Type,
          Float1Type,
          Float1Type,
          Float1Type,
          Float1Type,
        ) { uv, t, l0, l1, l2 ->
          mid(uv, t) + l0 + l1 + l2
        }
        val d = top(xy, float1(1f), float1(2f), float1(3f), float1(4f))
        half4(half3(float3(d, d, d)), half(1f))
      }.agsl

      kernel shouldContain "float leaf(float p0)"
      kernel shouldContain "float mid(float2 p0, float p1)"
      kernel shouldContain "float top(float2 p0, float p1, float p2, float p3, float p4)"

      // Dependency-first: each callee's declaration precedes its caller's declaration.
      val leafAt = kernel.indexOf("float leaf(")
      val midAt = kernel.indexOf("float mid(")
      val topAt = kernel.indexOf("float top(")
      (leafAt in 0 until midAt) shouldBe true
      (midAt in 0 until topAt) shouldBe true
    }

    test("a shaderFunction named after a builtin fails with RESERVED_IDENTIFIER") {
      val ex = shouldThrow<MirageDiagnosticException> {
        MirageShader.generate("reservedFn", ::EmptyUniforms) { xy ->
          val mix by shaderFunction(Float2Type, Float1Type) { p -> length(p) }
          half4(half3(float3(mix(xy), mix(xy), mix(xy))), half(1f))
        }
      }
      ex.code shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
    }

    test("two different helpers sharing a name fail instead of dropping the second") {
      val ex = shouldThrow<MirageDiagnosticException> {
        MirageShader.generate("sameName", ::EmptyUniforms) { xy -> gray(ringA(xy) + ringB(xy)) }
      }
      ex.code shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
    }

    test("same-named helpers differing only in a nested helper fail") {
      fun outer(scale: Float): (Float1) -> Float1 {
        val outer by shaderFunction(Float1Type, Float1Type) { p ->
          val inner by shaderFunction(Float1Type, Float1Type) { q -> q * scale }
          inner(p)
        }
        return outer
      }
      val ex = shouldThrow<MirageDiagnosticException> {
        MirageShader.generate("sameNested", ::EmptyUniforms) { xy ->
          gray(outer(1f)(xy.x) + outer(2f)(xy.x))
        }
      }
      ex.code shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
    }

    test("a helper re-declared with an identical body is emitted once") {
      fun wave(v: Float1): Float1 {
        val wave by shaderFunction(Float1Type, Float1Type) { p ->
          val twice by shaderFunction(Float1Type, Float1Type) { q ->
            var y by local(q)
            y = y * 2f
            y
          }
          var x by local(twice(p))
          x = x + 1f
          x
        }
        return wave(v)
      }
      val source = compiled(
        MirageShader.generate("redeclared", ::EmptyUniforms) { xy ->
          gray(wave(xy.x) + wave(xy.y))
        },
      )
      Regex("float wave\\(").findAll(source).count() shouldBe 1
      RuntimeEffect.makeForShader(source).close()
    }

    test("a re-declared helper may call one whose name starts like a generated local") {
      fun wave(v: Float1): Float1 {
        val wave by shaderFunction(Float1Type, Float1Type) { p ->
          @Suppress("ktlint:standard:backing-property-naming")
          val _v0x by shaderFunction(Float1Type, Float1Type) { q -> q * 2f }
          val x by local(p)
          _v0x(x)
        }
        return wave(v)
      }
      val source = compiled(
        MirageShader.generate("prefixed", ::EmptyUniforms) { xy -> gray(wave(xy.x) + wave(xy.y)) },
      )
      Regex("float wave\\(").findAll(source).count() shouldBe 1
      RuntimeEffect.makeForShader(source).close()
    }

    test("a helper whose body threw can be traced again") {
      var attempts = 0
      val source = compiled(
        MirageShader.generate("retried", ::EmptyUniforms) { xy ->
          val flaky by shaderFunction(Float1Type, Float1Type) { p ->
            val x by local(p)
            check(attempts++ > 0) { "first attempt" }
            x
          }
          gray(runCatching { flaky(xy.x) }.getOrElse { flaky(xy.x) })
        },
      )
      attempts shouldBe 2
      source.substringAfter("half4 main") shouldNotContain "_v0"
      RuntimeEffect.makeForShader(source).close()
    }

    test("a helper whose body threw leaves none of its callees behind") {
      val source = compiled(
        MirageShader.generate("rolledBack", ::EmptyUniforms) { xy ->
          val broken by shaderFunction(Float2Type, Float1Type) { p ->
            val callee = ringA(p)
            check(false) { "after the callee was registered" }
            callee
          }
          gray(runCatching { broken(xy) }.getOrElse { ringB(xy) })
        },
      )
      source shouldContain "9.0"
      Regex("float ring\\(").findAll(source).count() shouldBe 1
      RuntimeEffect.makeForShader(source).close()
    }

    test("an arm that throws leaves no helper behind, not even from the arms before it") {
      fun fail(v: Float1): Float1 = v.also { check(false) { "after a helper was registered" } }
      val failing = mapOf<String, (Float2) -> Float1>(
        "When" to { xy ->
          When {
            (xy.x greaterThan 1f) then { ringA(xy) }
            otherwise { fail(ringA(xy)) }
          }
        },
        "Else" to { xy -> branch(xy.x greaterThan 1f) { ringA(xy) } Else { fail(xy.x) } },
        "If" to { xy -> xy.x.also { If(xy.x greaterThan 1f) { fail(ringA(xy)) } } },
      )
      failing.forEach { (name, body) ->
        val source = compiled(
          MirageShader.generate("arm$name", ::EmptyUniforms) { xy ->
            gray(runCatching { body(xy) }.getOrElse { ringB(xy) })
          },
        )
        source shouldContain "9.0"
        Regex("float ring\\(").findAll(source).count() shouldBe 1
        RuntimeEffect.makeForShader(source).close()
      }
    }

    test("a declaration first seen in a failed helper is checked again") {
      var offset = 0.5f
      val source = runCatching {
        compiled(
          MirageShader.generate("recheck", ::EmptyUniforms) { xy ->
            val first = ringA(xy)
            val ring by shaderFunction(Float2Type, Float1Type) { p -> length(p) - offset }
            val broken by shaderFunction(Float2Type, Float1Type) { p ->
              ring(p).also { check(false) { "after the declaration was accepted" } }
            }
            runCatching { broken(xy) }
            offset = 9f
            gray(first + ring(xy))
          },
        )
      }
      (source.exceptionOrNull() as? MirageDiagnosticException)?.code shouldBe
        MirageDiagnosticCode.RESERVED_IDENTIFIER
    }

    test("a helper named after a uniform fails with RESERVED_IDENTIFIER") {
      val ex = shouldThrow<MirageDiagnosticException> {
        MirageShader.generate("uniformClash", ::RingUniforms) { xy -> gray(ringA(xy) * ring) }
      }
      ex.code shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
    }

    test("a helper named after a builtin, type, keyword or generated name is rejected") {
      fun declare(name: String) {
        // `provideDelegate` is what reads the property name; calling it directly tests many names.
        shaderFunction(Float2Type, Float1Type) { p -> length(p) }
          .provideDelegate(null, NamedProperty(::RASTER, name))
      }
      val names = listOf(
        "distance", "sign", "reflect", "saturate", "vec2", "half2", "float3x3", "struct", "double",
        "xy", "src", "p0", "content", "mirageTime", "SMOOTH_EDGE_PX", "_v0", "_t12", "_i",
      )
      names.filter { name ->
        runCatching { declare(name) }.exceptionOrNull().let {
          (it as? MirageDiagnosticException)?.code != MirageDiagnosticCode.RESERVED_IDENTIFIER
        }
      } shouldBe emptyList()
      declare("_v0x")
      declare("sdCircle")
    }

    test("a directly recursive helper fails with FUNCTION_CYCLE") {
      val ex = shouldThrow<MirageDiagnosticException> {
        MirageShader.generate("direct", ::EmptyUniforms) { xy -> gray(Recursive.direct(xy.x)) }
      }
      ex.code shouldBe MirageDiagnosticCode.FUNCTION_CYCLE
      ex.rawMessage shouldContain "direct -> direct"
    }

    test("mutually recursive helpers fail with FUNCTION_CYCLE") {
      val ex = shouldThrow<MirageDiagnosticException> {
        MirageShader.generate("mutual", ::EmptyUniforms) { xy -> gray(Recursive.even(xy.x)) }
      }
      ex.code shouldBe MirageDiagnosticCode.FUNCTION_CYCLE
      ex.rawMessage shouldContain "even -> odd -> even"
    }

    test(
      "a helper that re-declares itself through a Kotlin function fails instead of overflowing",
    ) {
      fun loopBack(v: Float1): Float1 {
        val loopBack by shaderFunction(Float1Type, Float1Type) { p -> loopBack(p) }
        return loopBack(v)
      }
      shouldThrow<MirageDiagnosticException> {
        MirageShader.generate("kotlinRecursion", ::EmptyUniforms) { xy -> gray(loopBack(xy.x)) }
      }
    }

    test("a helper body hoists repeated subexpressions and renders the same pixels") {
      val source = compiled(
        MirageShader.generate("helperCse", ::EmptyUniforms) { xy ->
          val shade by shaderFunction(Float2Type, Float1Type) { p ->
            val d = length(p * 0.05f)
            fract(d) * 0.5f + fract(d * d) * 0.25f
          }
          gray(shade(xy))
        },
      )
      Regex("length\\(").findAll(source.substringAfter("float shade(")).count() shouldBe 1

      val inlined = """
        float shade(float2 p0) {
            return fract(length(p0 * 0.05)) * 0.5
                + fract(length(p0 * 0.05) * length(p0 * 0.05)) * 0.25;
        }
        half4 main(float2 xy) { return half4(half3(shade(xy)), 1.0); }
      """.trimIndent()
      rasterize(shaderOf(source), RASTER).contentEquals(
        rasterize(shaderOf(inlined), RASTER),
      ) shouldBe true
    }
  })

private class RingUniforms : ShaderUniforms() {
  val ring: UniformFloat by uniform(1f)
}

private fun ringA(v: Float2): Float1 {
  val ring by shaderFunction(Float2Type, Float1Type) { p -> length(p) - 0.5f }
  return ring(v)
}

private fun ringB(v: Float2): Float1 {
  val ring by shaderFunction(Float2Type, Float1Type) { p -> length(p) - 9f }
  return ring(v)
}

private class NamedProperty(delegate: KProperty<*>, override val name: String) :
  KProperty<Any?> by delegate

private object Recursive {
  val direct: (Float1) -> Float1 by shaderFunction(Float1Type, Float1Type) { p -> direct(p) }
  val even: (Float1) -> Float1 by shaderFunction(Float1Type, Float1Type) { p -> odd(p) }
  val odd: (Float1) -> Float1 by shaderFunction(Float1Type, Float1Type) { p -> even(p) }
}

private fun gray(v: Float1): Half4 = half4(half3(float3(v, v, v)), half(1f))

private fun compiled(shader: MirageShader<*>): String =
  MirageCompiler.compile(shader, Dialect.Sksl).source

private fun shaderOf(source: String): Shader =
  RuntimeShaderBuilder(RuntimeEffect.makeForShader(source)).makeShader()
