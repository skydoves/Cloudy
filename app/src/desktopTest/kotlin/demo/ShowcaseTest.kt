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
package demo

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import demo.stage.chance
import demo.world.World
import demo.world.platePoint
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import java.lang.reflect.InvocationTargetException
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Plays every screen offscreen with scripted touches and checks that touching it changes the
 * picture. Set SHOWCASE_SNAPSHOTS to a directory to keep the frames.
 */
@OptIn(ExperimentalComposeUiApi::class)
class ShowcaseTest {

  @Test
  fun shelfTurnsToTheNextGlobe() = compare(null, "shelf_next", atLeast = 0.02f) {
    drag(Offset(430f, 460f), Offset(120f, 460f), steps = 8)
    advance(1.4f)
  }

  @Test
  fun tappingAGlobeOpensItsWorldAndBackReturns() = play(null) {
    tap(Offset(270f, 460f))
    repeat(3) {
      advance(0.35f)
      capture("transition_$it")
    }
    advance(1f)
    assertEquals(Route.Inside(World.Castle), backStack.last())
    tap(Offset(38f, 38f))
    assertEquals(listOf<Route>(Route.Shelf), backStack.toList())
  }

  @Test
  fun fireworksLightTheCastle() = compare(World.Castle, "castle_burst", atLeast = 0.01f) {
    tap(Offset(170f, 260f))
    advance(0.95f)
  }

  @Test
  fun draggingLeavesStardust() = compare(World.Castle, "castle_dust", atLeast = 0.001f) {
    drag(Offset(90f, 800f), Offset(450f, 640f), steps = 14)
  }

  @Test
  fun wipingClearsTheFrost() = compare(World.Frost, "frost_wiped", atLeast = 0.01f) {
    advance(2f)
    drag(Offset(120f, 380f), Offset(430f, 420f), steps = 14)
    drag(Offset(430f, 520f), Offset(130f, 580f), steps = 14)
  }

  @Test
  fun pullingFocusBlursTheOtherPlanes() =
    compare(World.Lanterns, "lanterns_near", atLeast = 0.01f) {
      drag(Offset(270f, 300f), Offset(290f, 900f), steps = 12)
    }

  @Test
  fun touchingTheReefMakesRipples() = compare(World.Reef, "reef_ripple", atLeast = 0.002f) {
    drag(Offset(120f, 900f), Offset(420f, 820f), steps = 8)
  }

  @Test
  fun rubbingTheLampWakesTheGenie() =
    compare(World.Treasure, "treasure_genie", atLeast = 0.08f, rows = 10..40) {
      repeat(5) {
        drag(Offset(200f, 560f), Offset(350f, 570f), steps = 6)
        drag(Offset(350f, 570f), Offset(200f, 560f), steps = 6)
      }
      advance(1.5f)
    }

  @Test
  fun theLoupeMagnifiesWhereItIsDragged() =
    compare(World.Treasure, "treasure_loupe", atLeast = 0.03f, rows = 70..100) {
      drag(Offset(419f, 769f), Offset(150f, 769f), steps = 8)
      advance(0.3f)
    }

  @Test
  fun pushingTheSunHomeJoinsTheShadows() = play(World.City) {
    advance(5f) // The opening has to end.
    drag(Offset(330f, 700f), Offset(212f, 700f), steps = 14)
    advance(1.2f)
    val home = differenceFromJoinedCity(capture("city_home"))
    assertTrue(home < 0.045f, "The shadows differ from the painting of the shelf by $home")

    // Beyond the city it is still night, so only the shadows can differ.
    drag(Offset(330f, 700f), Offset(230f, 700f), steps = 14)
    advance(1.2f)
    val beyond = differenceFromJoinedCity(capture("city_beyond"))
    assertTrue(beyond > 0.05f, "The shadows stay joined beyond the city: $beyond")
  }

  @Test
  fun theRecipeCardOpens() = compare(World.Reef, "recipe", atLeast = 0.02f) {
    tap(Offset(496f, 38f))
    advance(1.2f)
  }

  @Test
  fun openingTheApertureBlursGraduallyWithoutFlashing() = play(World.Lanterns) {
    tap(Offset(496f, 38f))
    advance(6f)
    press(Offset(69f, 1002f))
    // The clock stands still, so only the dial can change the picture.
    val sweep = (0..40 step 2).map { percent ->
      drawWhileHolding(Offset(69f + 402f * percent / 100f, 1002f)).samples(8..48)
    }
    release()
    val light = sweep.map { it.average() }
    // Sparse samples vary a little with the rasterizer. A flash measured 0.037.
    assertTrue(light.max() - light.min() < 0.008, "The brightness changed: $light")
    val detail = sweep.map { it.toList().zipWithNext { a, b -> abs(a - b) }.average() }
    assertTrue(detail.zipWithNext().all { (a, b) -> b <= a * 1.01 }, "Not gradual: $detail")
    assertTrue(detail.last() < detail.first() * 0.97, "The aperture had no effect: $detail")
  }

  @Test
  fun touchingTheRecipeCardLeavesTheSceneAlone() {
    fun run(touch: Boolean): FloatArray {
      var picture = FloatArray(0)
      play(World.Lanterns) {
        tap(Offset(496f, 38f))
        advance(1.2f)
        if (touch) press(Offset(60f, 700f)) else drawWhileHolding(null)
        advance(1f)
        picture = capture("card_touch_$touch").samples()
        if (touch) release()
      }
      return picture
    }
    val untouched = run(touch = false)
    val touched = run(touch = true)
    val difference = touched.indices.maxOf { abs(touched[it] - untouched[it]) }
    assertTrue(difference < 0.004f, "The scene moved by $difference")
  }

  @Test
  fun aVeryShortWindowStillDraws() = onUiThread {
    val scene = ImageComposeScene(800, 200, Density(1f)) { CloudyDemoApp() }
    try {
      Player(scene, emptyList(), touching = false).awaitArtwork()
    } finally {
      scene.close()
    }
  }

  /**
   * Plays [script] twice, once touching and once only hovering along the same path. Clock and dice
   * match, so any difference between the pictures comes from the touch.
   */
  private fun compare(
    world: World?,
    name: String,
    atLeast: Float,
    rows: IntRange = 0..119,
    script: Player.() -> Unit,
  ) {
    var hovered = FloatArray(0)
    play(world, touching = false) {
      script()
      hovered = capture("${name}_control").samples(rows)
    }
    play(world) {
      script()
      val touched = capture(name).samples(rows)
      val difference =
        touched.indices.sumOf { abs(touched[it] - hovered[it]).toDouble() } / touched.size
      println("$name changed by $difference")
      assertTrue(difference >= atLeast, "Touching changed the picture by only $difference")
    }
  }

  /**
   * Compose reports state changes from the UI thread. Drawing on any other thread races with that,
   * and now and then a frame still shows the state before it.
   */
  private fun onUiThread(block: () -> Unit) = try {
    SwingUtilities.invokeAndWait(block)
  } catch (e: InvocationTargetException) {
    throw e.targetException
  }

  private fun play(world: World?, touching: Boolean = true, script: Player.() -> Unit) =
    onUiThread {
      chance = Random(7)
      val backStack = mutableStateListOf<Route>(Route.Shelf)
      if (world != null) backStack += Route.Inside(world)
      val scene =
        ImageComposeScene(
          (540 * SCALE).toInt(),
          (1080 * SCALE).toInt(),
          Density(1.35f * SCALE),
        ) {
          CloudyDemoApp(backStack)
        }
      try {
        Player(scene, backStack, touching).apply {
          awaitArtwork()
          chance = Random(7)
          advance(if (world == null) 0.4f else 2.2f)
          script()
        }
      } finally {
        scene.close()
        chance = Random.Default
      }
    }

  private class Player(
    val scene: ImageComposeScene,
    val backStack: List<Route>,
    val touching: Boolean,
  ) {
    private var nanos = 0L

    fun awaitArtwork() {
      val deadline = System.nanoTime() + ARTWORK_TIMEOUT_NANOS
      // The clock stands still here: how long decoding takes must not change the scripted run.
      while (scene.render(nanos).brightness() < 0.02f) {
        check(System.nanoTime() < deadline) { "The artwork did not load" }
        Thread.sleep(50)
      }
    }

    private fun frame(): Image {
      nanos += FRAME_NANOS
      return scene.render(nanos)
    }

    fun advance(seconds: Float) = repeat((seconds * 1e9f / FRAME_NANOS).toInt()) { frame().close() }

    fun tap(at: Offset) {
      send(PointerEventType.Press, at)
      frame().close()
      send(PointerEventType.Release, at)
      frame().close()
    }

    private var held = Offset.Zero

    fun press(at: Offset) {
      held = at
      send(PointerEventType.Press, at)
    }

    fun release() = send(PointerEventType.Release, held)

    /** Moves the held finger and draws until the new state settles, without advancing the clock. */
    fun drawWhileHolding(at: Offset?): Image {
      if (at != null) {
        held = at
        send(PointerEventType.Move, at)
      }
      repeat(3) { scene.render(nanos).close() }
      return scene.render(nanos)
    }

    fun drag(from: Offset, to: Offset, steps: Int) {
      send(PointerEventType.Press, from)
      for (step in 1..steps) {
        send(PointerEventType.Move, from + (to - from) * (step / steps.toFloat()))
        frame().close()
      }
      send(PointerEventType.Release, to)
      frame().close()
    }

    private fun send(type: PointerEventType, at: Offset) = scene.sendPointerEvent(
      eventType = if (touching) type else PointerEventType.Move,
      position = at * SCALE,
      timeMillis = nanos / 1_000_000,
    )

    fun capture(name: String): Image = frame().also { image ->
      val directory = System.getenv("SHOWCASE_SNAPSHOTS") ?: return@also
      File(directory).mkdirs()
      File(directory, "$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }
  }

  private companion object {
    /** Scripts use a 540 x 1080 stage; frames rasterize on the CPU, so tests shrink it. */
    val SCALE = System.getenv("SHOWCASE_SCALE")?.toFloat() ?: 0.2f
    const val FRAME_NANOS = 50_000_000L
    const val ARTWORK_TIMEOUT_NANOS = 60_000_000_000L

    fun Image.samples(rows: IntRange = 0..119): FloatArray {
      val bitmap = Bitmap.makeFromImage(this)
      return FloatArray(60 * rows.count()) { index ->
        val row = rows.first + index / 60
        val color = bitmap.getColor((index % 60) * width / 60, row * height / 120)
        ((color shr 16 and 0xFF) + (color shr 8 and 0xFF) + (color and 0xFF)) / 765f
      }
    }

    /** Compares the sand in front of the ruins with the painting that the shelf shows. */
    fun differenceFromJoinedCity(image: Image): Float {
      val painting = Bitmap.makeFromImage(
        Image.makeFromEncoded(
          File("src/commonMain/composeResources/files/art/city.webp").readBytes(),
        ),
      )
      val screen = Bitmap.makeFromImage(image)
      val size = Size(screen.width.toFloat(), screen.height.toFloat())
      var sum = 0f
      for (row in 0 until 30) {
        for (column in 0 until 40) {
          val at = Offset(0.27f + 0.46f * column / 39, 0.62f + 0.13f * row / 29)
          val point = platePoint(at, size)
          val seen = screen.getColor(point.x.toInt(), point.y.toInt())
          val painted =
            painting.getColor((at.x * painting.width).toInt(), (at.y * painting.height).toInt())
          for (shift in listOf(0, 8, 16)) {
            sum += abs((seen shr shift and 0xFF) - (painted shr shift and 0xFF)) / 255f
          }
        }
      }
      return sum / (30 * 40 * 3)
    }

    fun Image.brightness(): Float = samples().average().toFloat()
  }
}
