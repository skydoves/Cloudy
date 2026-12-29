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

package com.skydoves.cloudy

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.corpus.ShaderCase
import com.skydoves.cloudy.corpus.renderWithSkiko
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.KernelCache
import com.skydoves.cloudy.edsl.LoopIndex
import com.skydoves.cloudy.edsl.MirageDiagnosticCode
import com.skydoves.cloudy.edsl.MirageShaderException
import com.skydoves.cloudy.edsl.ShaderType
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.eval
import com.skydoves.cloudy.edsl.float1
import com.skydoves.cloudy.edsl.floor
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mirageDensity
import com.skydoves.cloudy.edsl.mirageResolution
import com.skydoves.cloudy.edsl.mirageTime
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.r
import com.skydoves.cloudy.edsl.shaderFunction
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.internal.Dialect
import com.skydoves.cloudy.internal.MirageCompiler
import com.skydoves.cloudy.internal.MiragePipelineBuilder
import com.skydoves.cloudy.internal.MirageProgramCache
import com.skydoves.cloudy.internal.Stage
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.random.Random

/** Shaders written as one lambda. The shader corpus covers what the bodies draw. */
internal class ShaderScopeTest :
  FunSpec({

    fun drawn(modifier: Modifier): ByteArray = renderScene {
      Box(Modifier.size(SURFACE.dp).then(modifier)) { Stripes() }
    }

    test("a lambda draws the picture of a shader with a uniforms class") {
      val untouched = drawn(Modifier)
      val cell = 9.dp
      val pairs = listOf(
        Modifier.mirage { filter(CellsWithClass) { cell(cell.value) } } to
          Modifier.mirage { imageFilter { cells(uniform(cell)) } },
        Modifier.mirage { filter(MaskedWithClass) { mask(MASK) } } to
          Modifier.mirage {
            imageFilter {
              val mask = texture { MASK }
              content(xy) * mask(xy).r
            }
          },
        Modifier.mirage(MirageClock.Fixed(0.4f)) { overlay(PulseWithClass, BlendMode.Plus) } to
          Modifier.mirage(MirageClock.Fixed(0.4f)) {
            overlay(BlendMode.Plus) { half4(mirageTime * xy.x / resolution.x) }
          },
      )
      for ((expected, actual) in pairs) {
        val picture = drawn(expected)
        picture.contentEquals(untouched) shouldBe false
        drawn(actual).contentEquals(picture) shouldBe true
      }
    }

    test("a state in a uniform draws again without a recomposition or a program") {
      var amount by mutableFloatStateOf(1f)
      var compositions = 0
      withScene({
        compositions++
        Box(Modifier.size(SURFACE.dp).mirage { imageFilter { content(xy) * uniform { amount } } }) {
          Stripes()
        }
      }) {
        val before = pump(2)
        val programs = MirageProgramCache.size
        for (step in 1..20) {
          amount = 1f - step / 40f
          pump(1)
        }
        pump(1).contentEquals(before) shouldBe false
        compositions shouldBe 1
        MirageProgramCache.size shouldBe programs
      }
    }

    test("a number of the composition needs no program for each value") {
      val withUniform =
        programsFor { number -> imageFilter { content(xy) * uniform(number) * 0.91f } }
      val without = programsFor { number -> imageFilter { content(xy) * number * 0.92f } }
      withUniform shouldBe 1
      without shouldBe 2
    }

    test("a recomposition that changes nothing leaves the modifier equal") {
      var other by mutableIntStateOf(0)
      var amount by mutableFloatStateOf(1f)
      val modifiers = mutableListOf<Modifier>()
      withScene({
        other.toString()
        modifiers += Modifier.dimmed { amount }
      }) {
        repeat(3) {
          other++
          pump(1)
        }
      }
      modifiers.size shouldBeGreaterThan 1
      modifiers.distinct().size shouldBe 1
    }

    test("filters are equal when their bodies and the sources of their values are") {
      val amount = { 0.5f }
      dim(amount) shouldBe dim(amount)
      dim(amount) shouldNotBe dim { 0.5f }
      fixed(0.5f) shouldBe fixed(0.5f)
      fixed(0.5f) shouldNotBe fixed(0.6f)
      // Equal references to equal objects read different objects.
      dim(Holder(0.5f)::value) shouldNotBe dim(Holder(0.5f)::value)
      val matrix = { ColorMatrix() }
      MirageShader.colorFilter(matrix) { src } shouldBe MirageShader.colorFilter(matrix) { src }
      MirageShader.colorFilter(matrix) { src } shouldNotBe MirageShader.colorFilter { src }
    }

    test("one filter on two nodes and twice in a pipeline keeps its values apart") {
      val half = dim { 0.5f }
      drawn(Modifier.mirage { filter(half) }.mirage { filter(half) }) shouldBe
        drawn(
          Modifier.mirage {
            filter(dim { 0.5f })
            filter(half)
          },
        )
    }

    test("a color matrix belongs to the filter") {
      val filter = MirageShader.colorFilter({ ColorMatrix() }) { src }
      val stage = MiragePipelineBuilder().apply {
        filter(filter)
      }.stages.single() as Stage.ProgramFilter
      stage.shader.colorMatrix.shouldNotBeNull()
    }

    context("a value of another body is an error, also when the body around it is known") {
      lateinit var number: Float1
      lateinit var array: ShaderArray
      lateinit var image: ShaderTexture
      lateinit var position: Float2
      // Each one is the first uniform of its body, as in the bodies below.
      MirageShader.imageFilter {
        position = xy
        number = uniform { 0.8f }
        content(xy)
      }
      MirageShader.imageFilter { content(xy).also { array = uniformArray(3) { FloatArray(3) } } }
      MirageShader.imageFilter { content(xy).also { image = texture { null } } }

      // Each body is the one of a correct shader, apart from the value that it takes.
      val bodies = mapOf<String, Pair<ImageFilterScope.() -> Half4, ImageFilterScope.() -> Half4>>(
        "number" to Pair(
          { uniform { 0.1f }.let { content(xy) * it } },
          { uniform { 0.1f }.let { content(xy) * number } },
        ),
        "element" to Pair(
          { uniformArray(3) { FloatArray(3) }.let { content(xy) * it[1] } },
          { uniformArray(3) { FloatArray(3) }.let { content(xy) * array[1] } },
        ),
        "element in a loop" to Pair(
          { summed(uniformArray(3) { FloatArray(3) }) { own, i -> own[i] } },
          { summed(uniformArray(3) { FloatArray(3) }) { _, i -> array[i] } },
        ),
        "image" to Pair(
          { texture { null }.let { content(xy) * it(xy).r } },
          { texture { null }.let { content(xy) * image(xy).r } },
        ),
        "position" to Pair({ content(xy) }, { content(position) }),
      )
      for ((name, pair) in bodies) {
        test(name) {
          val (correct, mistaken) = pair
          MirageShader.imageFilter(correct)
          val written = KernelCache.written
          MirageShader.imageFilter(correct)
          KernelCache.written shouldBe written
          shouldThrow<MirageShaderException> { MirageShader.imageFilter(mistaken) }.code shouldBe
            MirageDiagnosticCode.VALUE_OUT_OF_SCOPE
        }
      }
    }

    test("a value outside of the bodies stays a constant in every other shader") {
      fun changing(number: Float) = MirageShader.imageFilter {
        half4(content(xy).rgb * (if (number == 1f) HALF else float1(number)), 1f)
      }
      changing(0.3f)
      changing(1f).red() shouldBe 124
      MirageShader.imageFilter { half4(content(xy).rgb * HALF * 0.97f, 1f) }.red() shouldBe 120
    }

    test("bodies on many threads draw their own numbers") {
      val threads = Executors.newFixedThreadPool(8)
      try {
        val drawn = (0 until 400).map { i ->
          threads.submit(
            Callable {
              val number = (i % 20) / 20f
              val filter = MirageShader.imageFilter { half4(HALF * number, HALF * 0.5f, 0f, 1f) }
              number to filter
            },
          )
        }.map { it.get() }
        for ((number, filter) in drawn) {
          kotlin.math.abs(filter.red() - number * 0.5f * 255f) shouldBeLessThanOr 1f
        }
      } finally {
        threads.shutdown()
      }
    }

    test("a number that a shader cannot contain does not stop the app") {
      fun divided(width: Float) = MirageShader.imageFilter { content(xy) * (xy.x / width) }
      divided(0f).red()
      divided(255f).red() shouldBe divided(255f).red()
      MirageShader.imageFilter { content(xy) * Float.NaN }.red()
      MirageShader.imageFilter { content(xy) * (1f / 0f) }.red()
      MirageShader.imageFilter { content(xy / float2(0f, 1f)) }.red()
    }

    test("a divisor that is zero in any way does not stop the app") {
      val divisors = listOf<ImageFilterScope.(Float) -> Float1>(
        { length(float2(it, it)) },
        { length(resolution * it) },
        { max(resolution.x * it, 0f) },
        { select(xy.x lessThan 3f, it, 0f) },
        { float1(it).let { zero -> zero + abs(zero) } },
        { (xy / float2(abs(xy.y * it), 1f)).y },
        {
          val divided by shaderFunction(Float1, Float1) { x -> x / sqrt(x * it) }
          divided(xy.x) + 1f
        },
      )
      for (divisor in divisors) {
        MirageShader.imageFilter {
          content(xy) * (xy.x / divisor(0f))
        }.red()
      }

      for (seed in 0 until 500) {
        val random = Random(seed)
        withClue("seed $seed") {
          MirageShader.imageFilter { content(xy) * (xy.x / randomNumber(random, depth = 4)) }.red()
        }
      }
    }

    test("an unrolled blur stays below the uniforms that each Android device allows") {
      for (taps in listOf(9, 55, 81, 220)) {
        withClue("$taps taps") {
          blur(taps, spread = 1f).vectors() shouldBe 1
          blur(taps, spread = 2f).vectors() shouldBeLessThan 224
        }
      }
    }

    test("a blur whose numbers change is compiled twice") {
      blur(taps = 30, spread = 1f)
      val written = KernelCache.written
      for (step in 2..40) blur(taps = 30, spread = step * 0.37f)
      KernelCache.written shouldBe written + 1
    }

    test("a body with more uniforms than each device allows logs it") {
      val printed = ByteArrayOutputStream()
      val console = System.out
      System.setOut(PrintStream(printed))
      try {
        blur(taps = 230, spread = 1f)
        blur(taps = 230, spread = 2f)
        for (size in listOf(221, 222)) {
          MirageShader.imageFilter {
            val weights = uniformArray(size) { FloatArray(size) }
            content(xy) * (weights[0] + weights[size - 1])
          }
        }
      } finally {
        System.setOut(console)
      }
      printed.toString().let {
        it shouldContain "needs 230 uniform vectors"
        it shouldNotContain "needs 221 uniform vectors"
        it shouldContain "needs 222 uniform vectors"
      }
    }

    test("Skia does not get to know a divisor whose reciprocal is too small for a GPU") {
      // Bodies of one shape share what they learned about a number, so each one is another shape.
      fun divided(by: Float, shape: Int) = MirageShader.imageFilter {
        var x = xy.x
        repeat(shape) { x = abs(x) }
        content(xy) * (1f + x / by)
      }
      divided(by = 8.6e37f, shape = 11).vectors() shouldBe 1
      divided(by = Float.MAX_VALUE, shape = 12).vectors() shouldBe 1
      divided(by = -1e38f, shape = 13).vectors() shouldBe 1
      divided(by = 1e6f, shape = 14).vectors() shouldBe 0
      MirageShader.imageFilter { content(xy) * (float1(3e-38f) * 0.2f) }.vectors() shouldBe 1
      MirageShader.imageFilter { content(xy) * exp(float1(-88f)) }.vectors() shouldBe 1
      MirageShader.imageFilter { content(xy) * exp(-xy.x) * 0.2f }.vectors() shouldBe 0
    }

    test("a sum of zeros is found without following each path") {
      MirageShader.imageFilter {
        var v = float2(0f, 0f)
        repeat(40) { v += v }
        content(xy / v)
      }.red()
    }

    test("the cache keeps only names, types and places of a body") {
      val image = ImageBitmap(1, 1)
      val screen = ByteArray(1000)
      val body: ImageFilterScope.() -> Half4 = {
        val weights = uniformArray(2) { FloatArray(2) { screen.size * 0.5f } }
        val picture = texture { image }
        var shade by local(uniform { screen.size * 0.977f })
        If(lessThan(xy.x, 1f)) { shade = weights[1] }
        content(xy) * shade + picture(xy)
      }
      val kept = MirageShader.imageFilter(body).shape.parts.map { it::class }.toSet()
      kept shouldBe setOf(String::class, Int::class, ShaderType::class)
    }

    test("the source of a body is written once") {
      dim { 0.5f }
      val written = KernelCache.written
      repeat(20) { dim { it / 20f } }
      KernelCache.written shouldBe written
    }

    test("another animated shader starts at the time 0") {
      var second by mutableStateOf(false)
      withScene({
        val now = second
        Box(
          Modifier.size(SURFACE.dp).mirage {
            if (now) {
              overlay { half4(0f, mirageTime * 0.5f, 0f, 1f) }
            } else {
              overlay { half4(mirageTime * 0.5f, 0f, 0f, 1f) }
            }
          },
        )
      }) {
        (pump(100)[0].toInt() and 0xFF) shouldBeGreaterThan 100
        second = true
        (pump(3)[1].toInt() and 0xFF) shouldBeLessThan 20
      }
    }

    test("another number in a body does not start the clock again") {
      var number by mutableFloatStateOf(1f)
      withScene({
        val now = number
        Box(
          Modifier.size(SURFACE.dp).mirage {
            overlay { half4(half3(mirageTime * 0.5f), 1f) * now }
          },
        )
      }) {
        val before = pump(100)[0].toInt() and 0xFF
        before shouldBeGreaterThan 100
        number = 0.99f
        (pump(3)[0].toInt() and 0xFF) shouldBeGreaterThan before - 10
      }
    }

    test("another blend mode starts the clock again") {
      val shader = MirageShader.generate("clock", ::ClockUniforms) {
        half4(mirageTime * 0.5f, 0f, 0f, 1f)
      }
      var mode by mutableStateOf(BlendMode.SrcOver)
      withScene({
        val now = mode
        Box(Modifier.size(SURFACE.dp).mirage { overlay(shader, now) })
      }) {
        (pump(100)[0].toInt() and 0xFF) shouldBeGreaterThan 100
        mode = BlendMode.Src
        (pump(3)[0].toInt() and 0xFF) shouldBeLessThan 20
      }
    }

    test("a filter is a texture of cloudy, and follows a state and the composition") {
      var state by mutableFloatStateOf(1f)
      var number by mutableFloatStateOf(1f)
      withScene({
        val now = number
        BackdropScene { sky ->
          val filter = MirageShader.imageFilter { half4(uniform { state }, uniform(now), 0f, 1f) }
          Box(Modifier.size(CARD_W.dp, CARD_H.dp).cloudy(sky, texture = filter))
        }
      }) {
        fun ScenePump.color() = pump(2).let { p ->
          (0..1).map {
            p[cardByteIndex(5, 5) + it].toInt() and
              0xFF
          }
        }
        color() shouldBe listOf(255, 255)
        state = 0f
        color() shouldBe listOf(0, 255)
        number = 0f
        color() shouldBe listOf(0, 0)
      }
    }
  })

private class ClockUniforms : ShaderUniforms()

/** Ends in a division by a variable, like most blurs. */
private fun blur(taps: Int, spread: Float) = MirageShader.imageFilter {
  var sum by local(half4(0f))
  var weights by local(float1(0f))
  for (i in 0 until taps) {
    val weight = 1f / (1f + i * spread)
    sum += content(xy + float2(i * 0.3f * spread, i * 0.2f * spread)) * weight
    weights += weight
  }
  sum / weights
}

/** How many vectors the uniforms of this shader take in OpenGL ES, which gives one to each element of an array. */
private fun MirageFilter.vectors(): Int =
  MirageCompiler.compile(shader, Dialect.Sksl).schema.entries.sumOf {
    it.glslType.substringAfter('[', "1").removeSuffix("]").toInt()
  }

private data class Holder(var value: Float)

private val HALF = float1(0.5f)

private val MASK = ImageBitmap(SURFACE, SURFACE).also { image ->
  Canvas(image).drawRect(0f, 0f, SURFACE / 2f, SURFACE + 0f, Paint().apply { color = Color.White })
}

private fun dim(amount: () -> Float) = MirageShader.imageFilter { content(xy) * uniform(amount) }

private fun Modifier.dimmed(amount: () -> Float) = mirage { filter(dim(amount)) }

private fun fixed(amount: Float) = MirageShader.imageFilter { content(xy) * uniform(amount) }

private fun ImageFilterScope.cells(side: Float1): Half4 = content((floor(xy / side) + 0.5f) * side)

private fun ImageFilterScope.summed(
  own: ShaderArray,
  element: (ShaderArray, LoopIndex) -> Float1,
): Half4 {
  var sum by local(float1(0f))
  loop(count = float1(3f), maxIterations = 3) { i -> sum = sum + element(own, i) }
  return content(xy) * sum
}

/** A number of a shader in which zeros are frequent. */
private fun ImageFilterScope.randomNumber(random: Random, depth: Int): Float1 {
  fun part() = randomNumber(random, depth - 1)
  return when (if (depth == 0) random.nextInt(5) else random.nextInt(18)) {
    0, 1 -> float1(0f)
    2 -> float1(listOf(0.4f, 1f, -1f).random(random))
    3 -> xy.x
    4 -> uniform { 2f }
    5 -> part() + part()
    6 -> part() - part()
    7, 8, 9 -> part() * part()
    10 -> length(float2(part(), part()))
    11 -> max(part(), part())
    12 -> clamp(part(), 0f, 1f)
    13 -> mix(part(), part(), part())
    14 -> select(xy.y lessThan 3f, part(), part())
    15 -> floor(abs(part()))
    16 -> sin(sqrt(abs(part())))
    else -> part() / part()
  }
}

private infix fun Float.shouldBeLessThanOr(limit: Float) = (this <= limit) shouldBe true

/** The red of the pixel in the last column of the corpus image, where the content has 248. */
private fun MirageFilter.red(): Int = renderWithSkiko(
  ShaderCase("", shader, emptySet(), { _, _ ->
    error("")
  }, binding),
)(31, 0) shr 16 and
  0xFF

/** How many programs [filter] compiles for 40 numbers, each from a new composition. */
private fun programsFor(filter: MirageScope.(Float) -> Unit): Int {
  var number by mutableFloatStateOf(0.05f)
  val before = MirageProgramCache.size
  withScene({
    val now = number
    Box(Modifier.size(SURFACE.dp).mirage { filter(now) }) { Stripes() }
  }) {
    for (step in 1..40) {
      number = step / 40f
      pump(1)
    }
  }
  return MirageProgramCache.size - before
}

private class CellClassUniforms : ShaderUniforms() {
  val cell by uniform(11f)
}

private val CellsWithClass = MirageShader.imageFilter("cells", ::CellClassUniforms) { content, xy ->
  val side = cell * mirageDensity
  content.eval((floor(xy / side) + 0.5f) * side)
}

private class MaskClassUniforms : ShaderUniforms() {
  val mask by texture()
}

private val MaskedWithClass = MirageShader.imageFilter("masked", ::MaskClassUniforms) {
    content,
    xy,
  ->
  content.eval(xy) * mask.eval(xy).r
}

private class NoClassUniforms : ShaderUniforms()

private val PulseWithClass = MirageShader.generate("pulse", ::NoClassUniforms) { xy ->
  half4(mirageTime * xy.x / mirageResolution.x)
}
