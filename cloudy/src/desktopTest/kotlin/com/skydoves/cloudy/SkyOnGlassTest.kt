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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe

/**
 * What a card shows that is a glass of the screen and also a sky for the glasses on it. Each glass leaves three
 * quarters of the green below it, so the expected values do not come from another drawing.
 */
internal class SkyOnGlassTest :
  FunSpec({
    fun ByteArray.green(x: Int, y: Int) = this[(y * SURFACE + x) * 4 + 1].toInt() and 0xFF

    fun ByteArray.shouldShow(name: String, x: Int, y: Int, green: Float) =
      withClue("$name at $x, $y") {
        green(x, y) shouldBeInRange
          (green.toInt() - 2)..(green.toInt() + 2)
      }

    for (layered in listOf(false, true)) {
      test("a card and the glass on it follow the screen in the same frame, layered=$layered") {
        var gray by mutableIntStateOf(100)
        withScene({ Card(gray, layered) }) {
          pump(5)
          for (now in listOf(140, 180, 220)) {
            gray = now
            val first = pump(1)
            first.shouldShow("the screen", 5, 5, now.toFloat())
            first.shouldShow("the card", 40, 40, now * 0.75f)
            first.shouldShow("the glass on it", 100, 100, now * 0.75f * 0.75f)
            pump(5)
            wantsFrame shouldBe false
          }
          val last = pump(1)
          last.shouldShow("the card at rest", 40, 40, 220 * 0.75f)
          last.shouldShow("the glass at rest", 100, 100, 220 * 0.75f * 0.75f)
        }
      }
    }

    // Boxes inside each other, each as the letter of its own sky and the one of the sky that it shows.
    for (boxes in listOf("A- BA CB", "A- B- CA -C", "A- B- CA -B")) {
      test("each glass is on the screen once and in the same frame, $boxes") {
        var gray by mutableIntStateOf(100)
        withScene({ Nested(boxes.split(' ')) { Gray(gray) } }) {
          pump(5)
          for (now in listOf(140, 180, 220)) {
            gray = now
            pump(1).shouldShow("the glass on a glass", 100, 100, now * 0.75f * 0.75f)
            pump(5)
            wantsFrame shouldBe false
          }
          pump(1).shouldShow("the glass at rest", 100, 100, 220 * 0.75f * 0.75f)
        }
      }
    }

    test("a card in a circle with the screen is not left a change behind") {
      var gray by mutableIntStateOf(100)
      withScene({ Card(gray, layered = false, besideCard = true) }) {
        pump(5)
        for (now in listOf(140, 180, 220)) {
          gray = now
          pump(10).shouldShow("the card", 40, 40, now * 0.75f)
        }
      }
    }

    test("a glass shows a sky in another one after the density changed") {
      var density by mutableFloatStateOf(1f)
      var gray by mutableIntStateOf(100)
      withScene({
        val outer = rememberSky()
        val inner = rememberSky()
        CompositionLocalProvider(LocalDensity provides Density(density)) {
          Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().sky(outer)) {
              Gray(gray)
              Box(Modifier.size(60.dp).sky(inner)) {
                Gray(gray)
                Box(Modifier.size(50.dp).glassOf(outer))
              }
            }
            Box(Modifier.size(60.dp).glassOf(inner))
          }
        }
      }) {
        pump(5).shouldShow("both glasses", 25, 25, 100 * 0.75f * 0.75f)
        density = 2f
        pump(5).shouldShow("both glasses, twice as large", 75, 75, 100 * 0.75f * 0.75f)
        gray = 200
        pump(5).shouldShow("both glasses after another change", 75, 75, 200 * 0.75f * 0.75f)
      }
    }
  })

private fun Modifier.glassOf(sky: Sky) =
  cloudy(sky = sky, radius = 4.dp, tint = Color.Red.copy(alpha = 0.25f))

@Composable
private fun Gray(level: Int) =
  Canvas(Modifier.fillMaxSize()) { drawRect(Color(level, level, level)) }

/** The [boxes] inside each other, the first one with [content]. */
@Composable
private fun Nested(boxes: List<String>, content: @Composable () -> Unit) {
  val skies = List(3) { rememberSky() }
  fun of(name: Char) = skies.getOrNull(name - 'A')

  @Composable
  fun Show(index: Int) {
    val (own, shown) = boxes[index].map(::of)
    var modifier = Modifier.padding((10 * index).dp).fillMaxSize()
    if (own != null) modifier = modifier.sky(own)
    if (shown != null) modifier = modifier.glassOf(shown)
    Box(modifier) {
      if (index == 0) content()
      if (index < boxes.lastIndex) Show(index + 1)
    }
  }
  Show(0)
}

/** A card on a screen. With [besideCard], the screen also has a glass that shows the card. */
@Composable
private fun Card(gray: Int, layered: Boolean, besideCard: Boolean = false) {
  val screen = rememberSky()
  val card = rememberSky()
  Box(Modifier.fillMaxSize().sky(screen)) {
    Gray(gray)
    if (besideCard) Box(Modifier.offset(180.dp, 180.dp).size(50.dp).glassOf(card))
    Box(Modifier.offset(20.dp, 20.dp).size(120.dp).sky(card).glassOf(screen)) {
      val layer = if (layered) Modifier.graphicsLayer() else Modifier
      Box(Modifier.offset(60.dp, 60.dp).size(50.dp).then(layer).glassOf(card))
    }
  }
}
