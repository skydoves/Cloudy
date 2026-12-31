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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import java.lang.ref.WeakReference
import kotlin.math.abs

/** A box with a gray square and the boxes [inside] it. It may record a [sky], and show another as a [glass]. */
private data class Part(
  val sky: Char?,
  val glass: Char?,
  val layered: Boolean,
  val hidden: Boolean,
  val inside: List<Part>,
)

private fun part(
  vararg inside: Part,
  sky: Char? = null,
  glass: Char? = null,
  layered: Boolean = false,
  hidden: Boolean = false,
) = Part(sky, glass, layered, hidden, inside.toList())

/**
 * Skies and glasses inside each other. A layer that contains itself ends the process, so a test that fails takes
 * all of them with it.
 */
internal class NestedSkiesTest :
  FunSpec({
    /**
     * Shows [steps] one after another. In the end only a change that is on the screen may take a frame, unless
     * skies still show each other in a [circle]. Then it has to look as if there had been no other steps.
     * A scene that never [rests] only has to live.
     */
    fun check(vararg steps: List<Part>, circle: Boolean, rests: Boolean, framesBetween: Int) {
      var parts by mutableStateOf(steps.first())
      var gray by mutableIntStateOf(60)
      var unseen by mutableIntStateOf(0)
      val content = @Composable { Boxes(parts, gray) }
      val shown = withScene(content) {
        for (step in steps) {
          parts = step
          // Not with the last one: a glass that has to notice what it changed must not need another change for it.
          if (step !== steps.last()) gray += 10
          pump(framesBetween)
        }
        pump(20)
        unseen++
        if (rests) {
          withClue("draws a change that is not on the screen") { wantsFrame shouldBe circle }
        }
        pump(5)
        gray += 40
        pump(20)
        repeat(10) {
          if (rests) withClue("comes to rest") { wantsFrame shouldBe false }
          pump(1)
        }
        pump(1)
      }
      if (circle || !rests) return
      val fresh = withScene(content) { pump(30) }
      shown.indices.maxOf { abs((shown[it].toInt() and 0xFF) - (fresh[it].toInt() and 0xFF)) }
        .shouldBeLessThanOrEqual(3)
    }

    fun check(
      name: String,
      vararg steps: List<Part>,
      circle: Boolean = true,
      rests: Boolean = true,
    ) = test(name) {
      for (frames in 1..4) {
        withClue("$frames frames between") {
          check(*steps, circle = circle, rests = rests, framesBetween = frames)
        }
      }
    }

    fun shows(sky: Char, other: Char) = part(part(glass = other), sky = sky)

    check(
      "a glass is captured with a sky between it and its own",
      listOf(
        part(part(part(sky = 'A', glass = 'B'), sky = 'B', glass = 'C'), sky = 'C', glass = 'B'),
      ),
    )

    check(
      "the content of a glass shows the sky that the glass is in",
      listOf(part(part(part(part(glass = 'C'), sky = 'C', glass = 'B'), sky = 'A'), sky = 'B')),
      circle = false,
      // The middle sky is recorded several times in a frame, and each of them asks for another capture.
      rests = false,
    )

    check(
      "a glass shows the sky of a glass around it, two skies further out",
      listOf(
        part(
          part(part(part(glass = 'C'), sky = 'A', glass = 'C'), sky = 'C', glass = 'B'),
          sky = 'B',
        ),
      ),
      circle = false,
    )

    // The step comes twice where the content also changes with it.
    val showsAToo = shows('B', 'A')
    val twoInside = listOf(
      part(part(part(glass = 'B'), glass = 'A', layered = true), sky = 'A'),
      showsAToo,
    )
    check(
      "two glasses inside each other swap their skies",
      listOf(part(part(part(glass = 'A'), glass = 'B', layered = true), sky = 'A'), showsAToo),
      twoInside,
      twoInside,
    )

    fun around(glass: Char?, layered: Boolean = false) = listOf(
      part(
        part(
          part(part(glass = 'B', layered = true), layered = true),
          glass = glass,
          layered = layered,
        ),
        sky = 'A',
      ),
      showsAToo,
    )
    check("the glass around another one goes", around('A'), around(null))
    check("the glass around another one shows another sky", around('A'), around('C'))
    check("the glass around another one gets a layer", around('A'), around('A', layered = true))
    check(
      "a glass comes around another one",
      listOf(showsAToo, part(part(part(glass = 'B', layered = true)), sky = 'A')),
      listOf(showsAToo, part(part(part(glass = 'B', layered = true), glass = 'A'), sky = 'A')),
      listOf(showsAToo, part(part(part(glass = 'B', layered = true), glass = 'A'), sky = 'A')),
      circle = false,
    )

    check(
      "the content of a glass below a layer shows a sky that shows this one",
      listOf(
        part(part(part(glass = 'B'), glass = 'A', layered = true), sky = 'A'),
        part(sky = 'B', glass = 'A'),
      ),
    )

    val showsA = part(part(glass = 'A', layered = true), sky = 'B')
    check(
      "a layer comes between a glass and its sky, with a glass inside",
      listOf(
        showsA,
        part(part(part(glass = 'A', layered = true), glass = 'B'), sky = 'A'),
      ),
      listOf(
        showsA,
        part(part(part(glass = 'B', layered = true), glass = 'A', layered = true), sky = 'A'),
      ),
    )

    check(
      "one of two boxes that show each other records another sky",
      listOf(shows('A', 'B'), shows('B', 'A')),
      listOf(shows('C', 'B'), shows('B', 'C')),
    )

    check(
      "one of two boxes that show each other records a sky that nothing shows",
      listOf(shows('A', 'B'), shows('B', 'A')),
      listOf(shows('C', 'B'), shows('B', 'A')),
      circle = false,
    )

    check(
      "a sky inside a sky shows a third one that shows it",
      listOf(
        part(part(part(glass = 'A'), part(glass = 'C'), sky = 'B'), sky = 'A'),
        shows('C', 'B'),
      ),
    )

    val hidden = part(part(), sky = 'A', hidden = true)
    check(
      "a glass leaves while its sky is hidden, and the other shows that sky",
      listOf(shows('A', 'B'), part(part(), sky = 'B')),
      listOf(shows('A', 'B').copy(hidden = true), part(part(), sky = 'B')),
      listOf(hidden, part(part(), sky = 'B')),
      listOf(hidden, part(part(), sky = 'B')),
      listOf(hidden, shows('B', 'A')),
      listOf(hidden.copy(hidden = false), shows('B', 'A')),
      circle = false,
    )

    check(
      "one of two boxes that show each other stops to record while the other is hidden",
      listOf(part(), part(sky = 'B')),
      listOf(part(part(sky = 'A', glass = 'B')), part(sky = 'B', glass = 'A')),
      listOf(part(part(sky = 'A', glass = 'B')), part(sky = 'B', glass = 'A')),
      listOf(part(part(sky = 'A', glass = 'B'), hidden = true), part(glass = 'A')),
      listOf(part(part(sky = 'A', glass = 'B'), hidden = true), part(glass = 'A')),
      listOf(part(part(sky = 'A', glass = 'B')), part(glass = 'A')),
      circle = false,
    )

    check(
      "a sky leaves a circle that two others stay in for a while",
      listOf(
        part(part(glass = 'B'), part(glass = 'C'), sky = 'A'),
        shows('B', 'A'),
        part(sky = 'C'),
      ),
      listOf(part(part(glass = 'B'), part(), sky = 'A'), shows('B', 'A'), part()),
      listOf(part(part(), part()), part(part()), part(sky = 'C')),
      circle = false,
    )

    test("a screen that is gone is not kept in memory by its sky") {
      class Screen(val color: Color)

      val sky = Sky()
      var gone: WeakReference<Screen>? = null
      var isOpen by mutableStateOf(true)
      val content = @Composable {
        if (isOpen) {
          val screen = remember { Screen(Color.Blue).also { gone = WeakReference(it) } }
          Box(Modifier.fillMaxSize().sky(sky).drawBehind { drawRect(screen.color) }) {
            Box(Modifier.size(30.dp).cloudy(sky = sky, radius = 4.dp))
          }
        }
        Box(Modifier.size(30.dp).cloudy(sky = sky, radius = 4.dp))
      }
      withScene(content) {
        pump(5)
        gone?.get().shouldNotBeNull()
        isOpen = false
        pump(5)
        repeat(50) {
          if (gone?.get() != null) {
            System.gc()
            Thread.sleep(20)
          }
        }
        gone?.get() shouldBe null
      }
    }
  })

@Composable
private fun Boxes(parts: List<Part>, gray: Int) {
  val skies = List(3) { rememberSky() }
  fun of(name: Char) = skies[name - 'A']

  @Composable
  fun Show(part: Part, index: Int) {
    val hidden = part.hidden
    var modifier = Modifier.offset((14 * index).dp, (9 * index).dp).size((SURFACE - 40).dp)
      .drawWithContent { if (!hidden) drawContent() }
    if (part.layered) modifier = modifier.graphicsLayer()
    if (part.sky != null) modifier = modifier.sky(of(part.sky))
    if (part.glass != null) {
      modifier =
        modifier.cloudy(sky = of(part.glass), radius = 4.dp, tint = Color.Red.copy(alpha = 0.25f))
    }
    Box(modifier) {
      Canvas(Modifier.offset((20 * index).dp).size(60.dp)) {
        val level = (gray + 40 * index) / 255f
        drawRect(Color(level, level, level))
      }
      part.inside.forEachIndexed { i, inside -> key(i) { Show(inside, i + 1) } }
    }
  }
  Box(Modifier.fillMaxSize()) {
    parts.forEachIndexed { i, part -> key(i) { Show(part, i) } }
  }
}
