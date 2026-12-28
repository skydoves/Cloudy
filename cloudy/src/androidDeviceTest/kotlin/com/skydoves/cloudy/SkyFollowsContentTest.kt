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

import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference

/** `rememberSky(followsContent = …)` with a glass that draws a capture on every version. */
@SdkSuppress(minSdkVersion = 26) // PixelCopy
internal class SkyFollowsContentTest {

  private var follows by mutableStateOf(true)
  private var shown by mutableStateOf(true)

  /** Changes the backdrop in every frame. */
  private var animating by mutableStateOf(false)
  private val tick = mutableIntStateOf(0)

  /** How often the backdrop drew itself. Comparing it draws it again. */
  @Volatile
  private var drawRuns = 0
  private var sky: Sky? = null

  private fun onMain(block: () -> Unit) =
    InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  private fun show(layers: Int = 0, test: (ComponentActivity) -> Unit) =
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var activity: ComponentActivity
      scenario.onActivity {
        activity = it
        it.setContentView(
          ComposeView(it).apply {
            setContent {
              LaunchedEffect(animating) { while (animating) withFrameNanos { tick.intValue++ } }
              if (shown) {
                val current = rememberSky(followsContent = follows)
                sky = current
                Box(Modifier.fillMaxSize().sky(current)) {
                  if (layers == IN_MOVING_LAYER) GlassInAMovingLayer(current) else Scrolling()
                  if (layers != IN_MOVING_LAYER) {
                    val placed = Modifier.align(Alignment.Center)
                    Glass(current, if (layers == 1) placed.graphicsLayer() else placed)
                  }
                }
              } else {
                Box(Modifier.fillMaxSize().background(Color.Gray))
              }
            }
          },
        )
      }
      Thread.sleep(SETTLE_MS)
      test(activity)
    }

  @Composable
  private fun Scrolling() = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
    Canvas(Modifier.fillMaxWidth().height(4000.dp).graphicsLayer()) { drawBackdrop() }
  }

  /** The layer around the glass is the one that moves, so each capture reaches the glass again. */
  @Composable
  private fun GlassInAMovingLayer(sky: Sky) = Box(
    Modifier.fillMaxSize().graphicsLayer().drawBehind { drawBackdrop() },
    contentAlignment = Alignment.Center,
  ) { Glass(sky, Modifier.graphicsLayer()) }

  private fun DrawScope.drawBackdrop() {
    drawRuns++
    drawRect(if (tick.intValue % 2 == 0) Color.Black else Color.White)
  }

  @Composable
  private fun Glass(sky: Sky, modifier: Modifier) = Box(
    modifier.size(120.dp).mirage(sky = sky) {
      filter(MirageShaders.Duotone) {
        shadow(Color.Blue)
        highlight(Color.Green)
        amount(1f)
      }
    },
  )

  private fun glassColor(activity: ComponentActivity): Int {
    val x = activity.window.decorView.width / 2
    val y = activity.window.decorView.height / 2
    return activity.window.copyPixels(Rect(x, y, x + 1, y + 1)).getPixel(0, 0)
  }

  /** Whether the glass shows a white backdrop. */
  private fun showsWhite(activity: ComponentActivity): Boolean {
    val color = glassColor(activity)
    return android.graphics.Color.green(color) > android.graphics.Color.blue(color)
  }

  private fun assertCatchesUp(name: String, activity: ComponentActivity) {
    val white = tick.intValue % 2 == 1
    val end = SystemClock.uptimeMillis() + 3000
    var shows: Boolean
    do {
      // A frame of an earlier step can have the same color.
      Thread.sleep(SETTLE_MS)
      shows = showsWhite(activity)
    } while (shows != white && SystemClock.uptimeMillis() < end)
    assertEquals(name, white, shows)
  }

  private fun move(steps: Int) = repeat(steps) {
    onMain { tick.intValue++ }
    Thread.sleep(32)
  }

  /** How often the backdrop drew itself and how often its captures were refreshed in [steps] steps. */
  private fun count(steps: Int): Pair<Int, Long> {
    val runs = drawRuns
    val version = sky!!.contentVersion
    move(steps)
    Thread.sleep(SETTLE_MS)
    return drawRuns - runs to sky!!.contentVersion - version
  }

  private fun neverComparesNorCaptures(layers: Int) {
    follows = false
    show(layers) { activity ->
      val (runs, refreshes) = count(30)
      println("FOLLOWS off layers=$layers runs=$runs refreshes=$refreshes")
      assertEquals("refreshes", 0L, refreshes)
      assertTrue("the backdrop did not move", runs > 0)
      assertTrue("$runs runs for 30 steps", runs <= 30)

      val before = sky!!.contentVersion
      move(1)
      onMain { sky!!.invalidate() }
      assertCatchesUp("after invalidate()", activity)
      Thread.sleep(SETTLE_MS)
      val invalidated = sky!!.contentVersion
      assertTrue("invalidate() refreshed nothing", invalidated > before)

      move(1)
      drag(activity)
      assertCatchesUp("after a scroll", activity)
      Thread.sleep(SETTLE_MS)
      assertTrue("a scroll refreshed nothing", sky!!.contentVersion > invalidated)
      assertEquals("refreshes after the scroll", 0L, count(10).second)
    }
  }

  @Test
  fun offNeverComparesNorCaptures() = neverComparesNorCaptures(layers = 0)

  @Test
  fun offNeverComparesNorCapturesInALayer() = neverComparesNorCaptures(layers = 1)

  @Test
  fun offNeverCapturesWhenTheLayerAroundTheGlassMoves() {
    follows = false
    show(IN_MOVING_LAYER) { activity ->
      // The effect over a black backdrop. Without it the glass would be black.
      val first = glassColor(activity)
      assertTrue("no glass at first: $first", android.graphics.Color.blue(first) > 127)
      // One refresh in the middle of the motion must not lead to the next.
      val before = tick.intValue
      val refreshes: Long
      onMain { animating = true }
      try {
        Thread.sleep(200)
        onMain { sky!!.invalidate() }
        Thread.sleep(SETTLE_MS)
        val version = sky!!.contentVersion
        Thread.sleep(SETTLE_MS)
        refreshes = sky!!.contentVersion - version
      } finally {
        // An activity that never idles does not close.
        onMain { animating = false }
      }
      assertTrue("the backdrop did not move", tick.intValue > before + 5)
      println("FOLLOWS off moving layer refreshes=$refreshes")
      assertEquals("refreshes", 0L, refreshes)
      Thread.sleep(SETTLE_MS)
      onMain { sky!!.invalidate() }
      assertCatchesUp("after invalidate()", activity)
    }
  }

  /** What the counts above would be otherwise. */
  @Test
  fun onComparesAndCaptures() = show { activity ->
    val (runs, refreshes) = count(30)
    println("FOLLOWS on runs=$runs refreshes=$refreshes")
    assertTrue("$runs runs for 30 steps", runs > 30)
    assertTrue("$refreshes refreshes", refreshes > 0)
    assertCatchesUp("on", activity)
  }

  private fun switches(layers: Int) = show(layers) { activity ->
    repeat(6) { round ->
      move(3)
      assertCatchesUp("round $round: on", activity)
      // In the middle of a motion.
      onMain {
        tick.intValue++
        follows = false
      }
      Thread.sleep(SETTLE_MS)
      val stale = showsWhite(activity)
      val (runs, refreshes) = count(3)
      assertEquals("round $round: refreshes while off", 0L, refreshes)
      assertTrue("round $round: $runs runs for 3 steps while off", runs <= 3)
      // Either nothing changes from here on, or something does in the frame that switches it on. Both
      // times the backdrop then has the color that the glass does not show.
      val changes = round % 2 == 1
      if ((tick.intValue % 2 == 1) != (stale == changes)) move(1)
      Thread.sleep(SETTLE_MS)
      assertEquals("round $round: the glass while off", stale, showsWhite(activity))
      onMain {
        if (changes) tick.intValue++
        follows = true
      }
      assertEquals("round $round: the backdrop", !stale, tick.intValue % 2 == 1)
      assertCatchesUp("round $round: on again", activity)
    }
  }

  @Test
  fun switchesWhileItRuns() = switches(layers = 0)

  @Test
  fun switchesWhileItRunsInALayer() = switches(layers = 1)

  @Test
  fun leavesNothingBehind() = show { _ ->
    repeat(20) {
      onMain {
        tick.intValue++
        follows = !follows
      }
      Thread.sleep(32)
    }
    onMain { follows = true }
    move(3)
    // Nothing here may hold the layer afterwards: what it recorded leads to the sky.
    assertLeavesTheScreen()
  }

  private fun assertLeavesTheScreen() {
    // The state is what the observer of state changes holds, the sky what the frame callback leads to.
    val state = WeakReference(sky!!.contentVersionState)
    val held = WeakReference(sky!!)
    var layer: GraphicsLayer? = sky!!.backgroundLayer!!
    sky = null
    onMain { shown = false }
    Thread.sleep(SETTLE_MS)
    assertTrue("the layer of the sky was not released", layer!!.isReleased)
    layer = null
    val end = SystemClock.uptimeMillis() + 10_000
    while ((held.get() != null || state.get() != null) && SystemClock.uptimeMillis() < end) {
      Runtime.getRuntime().gc()
      Thread.sleep(100)
      onMain { tick.intValue++ }
    }
    assertNull("sky", held.get())
    assertNull("state", state.get())
  }

  /** Such as a page that its parent keeps but does not draw, next to an animation. */
  @Test(timeout = 120_000)
  fun aSkyThatIsNotDrawnComesToRest() {
    val drawn = mutableStateOf(true)
    val besides = mutableIntStateOf(0)
    lateinit var own: Sky
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity {
        it.setContentView(
          ComposeView(it).apply {
            setContent {
              own = rememberSky()
              Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().drawWithContent { if (drawn.value) drawContent() }) {
                  Box(Modifier.fillMaxSize().sky(own)) {
                    Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawBackdrop() }
                    Glass(own, Modifier.align(Alignment.Center))
                  }
                }
                Canvas(Modifier.size(8.dp)) {
                  drawRect(if (besides.intValue % 2 == 0) Color.Red else Color.Green)
                }
              }
            }
          },
        )
      }
      Thread.sleep(SETTLE_MS)
      onMain { drawn.value = false }
      Thread.sleep(SETTLE_MS)
      onMain { tick.intValue++ }
      var refreshes = 0L
      // The last refreshes may take a while on a busy device. A loop never ends.
      for (attempt in 1..5) {
        val before = own.contentVersion
        repeat(30) {
          onMain { besides.intValue++ }
          Thread.sleep(17)
        }
        refreshes = own.contentVersion - before
        if (refreshes == 0L) break
      }
      assertEquals("refreshes while only something beside the sky moves", 0L, refreshes)
    }
  }

  private fun drag(activity: ComponentActivity) {
    val decor = activity.window.decorView
    val start = SystemClock.uptimeMillis()
    fun touch(action: Int, y: Float) = onMain {
      decor.dispatchTouchEvent(
        MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, 30f, y, 0),
      )
    }
    val from = decor.height * 0.8f
    touch(MotionEvent.ACTION_DOWN, from)
    for (step in 1..10) {
      touch(MotionEvent.ACTION_MOVE, from - step * decor.height * 0.02f)
      Thread.sleep(16)
    }
    touch(MotionEvent.ACTION_UP, from - decor.height * 0.2f)
  }

  private companion object {
    const val SETTLE_MS = 600L
    const val IN_MOVING_LAYER = 2
  }
}
