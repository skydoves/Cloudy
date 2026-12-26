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
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.jetbrains.skia.RuntimeEffect
import kotlin.time.Duration.Companion.seconds

/** The size of the emitted source, and where a value that is used more than once is computed. */
internal class MirageSharedValuesTest :
  FunSpec({

    fun build(body: (content: ContentScope, xy: Float2) -> Half4): String {
      val shader = MirageShader.imageFilter("shared", ::EmptyUniforms) { content, xy ->
        body(content, xy)
      }
      RuntimeEffect.makeForShader(MirageCompiler.compile(shader, Dialect.Sksl).source).close()
      return shader.sksl
    }

    fun String.samples() = Regex("""content\.eval""").findAll(this).count()

    fun String.nesting(): Int {
      var depth = 0
      return maxOf { c ->
        if (c == '(') {
          depth++
        } else if (c == ')') {
          depth--
        }
        depth
      }
    }

    fun rotate(p: Float2): Float2 = float2(p.x * 0.8f - p.y * 0.6f, p.x * 0.6f + p.y * 0.8f)

    fun rotated(start: Float2, times: Int): Float2 {
      var p = start
      repeat(times) { p = rotate(p) }
      return p
    }

    val starts = mapOf<String, (ContentScope, Float2) -> Float2>(
      "xy" to { _, xy -> xy },
      "a local" to { _, xy ->
        var p by local(xy)
        p = p + 1f
        p
      },
      "a sample" to { content, xy -> float2(float1(content.eval(xy).r), xy.y) },
    )
    for ((name, start) in starts) {
      test("16 rotations of $name grow the source by a line or two each") {
        fun length(times: Int) = build { content, xy ->
          content.eval(rotated(start(content, xy), times))
        }.length

        val step = length(4) - length(3)
        step shouldBeLessThan 200
        length(16) shouldBeLessThan length(3) + 13 * (step + 10)
      }
    }

    test("16 rotations of a loop index stay small") {
      build { content, xy ->
        var sum by local(half4(0f))
        loop(count = float1(4f), maxIterations = 4) { i ->
          sum = sum + content.eval(rotated(xy + i, 16))
        }
        sum
      }.length shouldBeLessThan 5000
    }

    test(
      "a long chain of rotations with samples is built in a moment",
    ).config(timeout = 20.seconds) {
      build { content, xy ->
        var p = xy
        var sum by local(half4(0f))
        unroll(1000) {
          p = rotate(p)
          sum = sum + content.eval(p)
        }
        sum
      }.samples() shouldBe 1000
    }

    test("a sum of 128 samples is split for the parser of Skia") {
      val source = build { content, xy ->
        var sum = half4(0f)
        unroll(128) { i -> sum = sum + content.eval(xy + float2(i.toFloat(), 0f)) }
        sum * half(1f / 128f)
      }
      source.samples() shouldBe 128
      source.nesting() shouldBeLessThan 40
      source.length shouldBeLessThan 128 * 80
    }

    val nestings = mapOf<String, (Float1) -> Float1>(
      "sin" to { sin(it) },
      "a sign" to { -it },
      "a sum in a call" to { sin(it + 1f) },
      "select" to { select(it greaterThan 0.5f, it, float1(1f)) },
      "a sum on the right" to { float1(1f) - it },
    )
    for ((name, nest) in nestings) {
      test("the parser of Skia takes 60 nestings of $name in any block") {
        fun deep(v: Float1): Float1 {
          var result = v
          repeat(60) { result = nest(result) }
          return result
        }
        for (blocks in listOf(0, 3, 6)) {
          build { _, xy ->
            var out by local(xy.x)
            fun inside(level: Int) {
              when {
                level == blocks -> out = deep(out)
                level % 2 == 0 -> If(deep(xy.x) greaterThan 1f) { inside(level + 1) }
                else -> loop(count = float1(2f), maxIterations = 2) { inside(level + 1) }
              }
            }
            inside(0)
            guard(deep(out) greaterThan 1f) { half4(half(deep(out))) }
            half4(half(out))
          }
        }
      }
    }

    test("a value read before and after a write is computed twice") {
      build { _, xy ->
        var v by local(xy.x)
        val old = v
        val before = sin(old) * sin(old)
        v = v + 1f
        half4(half(before + sin(v)))
      } shouldBe """
        half4 main(float2 xy) {
            float _v0 = xy.x;
            float _v1 = _v0;
            _v0 = (_v0 + 1.0);
            float _t0 = sin(_v1);
            return half4(half(((_t0 * _t0) + sin(_v0))));
        }
      """.trimIndent()
    }

    test("a value is computed again after an Else block writes what it reads") {
      val source = build { _, xy ->
        var v by local(xy.x)
        var out by local(sin(v))
        If(xy.x greaterThan 1f) { out = xy.y } Else { v = v + 1f }
        out = out + sin(v)
        half4(half(out))
      }
      Regex("""sin\(_v\d+\)""").findAll(source).count() shouldBe 2
    }

    test("a sample that is used four times is read once, and two calls read twice") {
      build { content, xy ->
        val c = content.eval(xy)
        half4(c.rgb * c.a + c.rgb, c.a)
      }.samples() shouldBe 1
      build { content, xy -> content.eval(xy) + content.eval(xy) }.samples() shouldBe 2
    }

    test("a value goes to the innermost block that has all uses") {
      build { content, xy ->
        var c by local(half4(0f))
        If(xy.x greaterThan 1f) {
          val s = content.eval(xy)
          c = s + s
        }
        c
      } shouldBe """
        half4 main(float2 xy) {
            half4 _v0 = half4(0.0);
            if ((xy.x > 1.0)) {
                half4 _t0 = content.eval(xy);
                _v0 = (_t0 + _t0);
            }
            return _v0;
        }
      """.trimIndent()
    }

    test("what only a guard needs is computed in the guard") {
      build { content, xy ->
        val s = content.eval(xy)
        guard(xy.x greaterThan 1f) { s + s }
        half4(1f)
      } shouldBe """
        half4 main(float2 xy) {
            if ((xy.x > 1.0)) {
                half4 _t0 = content.eval(xy);
                return (_t0 + _t0);
            }
            return half4(1.0);
        }
      """.trimIndent()
    }

    test("the count of a loop is computed once") {
      val source = build { _, xy ->
        var v by local(float1(0f))
        loop(count = sin(xy.x), maxIterations = 4) { v = v + 1f }
        half4(half(v))
      }
      source shouldContain "float _t0 = sin(xy.x);"
      source shouldContain ">= _t0) break;"
    }

    test("a shader function that only a guard calls runs in the guard") {
      build { content, xy ->
        val tap by shaderFunction(Float2, Half4) { q -> content.eval(q) }
        guard(xy.x greaterThan 1f) { tap(xy * 0.5f) + tap(xy * 0.5f) }
        half4(1f)
      } shouldContain """
            if ((xy.x > 1.0)) {
                half4 _t0 = tap((xy * 0.5));
                return (_t0 + _t0);
            }
      """.trimIndent().prependIndent("    ")
    }

    test("a sample that does not change in a loop is read before the loop") {
      build { content, xy ->
        var c by local(half4(0f))
        val s = content.eval(xy)
        loop(count = float1(4f), maxIterations = 4) { i ->
          loop(count = float1(4f), maxIterations = 4) {
            c = c + s + content.eval(xy + i)
          }
        }
        c
      } shouldBe """
        half4 main(float2 xy) {
            half4 _v0 = half4(0.0);
            half4 _t0 = content.eval(xy);
            for (int _i1 = 0; _i1 < 4; _i1++) {
                float _v1 = float(_i1);
                if (_v1 >= 4.0) break;
                half4 _t1 = content.eval((xy + _v1));
                for (int _i2 = 0; _i2 < 4; _i2++) {
                    float _v2 = float(_i2);
                    if (_v2 >= 4.0) break;
                    _v0 = ((_v0 + _t0) + _t1);
                }
            }
            return _v0;
        }
      """.trimIndent()
    }
  })
