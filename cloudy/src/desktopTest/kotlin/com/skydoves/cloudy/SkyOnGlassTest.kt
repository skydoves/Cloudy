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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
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

    // Boxes inside each other, each as the letter of its own sky and the one of the sky that it shows. One that
    // starts with a bar is a layer.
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

    // Without a blur, no effect layer brings the change to the recording that shows a capture.
    for (boxes in listOf("A- BA CB", "A- BA -A CB", "A- -A BA CB", "A- BA CA -C")) {
      test("each glass without a blur follows in the same frame, $boxes") {
        var gray by mutableIntStateOf(100)
        withScene({ Nested(boxes.split(' '), radius = 0.dp) { Gray(gray) } }) {
          pump(5)
          for (now in listOf(140, 180, 220)) {
            gray = now
            pump(1).shouldShow("the innermost glass", 100, 100, now * 0.75f * 0.75f)
            pump(5)
            wantsFrame shouldBe false
          }
        }
      }
    }

    // A glass that is drawn for several skies shows a capture in one of them and the layer in another.
    for (boxes in listOf("A- -A |BA -B", "A- B- |-B", "A- B- -B |-B")) {
      test("skies inside each other come to rest, $boxes") {
        var gray by mutableIntStateOf(100)
        withScene({ Nested(boxes.split(' ')) { Gray(gray) } }) {
          pump(10)
          wantsFrame shouldBe false
          gray = 200
          pump(10)
          wantsFrame shouldBe false
        }
      }
    }

    // The outer glass is a layer in the recording of the screen, which then contains the inner one too.
    for (steps in listOf(
      listOf("A- -- -A B-", "A- |-A -A B-"),
      listOf("A- -- -A |-A", "A- |-A -A |-A"),
      listOf("A- -- -A B-", "A- |-A -A B-", "A- |-- -A B-"),
      listOf("A- -A -A B-", "A- |-A -A B-", "A- -A -A B-"),
    )) {
      test("a glass around another one of the same sky comes and goes, $steps") {
        var boxes by mutableStateOf(steps.first())
        withScene({ Nested(boxes.split(' ')) { Gray(200) } }) {
          for (step in steps) {
            boxes = step
            pump(10).shouldShow("the inner glass of $step", 100, 100, 200 * 0.75f)
            wantsFrame shouldBe false
          }
        }
      }
    }

    // Two layers draw only once in a frame, so the inner glass does not see that its sky contains it now.
    for (steps in listOf(
      listOf("A- B- -A -B", "A- B- ||-A -B"),
      listOf("B- A- -A -B", "B- A- ||-A -B"),
    )) {
      test("a glass around one of another sky gets into two layers, $steps") {
        var boxes by mutableStateOf(steps.first())
        withScene({ Nested(boxes.split(' ')) { Gray(200) } }) {
          for (step in steps + steps) {
            boxes = step
            pump(10).shouldShow("the inner glass of $step", 100, 100, 200 * 0.75f * 0.75f)
            wantsFrame shouldBe false
          }
        }
      }
    }

    test("the sky of a glass below a layer moves out of that layer") {
      var isAround by mutableStateOf(false)
      withScene({
        val sky = rememberSky()
        Box(Modifier.fillMaxSize().then(if (isAround) Modifier.sky(sky) else Modifier)) {
          Gray(200)
          Box(
            Modifier.fillMaxSize().clipToBounds().then(
              if (isAround) Modifier else Modifier.sky(sky),
            ),
          ) {
            Gray(100)
            Box(Modifier.fillMaxSize().glassOf(sky))
          }
        }
      }) {
        for (step in listOf(false, true, false, true)) {
          isAround = step
          pump(10).shouldShow("the glass", 100, 100, 100 * 0.75f)
          wantsFrame shouldBe false
        }
      }
    }

    test(
      "a glass shows its sky in each frame while another one closes and opens the circle of both",
    ) {
      var hasBar by mutableStateOf(true)
      var hasGlass by mutableStateOf(true)
      withScene({
        val screen = rememberSky()
        val card = rememberSky()
        Box(Modifier.fillMaxSize().sky(screen)) {
          Gray(200)
          Box(
            Modifier.size(
              100.dp,
            ).sky(card).then(if (hasGlass) Modifier.glassOf(screen) else Modifier),
          )
          if (hasBar) Box(Modifier.offset(60.dp, 60.dp).size(100.dp).glassOf(card))
        }
      }) {
        fun showsScreen(name: String) =
          repeat(6) { pump(1).shouldShow("$name, frame $it", 30, 30, 200 * 0.75f) }
        pump(10)
        for (step in listOf(false, true, false)) {
          hasBar = step
          showsScreen("with the bar: $step")
        }
        hasBar = true
        pump(10)
        hasBar = false
        hasGlass = false
        pump(10)
        hasGlass = true
        showsScreen("it comes back without the bar")
        wantsFrame shouldBe false
      }
    }

    test("a glass around its own sky is in the recording of the screen from the start") {
      withScene({
        val screen = rememberSky()
        val card = rememberSky()
        Box(Modifier.fillMaxSize().sky(screen)) {
          Gray(200)
          Box(Modifier.fillMaxSize().glassOf(card).sky(card)) {
            Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black.copy(alpha = 0.5f)) }
          }
          Box(Modifier.size(100.dp).glassOf(screen))
        }
      }) {
        // The half black content darkens once as the backdrop of the card, and once in front of it.
        val onCard = 200 * 0.5f * 0.75f * 0.5f
        val shown = pump(10)
        shown.shouldShow("the card", 200, 200, onCard)
        shown.shouldShow("the glass that shows the screen", 50, 50, onCard * 0.75f)
      }
    }

    test("a glass below a layer stays in the sky in between, which another glass shows") {
      withScene({
        val screen = rememberSky()
        val inside = rememberSky()
        Box(Modifier.fillMaxSize().sky(screen)) {
          Gray(200)
          Box(Modifier.fillMaxSize().glassOf(screen)) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
              Box(Modifier.fillMaxSize().sky(inside)) {
                Gray(80)
                Box(Modifier.fillMaxSize().glassOf(screen, radius = 0.dp))
              }
            }
            Box(Modifier.size(100.dp).glassOf(inside))
          }
        }
      }) {
        val shown = pump(10)
        shown.shouldShow("the glass below a layer", 200, 200, 200 * 0.75f)
        shown.shouldShow("the glass that shows it", 50, 50, 200 * 0.75f * 0.75f)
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

private fun Modifier.glassOf(sky: Sky, radius: Dp = 4.dp) =
  cloudy(sky = sky, radius = radius, tint = Color.Red.copy(alpha = 0.25f))

@Composable
private fun Gray(level: Int) =
  Canvas(Modifier.fillMaxSize()) { drawRect(Color(level, level, level)) }

/** The [boxes] inside each other, the first one with [content]. */
@Composable
private fun Nested(boxes: List<String>, radius: Dp = 4.dp, content: @Composable () -> Unit) {
  val skies = List(3) { rememberSky() }
  fun of(name: Char) = skies.getOrNull(name - 'A')

  @Composable
  fun Show(index: Int) {
    val (own, shown) = boxes[index].trimStart('|').map(::of)
    var modifier = Modifier.padding((10 * index).dp).fillMaxSize()
    repeat(boxes[index].count { it == '|' }) { modifier = modifier.graphicsLayer() }
    if (own != null) modifier = modifier.sky(own)
    if (shown != null) modifier = modifier.glassOf(shown, radius)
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
