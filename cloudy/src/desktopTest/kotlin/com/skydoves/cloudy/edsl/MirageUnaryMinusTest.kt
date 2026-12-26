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
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

private const val RASTER = 32

/**
 * A minus sign in front of an operand that already prints one must not fuse into the `--` decrement
 * operator: on a mutable local or a parameter that still compiles, and silently changes the value.
 */
internal class MirageUnaryMinusTest :
  FunSpec({

    test("negating twice renders the original value on a mutable local") {
      render { xy ->
        var v by local(xy.x * RAMP)
        v = v + 0f
        -(-v)
      }.contentEquals(render { xy -> xy.x * RAMP }) shouldBe true
    }

    test("negating a parameter twice renders the original value") {
      render { xy ->
        (-(-xy)).x * RAMP
      }.contentEquals(render { xy -> xy.x * RAMP }) shouldBe true
    }

    test("negating a negative literal compiles and renders its absolute value") {
      render { _ -> -float1(-0.5f) }.contentEquals(render { _ -> float1(0.5f) }) shouldBe true
    }
  })

private const val RAMP = 1f / RASTER

private fun render(value: (Float2) -> Float1): ByteArray {
  val shader = MirageShader.generate("unaryMinus", ::EmptyUniforms) { xy ->
    half4(half3(float3(value(xy))), half(1f))
  }
  val source = MirageCompiler.compile(shader, Dialect.Sksl).source
  source.substringAfter("half4 main(") shouldNotContain "--"
  return rasterize(RuntimeShaderBuilder(RuntimeEffect.makeForShader(source)).makeShader(), RASTER)
}
