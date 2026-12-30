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
import com.skydoves.cloudy.ImageFilterShader
import com.skydoves.cloudy.MirageShader
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Shaders may be built on several threads at once, and inside one another. */
internal class MirageConcurrentTraceTest :
  FunSpec({

    fun shifted(steps: Int, whileTracing: () -> Unit = {}): ImageFilterShader<EmptyUniforms> =
      MirageShader.imageFilter("shifted", ::EmptyUniforms) { content, xy ->
        var p by local(xy)
        whileTracing()
        repeat(steps) { p = p + float2(1f, 0f) }
        content.eval(p)
      }

    fun <T> onAnotherThread(block: () -> T): T {
      val executor = Executors.newSingleThreadExecutor()
      return try {
        executor.submit(Callable(block)).get(30, TimeUnit.SECONDS)
      } finally {
        executor.shutdownNow()
      }
    }

    test("a shader built on another thread during a trace leaves both sources intact") {
      lateinit var inner: ImageFilterShader<EmptyUniforms>
      val outer = shifted(steps = 2) { inner = onAnotherThread { shifted(steps = 5) } }

      outer.agsl shouldBe shifted(steps = 2).agsl
      inner.agsl shouldBe shifted(steps = 5).agsl
    }

    test("many threads building shaders at once all succeed") {
      val expected = List(8) { shifted(it).agsl }
      val pool = Executors.newFixedThreadPool(4)
      try {
        val built = pool.invokeAll(List(800) { i -> Callable { shifted(i % 8).agsl } })
        built.forEachIndexed { i, source -> source.get() shouldBe expected[i % 8] }
      } finally {
        pool.shutdownNow()
      }
    }

    test("a shader built inside another's body leaves both sources intact") {
      lateinit var inner: ImageFilterShader<EmptyUniforms>
      val outer = shifted(steps = 2) { inner = shifted(steps = 5) }

      outer.agsl shouldBe shifted(steps = 2).agsl
      inner.agsl shouldBe shifted(steps = 5).agsl
    }

    test("a body that fails inside another's body leaves the outer one intact") {
      val outer = shifted(steps = 2) {
        shouldThrow<IllegalStateException> { shifted(steps = 5) { error("inner") } }
      }
      outer.agsl shouldBe shifted(steps = 2).agsl
    }

    test("a shader cannot use a value of the body around it") {
      val ex = shouldThrow<MirageShaderException> {
        MirageShader.imageFilter("outer", ::EmptyUniforms) { content, outerXy ->
          MirageShader.imageFilter("inner", ::EmptyUniforms) { inside, _ -> inside.eval(outerXy) }
          content.eval(outerXy)
        }
      }
      ex.code shouldBe MirageDiagnosticCode.VALUE_OUT_OF_SCOPE
    }

    test("an intrinsic on a thread without a trace fails with INTRINSIC_OUTSIDE_BODY") {
      lateinit var code: MirageDiagnosticCode
      shifted(1) {
        code = onAnotherThread {
          shouldThrow<MirageShaderException> { local(float1(0f)) }.code
        }
      }
      code shouldBe MirageDiagnosticCode.INTRINSIC_OUTSIDE_BODY
    }
  })
