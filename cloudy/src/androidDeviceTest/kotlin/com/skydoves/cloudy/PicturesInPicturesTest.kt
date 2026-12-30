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

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.PixelCopy
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.LegacyBackdropBlurrer
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Overlays that show other overlays: one in another, slow and fast ones in one backdrop, and skies that show
 * each other. A number in black and white cells tells which state of the backdrop each of them shows.
 */
internal class PicturesInPicturesTest {
  private enum class Glass { Blur, Mark, Overlay }

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val copier = Handler(HandlerThread("copier").apply { start() }.looper)
  private var number by mutableIntStateOf(0)
  private var other by mutableIntStateOf(0)
  private var shown by mutableStateOf(true)
  private var frames = 0
  private var skies = listOf<Sky>()

  private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

  /** [value] in cells of three by four, repeated in [columns] and [rows]. */
  @Composable
  private fun Number(value: () -> Int, columns: Int, rows: Int = 1, layer: Boolean = false) =
    Canvas(
      Modifier.size(
        (COLUMN * columns).dp,
        (ROW * rows).dp,
      ).then(if (layer) Modifier.graphicsLayer() else Modifier),
    ) {
      val cell = CELL.dp.toPx()
      for (column in 0 until columns * rows) {
        for (bit in 0..11) {
          val x = (column % columns * 3 + bit % 3) * cell
          val y = (column / columns * 4 + bit / 3) * cell
          drawRect(
            if (value() shr bit and 1 ==
              1
            ) {
              Color.White
            } else {
              Color.Black
            },
            Offset(x, y),
            Size(cell, cell),
          )
        }
      }
    }

  private fun Modifier.at(column: Int, row: Int, columns: Int = 1, rows: Int = 1) =
    offset((COLUMN * column).dp, (ROW * row).dp).size((COLUMN * columns).dp, (ROW * rows).dp)

  private val red = Color.Red.copy(alpha = 0.25f)

  private fun Modifier.glass(glass: Glass, sky: Sky) = when (glass) {
    Glass.Blur -> cloudy(sky = sky, radius = 4.dp, tint = red, fallback = BlurFallback.CpuBlur)

    Glass.Overlay -> cloudy(
      sky = sky,
      radius = 4.dp,
      tint = red,
      fallback = BlurFallback.ColorOverlay(red),
    )

    Glass.Mark -> marked(sky)
  }

  /** The glass of each depth leaves out one column more, and the last one shows them all in one another. */
  @Composable
  private fun Nested(glasses: List<Glass>, layered: Boolean, depth: Int = glasses.size) {
    val layer = if (layered) Modifier.graphicsLayer() else Modifier
    if (depth == 0) return Number({ number }, glasses.size + 1, layer = layered)
    val sky = skies[depth - 1]
    Box(Modifier.at(0, 0, glasses.size + 1).sky(sky).then(layer)) {
      Nested(glasses, layered, depth - 1)
    }
    Box(Modifier.at(depth, 0, glasses.size + 1 - depth).then(layer).glass(glasses[depth - 1], sky))
  }

  /** A fast and a slow glass of one sky, and one below them that shows both. */
  @Composable
  private fun Mixed(outer: Glass, slow: Glass, layered: Boolean) {
    val layer = if (layered) Modifier.graphicsLayer() else Modifier
    Box(Modifier.at(0, 0, 3, 2).sky(skies[1])) {
      Box(Modifier.sky(skies[0])) { Number({ number }, 3, 2, layer = true) }
      Box(Modifier.at(1, 0, 1, 2).then(layer).glass(Glass.Overlay, skies[0]))
      Box(Modifier.at(2, 0, 1, 2).then(layer).glass(slow, skies[0]))
    }
    Box(Modifier.at(0, 1, 3, 1).glass(outer, skies[1]))
  }

  /**
   * Skies in a circle. Each shows a number and a glass of the next one, over the number of that. What is drawn
   * later covers that glass, but not what it does to the others.
   */
  @Composable
  private fun Circle(glass: Glass) {
    val count = skies.size
    for (sky in 0 until count) {
      Box(Modifier.at(0, 0, 3, count).sky(skies[sky])) {
        Box(Modifier.at(0, sky, 2)) { Number({ if (sky == 0) number else other }, 2, layer = true) }
        Box(Modifier.at(1, (sky + 1) % count).glass(glass, skies[(sky + 1) % count]))
      }
    }
    // In no sky, so that it does not mirror itself. It shows the glass in the first sky.
    Box(Modifier.at(1, 1).glass(glass, skies[0]))
  }

  private fun copy(activity: ComponentActivity): Bitmap {
    repeat(20) {
      val view = activity.window.decorView
      val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
      val done = CountDownLatch(1)
      var code = -1
      PixelCopy.request(activity.window, picture, {
        code = it
        done.countDown()
      }, copier)
      done.await(10, TimeUnit.SECONDS)
      if (code == PixelCopy.SUCCESS) return picture
      Thread.sleep(200)
    }
    error("no copy")
  }

  private class Scene(val activity: ComponentActivity, val root: ComposeView)

  /** The number in a column and row, read as brighter than half of the brightest cell can be. */
  private fun Scene.read(picture: Bitmap, column: Int, row: Int, white: Int): Int {
    val at = IntArray(2)
    onMain { root.getLocationInWindow(at) }
    val density = root.resources.displayMetrics.density
    var read = 0
    for (bit in 0..11) {
      val x = at[0] + ((LEFT + (column * 3 + bit % 3 + 0.5f) * CELL) * density).toInt()
      val y = at[1] + ((TOP + (row * 4 + bit / 3 + 0.5f) * CELL) * density).toInt()
      if (picture.getPixel(x, y) shr 8 and 255 > white / 2) read = read or (1 shl bit)
    }
    return read
  }

  private fun scene(skyCount: Int, content: @Composable () -> Unit, test: Scene.() -> Unit) {
    skies = List(skyCount) { Sky() }
    onMain { shown = true }
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var scene: Scene
      scenario.onActivity {
        val root = ComposeView(it)
        scene = Scene(it, root)
        it.setContentView(
          root.apply {
            setContent {
              Box(Modifier.fillMaxSize().background(Color.Blue)) {
                if (shown) Box(Modifier.offset(LEFT.dp, TOP.dp)) { content() }
              }
            }
          },
        )
        it.window.decorView.viewTreeObserver.addOnDrawListener(
          ViewTreeObserver.OnDrawListener {
            frames++
          },
        )
      }
      Thread.sleep(1500)
      scene.test()
      // A screen that keeps drawing does not close.
      onMain { shown = false }
      Thread.sleep(200)
    }
  }

  /** Waits until [places] show [wanted], and returns what did not, with the time it took. */
  private fun Scene.wait(
    places: Map<Pair<Int, Int>, Pair<Int, Int>>,
  ): Pair<Map<Pair<Int, Int>, Int>, Long> {
    val start = SystemClock.uptimeMillis()
    while (true) {
      val last = SystemClock.uptimeMillis() - start > 10_000
      val picture = copy(activity)
      val wrong = places.mapNotNull { (place, wanted) ->
        val read = read(picture, place.first, place.second, wanted.second)
        if (read == wanted.first) null else place to read
      }.toMap()
      if (wrong.isEmpty() || last) return wrong to SystemClock.uptimeMillis() - start
      Thread.sleep(50)
    }
  }

  /** Frames of the window in a while, once it had the time to come to rest. */
  private fun restFrames(): Int {
    var seen = 0
    repeat(3) {
      Thread.sleep(1500)
      val before = frames
      Thread.sleep(2000)
      onMain { seen = frames - before }
      if (seen == 0) return 0
    }
    return seen
  }

  /** The brightest a white cell can be below [glasses]. */
  private fun white(vararg glasses: Glass) =
    glasses.fold(255f) { white, glass -> white * if (glass == Glass.Mark) 0.5f else 0.75f }.toInt()

  private fun follow(
    name: String,
    skyCount: Int,
    content: @Composable () -> Unit,
    wanted: () -> Map<Pair<Int, Int>, Pair<Int, Int>>,
  ) {
    instrumentation.uiAutomation.executeShellCommand(
      "settings put global hide_error_dialogs 1",
    ).close()
    val problems = mutableListOf<String>()
    val times = mutableListOf<Long>()
    scene(skyCount, content) {
      restFrames().let { if (it > 0) problems += "at first: $it frames" }
      val values = listOf(4095, 0, 1365, 2730, 291, 3804)
      for ((round, value) in values.withIndex()) {
        onMain {
          number = value
          if (round % 2 == 0) other = value xor 4095
        }
        val (wrong, time) = wait(wanted())
        times += time
        if (wrong.isNotEmpty()) problems += "$value: $wrong instead of ${wanted()}"
        if (round % 2 ==
          1
        ) {
          restFrames().let { if (it > 0) problems += "$value: $it frames at rest" }
        }
      }
      // Every frame a change, and then none.
      repeat(40) {
        onMain { number = it * 97 % 4096 }
        Thread.sleep(16)
      }
      val (wrong, time) = wait(wanted())
      if (wrong.isNotEmpty()) problems += "after a motion: $wrong instead of ${wanted()}"
      restFrames().let { if (it > 0) problems += "after a motion: $it frames at rest" }
      Log.i("PROBE", "GATE $name times=$times motion=$time problems=$problems")
    }
    assertEquals(name, emptyList<String>(), problems)
  }

  private fun nested(vararg glasses: Glass) {
    assumeTrue(Build.VERSION.SDK_INT >= 29 || Glass.Mark !in glasses)
    for (layered in listOf(false, true)) {
      follow("nested ${glasses.toList()} layered=$layered", glasses.size, {
        Nested(glasses.toList(), layered)
      }) {
        (0..glasses.size).associate { depth ->
          (depth to 0) to (number to white(*glasses.take(depth).toTypedArray()))
        }
      }
    }
  }

  @Test(timeout = 400_000)
  fun nestedBlurs() = nested(Glass.Blur, Glass.Blur, Glass.Blur)

  @Test(timeout = 400_000)
  fun nestedShaders() = nested(Glass.Mark, Glass.Mark, Glass.Mark)

  @Test(timeout = 400_000)
  fun nestedOverlays() = nested(Glass.Overlay, Glass.Overlay, Glass.Overlay)

  @Test(timeout = 400_000)
  fun nestedKinds() = nested(Glass.Blur, Glass.Mark, Glass.Overlay)

  private fun mixed(outer: Glass, slow: Glass) {
    assumeTrue(Build.VERSION.SDK_INT >= 29 || (outer != Glass.Mark && slow != Glass.Mark))
    for (layered in listOf(false, true)) {
      follow("mixed $slow below $outer layered=$layered", 2, { Mixed(outer, slow, layered) }) {
        mapOf(
          (0 to 0) to (number to 255),
          (1 to 0) to (number to white(Glass.Overlay)),
          (2 to 0) to (number to white(slow)),
          (0 to 1) to (number to white(outer)),
          (1 to 1) to (number to white(outer, Glass.Overlay)),
          (2 to 1) to (number to white(outer, slow)),
        )
      }
    }
  }

  @Test(timeout = 400_000)
  fun aFastGlassShowsAFastAndASlowOne() = mixed(Glass.Overlay, Glass.Blur)

  @Test(timeout = 400_000)
  fun aSlowGlassShowsAFastAndASlowOne() = mixed(Glass.Blur, Glass.Mark)

  /**
   * The glass in the last sky shows the number of the first one. The one in no sky shows the glass in the first
   * one, with the number of the second one. A glass that is missing there would leave a black place.
   */
  private fun circle(count: Int) {
    for (glass in Glass.entries) {
      if (Build.VERSION.SDK_INT < 29 && glass == Glass.Mark) continue
      follow("circle of $count $glass", count, { Circle(glass) }) {
        mapOf(
          (0 to 0) to (number to 255),
          (1 to 0) to (number to white(glass)),
          (1 to 1) to (other to white(glass, glass)),
        )
      }
    }
  }

  @Test(timeout = 600_000)
  fun twoSkiesInACircle() = circle(2)

  @Test(timeout = 600_000)
  fun threeSkiesInACircle() = circle(3)

  private var on by mutableStateOf(true)
  private var turn by mutableIntStateOf(0)

  /** The number, a slow glass over a part of it, and one more over a part of that. */
  @Composable
  private fun TwoGlasses(
    outer: @Composable (Modifier) -> Unit,
    inner: @Composable (Modifier) -> Unit,
  ) {
    Box(Modifier.at(0, 0, 3).sky(skies[1])) {
      key(turn / 10) { Box(Modifier.sky(skies[0])) { Number({ number }, 3, layer = true) } }
      inner(Modifier.at(1, 0, 2))
    }
    outer(Modifier.at(2, 0))
  }

  /**
   * The glass draws something of its own with each change, so its layer waits for a redraw before the sky does. The
   * last change of a motion is the one that nothing comes after.
   */
  private fun lastOfAMotion(
    name: String,
    skyCount: Int,
    places: Map<Pair<Int, Int>, Int>,
    wait: Long = 1200,
    content: @Composable () -> Unit,
  ) {
    val problems = mutableListOf<String>()
    var lost = 0
    scene(skyCount, content) {
      repeat(15) { round ->
        repeat(3 + round % 4) { step ->
          onMain {
            other++
            number = (round * 331 + step * 97 + 1) % 4096
          }
          Thread.sleep(if (round % 2 == 0) 16 else 40)
        }
        Thread.sleep(wait)
        val (wrong, _) = look(places.mapValues { number to it.value })
        if (wrong.isNotEmpty()) {
          lost++
          // Late, or forgotten?
          val before = skies.map { it.contentVersion }
          Thread.sleep(4000)
          val (later, _) = look(places.mapValues { number to it.value })
          problems +=
            "round $round: $wrong instead of $number, 4 s later $later, versions $before " +
            "${skies.map { it.contentVersion }}"
        }
      }
      restFrames().let { if (it > 0) problems += "$it frames at rest" }
    }
    Log.i("PROBE", "GATE last of a motion, $name lost=$lost of 15 problems=$problems")
    assertEquals(name, emptyList<String>(), problems)
  }

  private fun Scene.look(
    places: Map<Pair<Int, Int>, Pair<Int, Int>>,
  ): Pair<Map<Pair<Int, Int>, Int>, Long> {
    val picture = copy(activity)
    return places.mapNotNull { (place, wanted) ->
      val read = read(picture, place.first, place.second, wanted.second)
      if (read == wanted.first) null else place to read
    }.toMap() to 0L
  }

  /** Reads [other], beside the cells of the number. */
  @Composable
  private fun Dot() = Canvas(Modifier.size(4.dp)) {
    drawRect(
      if (other % 2 ==
        0
      ) {
        Color.Red
      } else {
        Color.Green
      },
    )
  }

  @Test(timeout = 400_000)
  fun aGlassInItsOwnSkyThatChangesWithIt() {
    for (glass in Glass.entries) {
      if (Build.VERSION.SDK_INT < 29 && glass == Glass.Mark) continue
      lastOfAMotion("$glass in its own sky", 1, mapOf((1 to 0) to white(glass))) {
        // In a layer too. Compose records the layers of a frame in the order in which they changed.
        Box(Modifier.at(0, 0, 2).graphicsLayer().sky(skies[0])) {
          Number({ number }, 2, layer = true)
          Box(Modifier.at(1, 0).graphicsLayer().glass(glass, skies[0])) { Dot() }
        }
      }
    }
  }

  /** The outer glass is in its own sky too, so that Android 10 and 11 run the drawing of the inner one again. */
  @Test(timeout = 400_000)
  fun aGlassInTheSkyOfAnother() {
    for (glass in Glass.entries) {
      if (Build.VERSION.SDK_INT < 29 && glass == Glass.Mark) continue
      val places = mapOf((1 to 0) to white(glass), (2 to 0) to white(glass, Glass.Overlay))
      lastOfAMotion("$glass in the sky of another", 2, places) {
        Box(Modifier.at(0, 0, 3).graphicsLayer().sky(skies[1])) {
          Box(Modifier.at(1, 0, 2).graphicsLayer().zIndex(1f).glass(glass, skies[0])) { Dot() }
          Box(Modifier.graphicsLayer().sky(skies[0])) { Number({ number }, 3, layer = true) }
          Box(Modifier.at(2, 0).zIndex(2f).graphicsLayer().glass(Glass.Overlay, skies[1])) { Dot() }
        }
      }
    }
  }

  /** On a device that takes longer for a blur than for some frames. */
  @Test(timeout = 400_000)
  fun aBlurThatTakesLong() {
    assumeTrue(Build.VERSION.SDK_INT < 31)
    try {
      for (delay in listOf(60L, 150L, 400L)) {
        LegacyBackdropBlurrer.delayForTests = delay
        lastOfAMotion(
          "Blur of $delay ms in its own sky",
          1,
          mapOf((1 to 0) to 191),
          wait =
          1200 + delay * 3,
        ) {
          Box(Modifier.at(0, 0, 2).graphicsLayer().sky(skies[0])) {
            Number({ number }, 2, layer = true)
            Box(Modifier.at(1, 0).graphicsLayer().glass(Glass.Blur, skies[0])) { Dot() }
          }
        }
      }
    } finally {
      LegacyBackdropBlurrer.delayForTests = 0
    }
  }

  /** Content that the app draws through a texture of its own, and that changes once in a while. */
  @Test(timeout = 400_000)
  fun contentWithATexture() {
    val textures = mapOf<String, @Composable (@Composable () -> Unit) -> Unit>(
      "offscreen layer" to { content ->
        Box(
          Modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
          },
        ) { content() }
      },
      "translucent layer" to
        { content -> Box(Modifier.graphicsLayer { alpha = 0.99f }) { content() } },
      "blurred content" to { content -> Box(Modifier.cloudy(radius = 1.dp)) { content() } },
    )
    val problems = mutableListOf<String>()
    for ((name, texture) in textures) {
      scene(1, {
        Box(Modifier.at(0, 0, 2).sky(skies[0])) { texture { Number({ number }, 2, layer = true) } }
        Box(Modifier.at(1, 0).graphicsLayer().glass(Glass.Overlay, skies[0]))
      }) {
        var lost = 0
        repeat(25) { round ->
          onMain { number = (round * 331 + 97) % 4096 }
          Thread.sleep(if (Build.VERSION.SDK_INT < 31) 1500 else 700)
          val (wrong, _) = look(mapOf((1 to 0) to (number to white(Glass.Overlay))))
          if (wrong.isNotEmpty()) lost++
        }
        Log.i("PROBE", "GATE $name lost=$lost of 25 problems=[]")
        if (lost > 0) problems += "$name: $lost of 25"
      }
    }
    assertEquals(emptyList<String>(), problems)
  }

  /** The outer glass misses the result of the inner one while it is off. */
  @Test(timeout = 400_000)
  fun aGlassThatIsTurnedOnAgain() {
    val problems = mutableListOf<String>()
    scene(2, {
      TwoGlasses({
        val overlay = BlurFallback.ColorOverlay(red)
        Box(it.cloudy(sky = skies[1], radius = 4.dp, tint = red, fallback = overlay, enabled = on))
      }) { Box(it.glass(Glass.Blur, skies[0])) }
    }) {
      for (delay in listOf(0L, 8L, 16L, 32L, 64L, 200L)) {
        val value = (number xor 4095).let { if (it == 0) 1365 else it }
        onMain { number = value }
        Thread.sleep(delay)
        onMain { on = false }
        Thread.sleep(700)
        onMain { on = true }
        val (wrong, _) = wait(mapOf((1 to 0) to (value to 191), (2 to 0) to (value to 143)))
        if (wrong.isNotEmpty()) problems += "off after $delay ms: $wrong instead of $value"
        restFrames().let { if (it > 0) problems += "off after $delay ms: $it frames at rest" }
      }
    }
    Log.i("PROBE", "GATE turned on again problems=$problems")
    assertEquals(emptyList<String>(), problems)
  }

  /** The glasses stay, and only the element with the backdrop is another one. */
  @Test(timeout = 400_000)
  fun aBackdropElementThatIsReplaced() {
    val problems = mutableListOf<String>()
    for (glass in Glass.entries) {
      if (Build.VERSION.SDK_INT < 29 && glass == Glass.Mark) continue
      scene(2, {
        TwoGlasses({ Box(it.glass(Glass.Overlay, skies[1])) }) { Box(it.glass(glass, skies[0])) }
      }) {
        for (value in listOf(4095, 1365, 2730, 291)) {
          onMain {
            number = value
            turn += 10
          }
          val wanted = mapOf(
            (1 to 0) to (value to white(glass)),
            (2 to 0) to (value to white(glass, Glass.Overlay)),
          )
          val (wrong, _) = wait(wanted)
          if (wrong.isNotEmpty()) problems += "$glass: $wrong instead of $value"
          restFrames().let { if (it > 0) problems += "$glass: $it frames at rest" }
        }
      }
    }
    Log.i("PROBE", "GATE replaced backdrop problems=$problems")
    assertEquals(emptyList<String>(), problems)
  }

  /** The outer glass shows what the inner one does in the same picture, whatever of it changes. */
  @Test(timeout = 400_000)
  fun aSettingOfTheGlassInside() {
    val settings = mapOf<String, @Composable (Modifier, Boolean) -> Unit>(
      "tint" to { place, changed ->
        val tint = Color.Black.copy(alpha = if (changed) 0.7f else 0.1f)
        Box(
          place.cloudy(sky = skies[0], radius = 4.dp, tint = tint, fallback = BlurFallback.CpuBlur),
        )
      },
      "fallback" to { place, changed ->
        val color = Color.Black.copy(alpha = if (changed) 0.7f else 0.1f)
        val fallback = BlurFallback.ColorOverlay(color)
        Box(place.cloudy(sky = skies[0], radius = 4.dp, tint = color, fallback = fallback))
      },
      "shape" to { place, changed ->
        val shape = if (changed) CutCornerShape(50) else RectangleShape
        val tint = Color.Black.copy(alpha = 0.7f)
        Box(
          place.cloudy(
            sky = skies[0],
            radius = 4.dp,
            tint = tint,
            fallback = BlurFallback.CpuBlur,
            shape = shape,
          ),
        )
      },
      "enabled" to { place, changed ->
        val tint = Color.Black.copy(alpha = 0.7f)
        Box(
          place.cloudy(
            sky = skies[0],
            radius = 4.dp,
            tint = tint,
            fallback = BlurFallback.CpuBlur,
            enabled = changed,
          ),
        )
      },
      "uniform" to
        { place, changed -> Box(place.marked(skies[0], gain = if (changed) 0.2f else 0.9f)) },
    )
    val problems = mutableListOf<String>()
    for ((name, inner) in settings) {
      if (name == "uniform" && Build.VERSION.SDK_INT < 29) continue
      onMain {
        number = 4095
        turn = 0
      }
      scene(2, {
        TwoGlasses({ Box(it.glass(Glass.Overlay, skies[1])) }) { inner(it, turn % 2 == 1) }
      }) {
        var before = -1
        repeat(4) {
          Thread.sleep(2000)
          val picture = copy(activity)
          val density = root.resources.displayMetrics.density
          val at = IntArray(2)
          onMain { root.getLocationInWindow(at) }
          // The corner of the inner glass on its left, and the same height in the outer one.
          val y = at[1] + ((TOP + 6) * density).toInt()
          val left =
            picture.getPixel(at[0] + ((LEFT + COLUMN + 6) * density).toInt(), y) shr 8 and 255
          // Mirrored, as the shape is.
          val right =
            picture.getPixel(at[0] + ((LEFT + COLUMN * 3 - 6) * density).toInt(), y) shr 8 and 255
          if (kotlin.math.abs(right - left * 0.75f) > 8) problems += "$name: $right over $left"
          if (before >= 0 &&
            kotlin.math.abs(left - before) < 40
          ) {
            problems += "$name did not change $before"
          }
          before = left
          onMain { turn++ }
        }
        restFrames().let { if (it > 0) problems += "$name: $it frames at rest" }
      }
    }
    Log.i("PROBE", "GATE settings problems=$problems")
    assertEquals(emptyList<String>(), problems)
  }

  /** Blurred content whose only element leaves. */
  @Test(timeout = 400_000)
  fun theLastElementOfBlurredContentLeaves() {
    val problems = mutableListOf<String>()
    onMain {
      number = 4095
      on = true
    }
    scene(1, {
      Box(Modifier.at(0, 0, 3)) {
        Box(Modifier.sky(skies[0])) { Number({ number }, 1, layer = true) }
        Box(Modifier.at(0, 0).cloudy(radius = 4.dp)) {
          if (on) Box(Modifier.at(0, 0).glass(Glass.Overlay, skies[0]))
        }
      }
    }) {
      repeat(4) {
        val (wrong, _) = wait(mapOf((0 to 0) to (4095 to 191)))
        val red = copy(activity).let { picture ->
          val density = root.resources.displayMetrics.density
          val at = IntArray(2)
          onMain { root.getLocationInWindow(at) }
          picture.getPixel(
            at[0] + (50 * density).toInt(),
            at[1] + (116 * density).toInt(),
          ) shr 8 and
            255
        }
        if (wrong.isNotEmpty()) problems += "$wrong"
        if (kotlin.math.abs(red - if (on) 191 else 255) > 8) problems += "on=$on but $red"
        restFrames().let { if (it > 0) problems += "on=$on: $it frames at rest" }
        onMain { on = !on }
        Thread.sleep(3000)
      }
    }
    Log.i("PROBE", "GATE last element problems=$problems")
    assertEquals(emptyList<String>(), problems)
  }

  private companion object {
    const val CELL = 28
    const val COLUMN = CELL * 3
    const val ROW = CELL * 4
    const val LEFT = 8
    const val TOP = 60
  }
}
