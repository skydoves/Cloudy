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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import com.skydoves.cloudy.LiquidGlassDefaults
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import demo.component.Dial
import demo.component.GlassChrome
import demo.component.LoupeGlass
import demo.component.Recipe
import demo.theme.LocalLettering
import demo.theme.rememberLettering
import org.jetbrains.skia.Bitmap
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** The activity keeps its composition when the phone turns, so nothing may count on the old window. */
@OptIn(ExperimentalComposeUiApi::class)
class LandscapeTest {

  @Test
  fun theLoupeStaysOnTheScreen() = play(
    content = {
      val sky = rememberSky()
      Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().sky(sky).background(Color.Black))
        LoupeGlass(sky)
      }
    },
  ) {
    // The loupe starts at 90% and 75% of the free space.
    val start = Offset(0.9f * (360 - 124) + 62, 0.75f * (800 - 124) + 62)
    val whole = brass()
    assertTrue((whole.center - start).getDistance() < 2f, "The loupe starts at $whole")

    drag(start, start + Offset(-100f, 60f))
    val moved = brass().center - start
    assertTrue(moved.x < -20f && moved.y > 10f, "The drag moved it by $moved")

    scene.constraints = Constraints.fixed(800, 360)
    repeat(3) { frame() }
    assertTrue(abs(brass().height - whole.height) < 2f, "After the turn it is at ${brass()}")
  }

  @Test
  fun everySliderOfTheRecipeCanBeReached() {
    var last = 0.5f
    val dials = List(4) { Dial("Dial $it", { 0.5f }, {}) } + Dial("Last", { last }, { last = it })
    play(
      size = Constraints.fixed(800, 360),
      content = {
        val sky = rememberSky()
        Box(Modifier.fillMaxSize()) {
          Box(Modifier.fillMaxSize().sky(sky).background(Color.Black))
          GlassChrome(
            sky,
            LiquidGlassDefaults.Light,
            Recipe(
              "Summary",
              "code()",
              dials,
            ),
            Color.Red,
            {
            },
          )
        }
      },
    ) {
      tap(Offset(758f, 36f))
      repeat(40) { frame() }
      drag(Offset(400f, 50f), Offset(400f, -470f))
      repeat(40) { frame() }
      // The last slider ends 20 dp above the edge of the card, which ends 16 dp above the screen's.
      tap(Offset(250f, 360f - 16f - 20f - 22f))
      assertTrue(last < 0.4f, "The last slider did not move: $last")
    }
  }

  private fun play(
    size: Constraints = Constraints.fixed(360, 800),
    content: @Composable () -> Unit,
    script: Player.() -> Unit,
  ) {
    var result: Result<Unit>? = null
    SwingUtilities.invokeAndWait {
      // The picture has room for both windows, because its size cannot change.
      val scene = ImageComposeScene(800, 800, Density(1f)) {
        CompositionLocalProvider(LocalLettering provides rememberLettering(), content = content)
      }
      scene.constraints = size
      try {
        result = runCatching { Player(scene).apply { repeat(5) { frame() } }.script() }
      } finally {
        scene.close()
      }
    }
    checkNotNull(result).getOrThrow()
  }

  private class Player(val scene: ImageComposeScene) {
    private var nanos = 0L

    fun frame() {
      nanos += 50_000_000L
      scene.render(nanos).close()
    }

    fun tap(at: Offset) = drag(at, at)

    fun drag(from: Offset, to: Offset) {
      send(PointerEventType.Press, from)
      frame()
      for (step in 1..10) {
        send(PointerEventType.Move, from + (to - from) * (step / 10f))
        frame()
      }
      send(PointerEventType.Release, to)
      frame()
    }

    private fun send(type: PointerEventType, at: Offset) = scene.sendPointerEvent(
      eventType = type,
      position = at,
      timeMillis = nanos / 1_000_000,
      type = PointerType.Touch, // A mouse does not scroll by dragging.
    )

    /** Where the ring of the loupe is, which is all that is not black. */
    fun brass(): Rect {
      nanos += 50_000_000L
      val bitmap = Bitmap.makeFromImage(scene.render(nanos))
      val window = scene.constraints
      val points = (0 until window.maxWidth * window.maxHeight)
        .map { it % window.maxWidth to it / window.maxWidth }
        .filter { (x, y) -> bitmap.getColor(x, y) and 0xFFFFFF > 0x404040 }
      if (points.isEmpty()) return Rect.Zero
      return Rect(
        left = points.minOf { it.first }.toFloat(),
        top = points.minOf { it.second }.toFloat(),
        right = points.maxOf { it.first } + 1f,
        bottom = points.maxOf { it.second } + 1f,
      )
    }
  }
}
