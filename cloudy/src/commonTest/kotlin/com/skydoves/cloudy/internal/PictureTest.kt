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
package com.skydoves.cloudy.internal

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What a [Picture] tells about the pictures inside it, without any drawing. */
internal class PictureTest {

  private fun picture(source: Any, number: Long, vararg inside: Pair<Any, Shown>) =
    Picture(source, number, mapOf(*inside).without(source))

  @Test
  fun aChangeDeepInsideMakesAnotherPicture() {
    fun nested(number: Long) =
      picture("c", 1, "glass b" to Shown(picture("b", 1, "glass a" to Shown(picture("a", number)))))
    assertEquals(nested(1), nested(1))
    assertNotEquals(nested(1), nested(2))
  }

  @Test
  fun theOrderInWhichOverlaysCameDoesNotMatter() {
    val one = "one" to Shown(picture("a", 1))
    val two = "two" to Shown(picture("a", 2))
    assertEquals(picture("b", 1, one, two), picture("b", 1, two, one))
  }

  @Test
  fun itsOwnPictureIsNoNewsForASky() {
    fun seenByA(number: Long) =
      picture("b", 1, "glass a" to Shown(picture("a", number), form = number)).without("a")
    assertEquals(seenByA(1), seenByA(2))
    // But whether there is one at all is.
    assertNotEquals(seenByA(1), picture("b", 1).without("a"))
  }

  @Test
  fun returningUniformsAreIndependentOfTheSourceVersion() {
    fun projected(version: Long, uniform: Int) = picture(
      "b",
      1,
      "glass a" to Shown(picture("a", version), form = uniform, independentForm = true),
    ).without("a")
    assertEquals(projected(1, 6), projected(2, 6))
    assertNotEquals(projected(2, 6), projected(2, 7))
    assertEquals(null, projected(2, 7).inside.getValue("glass a").picture)
  }

  @Test
  fun aPictureWithoutTheSourceStaysTheSame() {
    val picture = picture("a", 1, "glass b" to Shown(picture("b", 1)))
    assertSame(picture, picture.without("c"))
  }

  /**
   * Skies and overlays in any arrangement, also in circles, with overlays that are slow or fast. A sky
   * captures when an overlay in it shows something else than in its last capture, and never otherwise. That
   * has to end, and every overlay has to show the last changes then.
   */
  private class World(val random: Random, skyCount: Int) {
    inner class Glass(val of: Int, val slow: Boolean) {
      var shown: Shown? = null
      var coming: Picture? = null
    }

    val skies = List(skyCount) { "sky $it" }
    val numbers = LongArray(skyCount) { 1 }
    val captures = arrayOfNulls<Picture>(skyCount)

    /** The glasses in the backdrop of each sky, which show other skies. */
    val inside = List(skyCount) { sky ->
      List(random.nextInt(0, 4)) {
        Glass((sky + random.nextInt(1, skyCount)) % skyCount, random.nextBoolean())
      }
    }
    val outside = List(skyCount) { Glass(it, random.nextBoolean()) }
    val glasses get() = inside.flatten() + outside
    var work = 0

    fun now(sky: Int) = Picture(
      skies[sky],
      numbers[sky],
      inside[sky].filter {
        it.shown != null
      }.associate { it as Any to it.shown!! }.without(skies[sky]),
    )

    /** One thing that can happen now, or `false` when everything is at rest. */
    fun step(): Boolean {
      val steps = mutableListOf<() -> Unit>()
      for (sky in skies.indices) {
        val now = now(sky)
        if (captures[sky] != now) steps += { captures[sky] = now }
      }
      for (glass in glasses) {
        val newest = captures[glass.of] ?: continue
        val coming = glass.coming
        when {
          coming != null -> steps += {
            glass.shown = Shown(coming)
            glass.coming = null
          }

          glass.shown?.picture != newest ->
            if (glass.slow) {
              steps += { glass.coming = newest }
            } else {
              steps +=
                { glass.shown = Shown(newest) }
            }
        }
      }
      if (steps.isEmpty()) return false
      work++
      steps.random(random)()
      return true
    }

    /** The number of [sky] that can be seen in [picture], on every way there that passes no sky twice. */
    fun assertNewest(picture: Picture, path: List<Any>) {
      val sky = skies.indexOf(picture.source)
      assertEquals(numbers[sky], picture.number, "$path shows an old ${picture.source}")
      for (glass in inside[sky]) {
        if (skies[glass.of] in path) continue
        val shown = picture.inside[glass]
        assertTrue(shown?.picture != null, "$path lacks a glass of ${skies[glass.of]}")
        assertNewest(shown.picture, path + skies[glass.of])
      }
    }
  }

  @Test
  fun everyArrangementComesToRestWithTheLastChanges() {
    repeat(3000) { seed ->
      val random = Random(seed)
      val world = World(random, skyCount = random.nextInt(2, 5))
      repeat(random.nextInt(1, 6)) {
        world.numbers[random.nextInt(world.skies.size)]++
        repeat(random.nextInt(0, 12)) { world.step() }
      }
      world.work = 0
      while (world.step()) assertTrue(world.work < 20_000, "seed $seed does not end")
      for (glass in world.outside) {
        val picture = glass.shown!!.picture!!
        world.assertNewest(picture, listOf(picture.source))
      }
    }
  }

  /**
   * [layers] skies, each with [glasses] glasses of the one before in its backdrop, and in a [circle] also of the
   * last one in the first. Returns how many pictures and glasses a full walk through the last capture meets, and
   * how long one round of changes takes for all of them.
   */
  private fun size(layers: Int, glasses: Int, circle: Boolean): String {
    val keys = List(layers) { layer -> List(glasses) { "glass $it in $layer" } }
    val skies = List(layers) { "sky $it" }
    val captures = arrayOfNulls<Picture>(layers)
    fun capture(layer: Int, number: Long) {
      val below = if (layer > 0) {
        layer - 1
      } else if (circle) {
        layers - 1
      } else {
        return run {
          captures[layer] = Picture(skies[layer], number, emptyMap())
        }
      }
      val shown = captures[below]?.let(::Shown) ?: Shown.Nothing
      val inside = keys[layer].associate { it as Any to shown }
      captures[layer] = Picture(skies[layer], number, inside.without(skies[layer]))
    }
    repeat(3) { for (layer in 0 until layers) capture(layer, 1) }

    var objects = 0
    val seen = mutableListOf<Picture>()
    fun walk(picture: Picture) {
      if (seen.any { it === picture }) return
      seen += picture
      objects++
      picture.inside.values.forEach { it.picture?.let(::walk) }
    }
    captures.forEach { walk(it!!) }

    var nanos = Long.MAX_VALUE
    repeat(200) { round ->
      val start = kotlin.time.TimeSource.Monotonic.markNow()
      for (layer in 0 until layers) {
        capture(layer, if (layer == 0) round + 2L else 1L)
        // Every glass of it looks whether it shows something else, and then its sky does.
        val before = captures[layer]!!
        repeat(glasses) { Shown(before) == Shown(captures[layer]) }
        capture(layer, if (layer == 0) round + 2L else 1L)
        assertEquals(before, captures[layer])
      }
      nanos = minOf(nanos, start.elapsedNow().inWholeNanoseconds)
    }
    return "SIZE layers=$layers glasses=$glasses circle=$circle " +
      "pictures=$objects micros=${nanos / 1000}"
  }

  @Test
  fun manyGlassesStaySmall() {
    for (circle in listOf(false, true)) {
      for (layers in 1..4) {
        for (glasses in listOf(1, 40, 200)) println(size(layers, glasses, circle && layers > 1))
      }
    }
  }
}
