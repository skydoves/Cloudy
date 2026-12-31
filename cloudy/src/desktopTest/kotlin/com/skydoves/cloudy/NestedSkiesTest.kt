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
import androidx.compose.foundation.background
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
     */
    fun check(vararg steps: List<Part>, circle: Boolean, framesBetween: Int) {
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
        withClue("draws a change that is not on the screen") { wantsFrame shouldBe circle }
        pump(5)
        gray += 40
        pump(20)
        repeat(10) {
          withClue("comes to rest") { wantsFrame shouldBe false }
          pump(1)
        }
        pump(1)
      }
      if (circle) return
      val fresh = withScene(content) { pump(30) }
      shown.indices.maxOf { abs((shown[it].toInt() and 0xFF) - (fresh[it].toInt() and 0xFF)) }
        .shouldBeLessThanOrEqual(3)
    }

    fun check(name: String, vararg steps: List<Part>, circle: Boolean = true) = test(name) {
      for (frames in 1..4) {
        withClue("$frames frames between") {
          check(*steps, circle = circle, framesBetween = frames)
        }
      }
    }

    fun shows(sky: Char, other: Char) = part(part(glass = other), sky = sky)

    for (hideFirst in listOf(true, false)) {
      for (removeSource in listOf(false, true)) {
        for (otherGlass in listOf(false, true)) {
          val order = "first=$hideFirst remove=$removeSource other=$otherGlass"
          test("return over white, $order") {
            val a = shows('A', 'B')
            val b = shows('B', 'A')
            var parts by mutableStateOf(listOf(a, b))
            var unseen by mutableIntStateOf(0)
            var gray by mutableIntStateOf(60)
            withScene(content = {
              Box(Modifier.fillMaxSize().background(Color.White)) { Boxes(parts, gray) }
            }) {
              val first = pump(20)
              val empty = if (removeSource) part() else part(sky = if (hideFirst) 'B' else 'A')
              parts = if (hideFirst) {
                listOf(a.copy(hidden = true), empty)
              } else {
                listOf(empty, b.copy(hidden = true))
              }
              if (otherGlass) {
                val hiddenParts = parts
                parts = hiddenParts + shows('C', if (hideFirst) 'B' else 'A')
                pump(15)
                parts = hiddenParts
              }
              val hidden = pump(20)
              first.contentEquals(hidden) shouldBe false
              wantsFrame shouldBe false
              val requests = (1..20).count {
                unseen++
                wantsFrame.also { pump(4) }
              }
              parts = listOf(a, b)
              val restored = pump(20)
              hidden.contentEquals(restored) shouldBe false
              val late = pump(80)
              wantsFrame shouldBe false
              unseen++
              wantsFrame shouldBe true
              val wake = pump(20)
              wantsFrame shouldBe false
              gray = 100
              val changed = pump(20)
              gray = 60
              val returned = pump(20)
              for (image in listOf(first, restored, late, wake, changed, returned)) {
                (3 until image.size step 4).all { image[it].toInt() == -1 } shouldBe true
              }
              wake.contentEquals(late) shouldBe true
              requests shouldBe 0
              first.contentEquals(restored) shouldBe true
              restored.contentEquals(late) shouldBe true
              wake.contentEquals(changed) shouldBe false
              wake.contentEquals(returned) shouldBe true
              wantsFrame shouldBe false
            }
          }
        }
      }
    }

    test("a layered child sees its own sky on the first capture and comes to rest") {
      val outer = Sky()
      val inner = Sky()
      var color by mutableStateOf(Color.Green)
      val full = Modifier.fillMaxSize()
      withScene(content = {
        Box(full.sky(outer)) {
          Box(full.sky(inner).background(color).cloudy(inner, 3.dp)) {
            Box(
              full.graphicsLayer().drawBehind { drawRect(Color.Black) }
                .cloudy(inner, 2.dp, tint = Color.Blue.copy(alpha = .25f)),
            )
          }
        }
      }) {
        fun center(bytes: ByteArray) =
          (0..2).map { bytes[4 * (SURFACE * (SURFACE / 2) + SURFACE / 2) + it].toInt() and 255 }
        val first = pump(24)
        center(first) shouldBe listOf(0, 191, 64)
        wantsFrame shouldBe false
        first.contentEquals(pump(40)) shouldBe true
        wantsFrame shouldBe false
        color = Color.Red
        inner.invalidate()
        center(pump(24)) shouldBe listOf(191, 0, 64)
        wantsFrame shouldBe false
      }
    }

    test("a circle and a larger one that contains it come to rest") {
      val (a, b, c) = List(3) { Sky() }
      var gray by mutableIntStateOf(60)
      var inner by mutableStateOf(true)
      val full = Modifier.fillMaxSize()
      fun Modifier.shows(sky: Sky) = cloudy(sky, 2.dp, tint = Color.Blue.copy(alpha = .12f))
      withScene(content = {
        Box(full.sky(a).drawBehind { drawRect(Color(gray, gray, gray)) }) {
          Box(Modifier.size(100.dp).shows(b))
          Box(full.sky(b).shows(c)) {
            if (inner) Box(Modifier.size(150.dp).sky(c).shows(b))
            Box(Modifier.size(80.dp).shows(a))
          }
        }
      }) {
        for (now in listOf(60, 200)) {
          gray = now
          pump(30)
          wantsFrame shouldBe false
        }
        inner = false
        pump(30)
        wantsFrame shouldBe false
        (c in b.circle?.skies.orEmpty()) shouldBe false
      }
    }

    test("overlapping circles through one sky stay still and follow real changes") {
      val a = Sky()
      val branches = listOf(Sky(), Sky())
      var unseen by mutableIntStateOf(0)
      var show by mutableStateOf(true)
      var color by mutableStateOf(Color.Red)
      val full = Modifier.fillMaxSize()
      withScene(content = {
        Box(full.sky(a).drawBehind { drawRect(color) }) {
          if (show) {
            for (sky in branches) {
              repeat(2) { Box(full.cloudy(sky, 2.dp, tint = Color.Blue.copy(alpha = .12f))) }
            }
          }
        }
        for (sky in branches) {
          Box(full.sky(sky).background(Color.Black)) {
            repeat(2) { Box(full.cloudy(a, 2.dp, tint = Color.Green.copy(alpha = .12f))) }
          }
        }
      }) {
        val first = pump(20)
        repeat(4) {
          unseen++
          first.contentEquals(pump(20)) shouldBe true
          wantsFrame shouldBe false
        }
        color = Color.Yellow
        val changed = pump(20)
        first.contentEquals(changed) shouldBe false
        show = false
        pump(20)
        (branches + a).all { it.circle == null } shouldBe true
        show = true
        changed.contentEquals(pump(20)) shouldBe true
        wantsFrame shouldBe false
      }
      (branches + a).all { it.sources.isEmpty() && !it.frameDriver.hasOverlays } shouldBe true
    }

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
    fun onCard(layered: Boolean) =
      listOf(part(part(part(glass = 'B', layered = layered), sky = 'B', glass = 'A'), sky = 'A'))
    check("a glass on a card leaves its layer", onCard(true), onCard(false), circle = false)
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

    test("a glass does not keep the skies that were around it before") {
      val outer = Sky()
      val between = mutableListOf<WeakReference<Sky>>()
      var step by mutableIntStateOf(0)
      val content = @Composable {
        Box(Modifier.fillMaxSize().sky(outer)) {
          val sky = remember(step) { Sky().also { between += WeakReference(it) } }
          Box(Modifier.graphicsLayer().fillMaxSize().sky(sky)) {
            Box(Modifier.size(30.dp).cloudy(sky = outer, radius = 4.dp))
          }
        }
      }
      withScene(content) {
        repeat(10) {
          step++
          pump(4)
        }
        repeat(50) {
          if (between.count { it.get() != null } > 1) {
            System.gc()
            Thread.sleep(20)
          }
        }
        between.size shouldBe 11
        between.count { it.get() != null } shouldBe 1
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
