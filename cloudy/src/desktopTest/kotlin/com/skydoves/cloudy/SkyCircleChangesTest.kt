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
package com.skydoves.cloudy

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.internal.Picture
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import kotlin.math.abs

private const val PART = 60

/** The skies that are there, and those with a glass inside that shows the next sky. */
private data class Parts(val skies: Set<Int>, val glasses: Set<Int>) {
  val all = skies.map { "sky $it" } + glasses.map { "glass $it" }

  fun without(index: Int): Parts {
    val glass = index - skies.size
    return if (glass < 0) copy(skies = skies - index) else copy(glasses = glasses - glass)
  }
}

private fun full(count: Int) = Parts((0 until count).toSet(), (0 until count).toSet())

/**
 * Skies that show each other in a circle, of which parts come and go. A layer keeps its recording for a moment after
 * that, so a glass must not show a sky live as soon as the circle seems open: the process would end.
 */
internal class SkyCircleChangesTest :
  FunSpec({
    fun check(count: Int, layered: Boolean, steps: List<Parts>, framesBetween: Int) {
      var parts by mutableStateOf(steps.first())
      var gray by mutableIntStateOf(60)
      var unseen by mutableIntStateOf(0)
      val name = "$count skies, layered=$layered, $framesBetween frames between $steps"
      val shown = withScene(content = { Circle(count, layered, parts, gray) }) {
        for (step in steps) {
          parts = step
          // Not with the last one: a circle that ends must not need another change to notice it.
          if (step !== steps.last()) gray += 10
          pump(framesBetween)
        }
        pump(20)
        withClue(name) {
          wantsFrame shouldBe false
          if (parts != full(count)) {
            unseen++
            wantsFrame shouldBe false
          }
        }
        levels(count, pump(1))
      }
      val fresh = withScene(content = { Circle(count, layered, steps.last(), gray) }) {
        levels(count, pump(20))
      }
      withClue("$name shows $shown instead of $fresh") {
        shown.zip(fresh).maxOf { (a, b) -> abs(a - b) } shouldBeLessThanOrEqual 2
      }
    }

    test("same-version recapture publishes one picture across changed scales only") {
      val source = Sky()
      var checked = false
      withScene(content = {
        val layer = rememberGraphicsLayer()
        Box(Modifier.fillMaxSize().sky(source))
        Canvas(Modifier.size(48.dp)) {
          if (!checked) {
            with(source.snapshots) {
              layer.record { drawRect(Color.Black) }
              val scales = listOf(1, 2, 4)
              val before = scales.map { checkNotNull(obtain(layer, 1L, it)) }
              layer.record { drawRect(Color.White) }
              // Fill another slot after the color change so this scale alone already matches.
              val unchanged = checkNotNull(obtain(layer, 1L, 3))
              val next = Picture(source, 999L, emptyMap())
              var calls = 0
              captureAgain(layer, 1L) {
                calls++
                next
              }
              calls shouldBe 1
              (picture === next) shouldBe true
              (obtain(layer, 1L, 3) === unchanged) shouldBe true
              val after = scales.map { checkNotNull(obtain(layer, 1L, it)) }
              for (i in scales.indices) {
                (after[i] !== before[i]) shouldBe true
                (after[i].picture === next) shouldBe true
              }
              captureAgain(layer, 1L) { error("identical pixels") }
              scales.forEachIndexed { i, scale ->
                (obtain(layer, 1L, scale) === after[i]) shouldBe
                  true
              }
              checked = true
            }
          }
        }
      }) { pump(3) }
      checked shouldBe true
    }

    for (count in 2..3) {
      for (layered in listOf(false, true)) {
        test("parts of a circle of $count skies come and go, layered=$layered") {
          val full = full(count)
          for (first in full.all.indices) {
            for (second in full.all.indices) {
              val steps = listOf(full.without(first), full, full.without(second), full)
              for (last in 3..4) check(count, layered, steps.take(last), framesBetween = 3)
            }
          }
        }
      }
    }
  })

@Composable
private fun Circle(count: Int, layered: Boolean, parts: Parts, gray: Int) {
  val skies = List(count) { rememberSky() }
  val layer = if (layered) Modifier.graphicsLayer() else Modifier
  Box(Modifier.fillMaxSize()) {
    for (i in 0 until count) {
      val next = (i + 1) % count
      Box(Modifier.fillMaxSize().then(if (i in parts.skies) Modifier.sky(skies[i]) else Modifier)) {
        Canvas(Modifier.offset(y = (PART * i).dp).size(PART.dp)) {
          val level = (gray + 40 * i) / 255f
          drawRect(Color(level, level, level))
        }
        if (i in parts.glasses) {
          Box(
            Modifier.offset(
              (PART / 2).dp,
              (PART * next).dp,
            ).size((PART / 2).dp, PART.dp).then(layer)
              .cloudy(sky = skies[next], radius = 4.dp, tint = Color.Red.copy(alpha = 0.25f)),
          )
        }
      }
    }
  }
}

/** The green of each sky and of the glass over it. */
private fun levels(count: Int, pixels: ByteArray): List<Int> = (0 until count).flatMap { i ->
  listOf(PART / 6, PART * 3 / 4).map { x ->
    pixels[((PART * i + PART / 2) * SURFACE + x) * 4 + 1].toInt() and 0xFF
  }
}
