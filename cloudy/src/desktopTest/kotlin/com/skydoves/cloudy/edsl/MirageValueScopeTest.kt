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
import com.skydoves.cloudy.edsl.MirageDiagnosticCode.EMPTY_BLOCK
import com.skydoves.cloudy.edsl.MirageDiagnosticCode.VALUE_OUT_OF_SCOPE
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

/** Values used outside the block or function that they belong to, and blocks without an effect. */
internal class MirageValueScopeTest :
  FunSpec({

    fun build(body: (xy: Float2) -> Half4): String =
      MirageShader.generate("scope", ::EmptyUniforms) { xy -> body(xy) }.sksl

    fun fails(code: MirageDiagnosticCode, inMessage: String, body: (xy: Float2) -> Half4) {
      val ex = shouldThrow<MirageShaderException> { build(body) }
      ex.code shouldBe code
      ex.message shouldContain inMessage
    }

    test("a shader function that uses xy of the shader fails") {
      fails(
        VALUE_OUT_OF_SCOPE,
        "shader function 'warp' uses 'xy', which belongs to the shader body",
      ) { xy ->
        val warp by shaderFunction(Float1, Float1) { v -> v + xy.x }
        half4(half(warp(float1(0f))))
      }
    }

    test("a shader function that uses a parameter of the function around it fails") {
      fails(
        VALUE_OUT_OF_SCOPE,
        "shader function 'inner' uses 'p0', which belongs to shader function 'outer'",
      ) {
        val outer by shaderFunction(Float1, Float1) { a ->
          val inner by shaderFunction(Float1, Float1) { b -> a + b }
          inner(a)
        }
        half4(half(outer(it.x)))
      }
    }

    test("a shader function that reads a local of the shader fails") {
      fails(VALUE_OUT_OF_SCOPE, "shader function 'warp' uses 'offset'") { xy ->
        var offset by local(xy.x)
        val warp by shaderFunction(Float1, Float1) { v -> v + offset }
        half4(half(warp(xy.y)))
      }
    }

    test("a shader function that writes a local of the shader fails") {
      fails(VALUE_OUT_OF_SCOPE, "shader function 'warp' uses 'offset'") { xy ->
        var offset by local(xy.x)
        val warp by shaderFunction(Float1, Float1) { v ->
          offset = v
          v
        }
        half4(half(warp(xy.y)))
      }
    }

    test("a local declared in an If fails outside of it") {
      fails(VALUE_OUT_OF_SCOPE, "'inner'") { xy ->
        var total by local(xy.x)
        var kept = xy.x
        If(xy.x greaterThan 1f) {
          var inner by local(xy.y)
          inner = inner + 1f
          total = inner
          kept = inner
        }
        half4(half(kept))
      }
    }

    test("the index of a loop fails outside of it") {
      fails(VALUE_OUT_OF_SCOPE, "the index of a loop") { xy ->
        var sum by local(xy.x)
        var kept = xy.x
        loop(count = float1(2f), maxIterations = 2) { i ->
          sum = sum + i
          kept = i
        }
        half4(half(kept + sum))
      }
    }

    test("the value of a branch in a loop fails outside of it") {
      fails(VALUE_OUT_OF_SCOPE, "the value of a branch") { xy ->
        var sum by local(xy.x)
        var kept = xy.x
        loop(count = float1(2f), maxIterations = 2) { i ->
          kept = branch(i greaterThan 1f) { xy.x } Else { xy.y }
          sum = sum + kept
        }
        half4(half(kept))
      }
    }

    test("a value read in a block and used after it fails only when the local changed") {
      fun body(changes: Boolean): (Float2) -> Half4 = { xy ->
        var v by local(xy.x)
        var sum by local(xy.y)
        var kept = xy.x
        If(xy.x greaterThan 1f) {
          kept = v
          sum = sum + 1f
        }
        if (changes) v = float1(0f)
        half4(half(kept + sum))
      }
      build(body(changes = false))
      fails(VALUE_OUT_OF_SCOPE, "'v'", body(changes = true))
    }

    test("a value kept from another shader fails") {
      lateinit var xyOfOther: Float2
      lateinit var localOfOther: Float1
      build { xy ->
        var v by local(xy.x)
        xyOfOther = xy
        localOfOther = v
        half4(half(v))
      }
      fails(VALUE_OUT_OF_SCOPE, "'xy'") { half4(half(xyOfOther.x)) }
      fails(VALUE_OUT_OF_SCOPE, "'v'") { xy ->
        var v by local(xy.x)
        half4(half(v + localOfOther))
      }
    }

    test("an If that only assigns to a Kotlin variable fails") {
      fails(EMPTY_BLOCK, "'If'") { xy ->
        var c = xy
        If(xy.x greaterThan 16f) { c = xy * 2f }
        half4(half(c.x))
      }
    }

    test("a read kept from a block that failed fails") {
      fails(VALUE_OUT_OF_SCOPE, "'v'") { xy ->
        var v by local(xy.x)
        lateinit var kept: Float1
        runCatching {
          If(xy.x greaterThan 16f) {
            kept = v
            error("after the read")
          }
        }
        half4(half(kept))
      }
    }

    test("an If that writes only to its own values fails") {
      fails(EMPTY_BLOCK, "'If'") { xy ->
        var c = xy.x
        If(xy.x greaterThan 16f) {
          var inside by local(float1(1f))
          inside = inside + 1f
          c = xy.y
        }
        half4(half(c))
      }
      fails(EMPTY_BLOCK, "'If'") { xy ->
        If(xy.x greaterThan 16f) { branch(xy.y greaterThan 1f) { xy.x } Else { xy.y } }
        half4(half(xy.x))
      }
    }

    test("a block that only has a guard works") {
      build { xy ->
        If(xy.x greaterThan 16f) { guard(xy.y greaterThan 16f) { half4(0f) } }
        loop(count = float1(2f), maxIterations = 2) { i ->
          guard(xy.y greaterThan i) { half4(0f) }
        }
        half4(half(xy.x))
      }
    }

    test("a block that writes to an outer local only in its Else works") {
      build { xy ->
        var v by local(xy.x)
        If(xy.x greaterThan 16f) {
          branch(xy.y greaterThan 1f) { xy.x } Else {
            v = xy.y
            xy.y
          }
        }
        half4(half(v))
      } shouldContain "= xy.y;"
    }

    test("a shader function of another shader, or of a block that failed, fails") {
      lateinit var ofOther: Float1
      build { xy ->
        val twice by shaderFunction(Float1, Float1) { v -> v * 2f }
        ofOther = twice(float1(1f))
        half4(half(ofOther + xy.x))
      }
      fails(VALUE_OUT_OF_SCOPE, "shader function 'twice'") { half4(half(ofOther)) }
      fails(VALUE_OUT_OF_SCOPE, "shader function 'twice'") {
        val twice by shaderFunction(Float1, Float1) { v -> v * 3f }
        half4(half(twice(float1(1f)) + ofOther))
      }
      fails(VALUE_OUT_OF_SCOPE, "shader function 'halved'") { xy ->
        lateinit var kept: Float1
        runCatching {
          If(xy.x greaterThan 16f) {
            val halved by shaderFunction(Float1, Float1) { v -> v * 0.5f }
            kept = halved(float1(1f))
            error("after the call")
          }
        }
        half4(half(kept))
      }
    }

    test("a local of another shader cannot be read or written") {
      lateinit var other: ShaderLocal<Float1>
      build { xy ->
        other = local(xy.x)
        half4(half(xy.y))
      }
      fails(VALUE_OUT_OF_SCOPE, "'v'") { xy ->
        var own by local(xy.x)
        val v by other
        half4(half(own + v))
      }
      fails(VALUE_OUT_OF_SCOPE, "'v'") { xy ->
        var own by local(xy.x)
        var v by other
        v = own
        half4(half(own))
      }
    }

    test("a loop that only reads fails") {
      fails(EMPTY_BLOCK, "'loop'") { xy ->
        var v by local(xy.x)
        loop(count = float1(2f), maxIterations = 2) { v + it }
        half4(half(v))
      }
    }

    test("a local is copied only when it changes before the last use") {
      build { xy ->
        var v by local(xy.x)
        val old = v
        v = v + 1f
        half4(half(v)) + half4(half(old))
      } shouldContain "float _v1 = _v0;"
      build { xy ->
        var v by local(xy.x)
        val old = v
        val sum = half4(half(old + v))
        sum
      } shouldNotContain "_v1"
      build { xy ->
        var v by local(xy.x)
        v = v + 1f
        var sum by local(v * 2f)
        v = v + 1f
        sum = sum + v
        half4(half(sum))
      } shouldNotContain "_v2"
    }

    test("a shader function that copies a local can be declared again on every call") {
      build { xy ->
        fun twice(v: Float1): Float1 {
          val grow by shaderFunction(Float1, Float1) { a ->
            var x by local(a)
            val old = x
            x = x * 2f
            old + x
          }
          return grow(v)
        }
        half4(half(twice(twice(xy.x))))
      } shouldContain "float grow"
    }
  })
