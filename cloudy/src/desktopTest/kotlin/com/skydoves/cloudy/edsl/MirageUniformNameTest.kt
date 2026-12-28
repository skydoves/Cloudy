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
import com.skydoves.cloudy.UniformFloatArray
import com.skydoves.cloudy.internal.CONTENT_EDGE_NAMES
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.FORBIDDEN_IDENTIFIER_TOKENS
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.MirageGlslEs
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import kotlin.reflect.KProperty

private const val RASTER = 8
private const val HALF_GRAY = 128

/**
 * A uniform sharing a name with something the emitted source declares either fails to compile or, when a
 * parameter or local shadows it, silently reads that value instead. Only names that really collide in the
 * shader at hand are rejected; hand-written kernels own their source and are never checked.
 */
internal class MirageUniformNameTest :
  FunSpec({

    test("a uniform shadowed by a kernel argument is rejected") {
      rejection { generate("xy") { _, u -> u } } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
      rejection { colorFilter("src") } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
      rejection { colorFilter("p") } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
    }

    test("a uniform shadowed by a helper parameter is rejected") {
      rejection { generate("p0") { xy, u -> addUniform(xy.x, u) } } shouldBe
        MirageDiagnosticCode.RESERVED_IDENTIFIER
    }

    test("a uniform shadowed by a generated local is rejected") {
      rejection {
        generate("_v0") { _, u ->
          val zero by local(float1(0f))
          zero + u
        }
      } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
      rejection {
        generate("_t0") { xy, u -> u + (xy.x * 0f) * (xy.x * 0f) }
      } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
    }

    test("a uniform array shadowed by a loop counter is rejected") {
      rejection { sumOfArray("_i1") } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
      rejection { sumOfArray("_i7") } shouldBe null
    }

    test("a uniform redeclaring a global of the emitted source is rejected") {
      val names = listOf("main", "mirageTime", "SMOOTH_EDGE_PX", "sdRoundedBox", "mix", "half2")
      names.filter { name ->
        rejection { generate(name) { _, u -> u } } != MirageDiagnosticCode.RESERVED_IDENTIFIER
      } shouldBe emptyList()
      rejection { colorFilter("kernel") } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
      rejection { colorFilter("content") } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
      // An image filter gets the sampler even when its body never reads the content.
      rejection {
        MirageShader.imageFilter("uniform-content", { NamedUniforms("content") }) { _, _ ->
          half4(half3(float3(value)), half(1f))
        }
      } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
    }

    test("names that do not collide in this shader keep rendering the uniform's value") {
      val names =
        listOf("p", "src", "p0", "_v0", "_t0", "_i", "_i3", "kernel", "content", "premul", "color")
      names.associateWith { name -> centerRed(generate(name) { _, u -> u }) } shouldBe
        names.associateWith { HALF_GRAY }
      // The helper binds p0 but does not read the uniform, so main still sees it.
      centerRed(generate("p0") { xy, u -> addUniform(xy.x * 0f, float1(0f)) + u }) shouldBe
        HALF_GRAY
      RuntimeEffect.makeForShader(source(colorFilter("SMOOTH_EDGE_PX"))).close()
    }

    test("every name rejected in all shaders really is unusable as a uniform") {
      MirageReservedNames.UNUSABLE_AS_UNIFORM.filter { name ->
        runCatching {
          RuntimeEffect.makeForShader(
            "uniform float $name;\nhalf4 main(float2 xy) { return half4(1.0); }",
          ).close()
        }.isSuccess
      } shouldBe emptyList()
    }

    // Only a name with no meaning in AGSL can be renamed for GLSL ES without changing the shader.
    test("every name the GLSL ES translation renames is free in the runtime effect language") {
      MirageGlslEs.GLSL_ONLY_NAMES.filter { name ->
        runCatching {
          RuntimeEffect.makeForShader(
            "uniform float $name;\nhalf4 main(float2 xy) { return half4($name); }",
          ).close()
        }.isFailure
      } shouldBe emptyList()
    }

    test("a name that the shader languages cannot read is rejected") {
      for (name in listOf("반지름", "my gain", "2x", "a-b", "größe", "")) {
        rejection { generate(name) { _, u -> u } } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
        rejection {
          generate("gain") { xy, _ ->
            val property = NamedUniformProperty(::RASTER, name)
            val function = shaderFunction(Float1, Float1) { it }.provideDelegate(null, property)
            function.getValue(null, property)(xy.x)
          }
        } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
      }
    }

    test("two uniforms with one name are rejected") {
      rejection {
        MirageShader.generate("twice", ::SameNameUniforms) { half4(half(amount)) }
      } shouldBe
        MirageDiagnosticCode.RESERVED_IDENTIFIER
    }

    test("a name that Android 13 and 14 or the source check refuse is rejected") {
      for (name in CONTENT_EDGE_NAMES) {
        rejection {
          MirageShader.imageFilter("uniform-$name", { NamedUniforms(name) }) { content, xy ->
            content.eval(xy) * value
          }
        } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
        // Only a shader that reads the content gets them.
        centerRed(generate(name) { _, u -> u }) shouldBe HALF_GRAY
      }
      for (name in FORBIDDEN_IDENTIFIER_TOKENS) {
        rejection { generate(name) { _, u -> u } } shouldBe MirageDiagnosticCode.RESERVED_IDENTIFIER
      }
    }

    test("an array uniform without elements is refused") {
      shouldThrow<IllegalArgumentException> { EmptyArrayUniforms() }
    }

    test("a hand-written kernel may use the names it does not declare itself") {
      val kernel = "half4 main(float2 pos) { return half4(half3(xy), 1.0); }"
      centerRed(
        MirageShader.generate("handWritten", { NamedUniforms("xy") }, kernel, kernel),
        "xy",
      ) shouldBe HALF_GRAY
    }
  })

private class NamedUniforms(val name: String) : ShaderUniforms() {
  val value: UniformFloat = uniform(0.5f).let { provider ->
    val property = NamedUniformProperty(::RASTER, name)
    provider.provideDelegate(this, property).getValue(this, property)
  }
}

private open class PrivateNameUniforms : ShaderUniforms() {
  @Suppress("unused")
  private val amount by uniform(0f)
}

private class SameNameUniforms : PrivateNameUniforms() {
  val amount by uniform(0f)
}

private class EmptyArrayUniforms : ShaderUniforms() {
  @Suppress("unused")
  val values by uniform(FloatArray(0))
}

private class NamedArray(name: String) : ShaderUniforms() {
  val values: UniformFloatArray = uniform(floatArrayOf(1f, 2f)).let { provider ->
    val property = NamedUniformProperty(::RASTER, name)
    provider.provideDelegate(this, property).getValue(this, property)
  }
}

private fun sumOfArray(name: String): MirageShader<NamedArray> =
  MirageShader.generate("array-$name", { NamedArray(name) }) { _ ->
    var sum by local(float1(0f))
    loop(count = float1(2f), maxIterations = 2) { i -> sum = sum + values[i] }
    half4(half(sum))
  }

private class NamedUniformProperty(delegate: KProperty<*>, override val name: String) :
  KProperty<Any?> by delegate

private fun addUniform(v: Float1, uniform: Float1): Float1 {
  val shifted by shaderFunction(Float1, Float1) { p -> p * 0f + uniform }
  return shifted(v)
}

private fun generate(name: String, body: (Float2, Float1) -> Float1): MirageShader<NamedUniforms> =
  MirageShader.generate("uniform-$name", { NamedUniforms(name) }) { xy ->
    half4(half3(float3(body(xy, value))), half(1f))
  }

private fun colorFilter(name: String): MirageShader<NamedUniforms> =
  MirageShader.colorFilter("uniform-$name", { NamedUniforms(name) }) { src ->
    half4(src.rgb * value, src.a)
  }

private fun rejection(build: () -> MirageShader<*>): MirageDiagnosticCode? =
  (runCatching(build).exceptionOrNull() as? MirageShaderException)?.code

private fun source(shader: MirageShader<*>): String =
  MirageCompiler.compile(shader, Dialect.Sksl).source

private fun centerRed(shader: MirageShader<NamedUniforms>): Int =
  centerRed(shader, shader.uniformsFactory().name)

private fun centerRed(shader: MirageShader<*>, uniformName: String): Int {
  val builder = RuntimeShaderBuilder(RuntimeEffect.makeForShader(source(shader)))
  builder.uniform(uniformName, 0.5f)
  val pixels = rasterize(builder.makeShader(), RASTER)
  return pixels[(RASTER * RASTER / 2 + RASTER / 2) * 4].toInt() and 0xFF
}
