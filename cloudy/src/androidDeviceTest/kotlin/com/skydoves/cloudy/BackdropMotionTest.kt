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

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.PixelCopy
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import android.graphics.Color as AndroidColor

/**
 * A glass follows a backdrop that moves without a call to [Sky.invalidate], and costs nothing once the
 * backdrop stands still.
 *
 * A compose test rule drives the frames itself, so this counts those of a plain activity.
 */
@SdkSuppress(minSdkVersion = 26) // PixelCopy
internal class BackdropMotionTest {

  /** What turns the backdrop behind the glass from black to white. */
  private enum class Motion {
    Draw,
    DrawInLayer,
    DrawInNestedLayer,
    Layer,
    Scroll,
    Fade,
    NewGradient,
    ReusedPath,
    SideEffects,
  }

  private enum class Glass { Blur, Scrim, Mirage }

  private class Scene(val motion: Motion, val glass: Glass, val layered: Boolean) {
    val sky = Sky()
    val moved = mutableStateOf(false)

    /** How bright a [Motion.Fade] backdrop is, up to 255. */
    val level = mutableIntStateOf(0)
    val scroll = ScrollState(0)
    val shown = mutableStateOf(true)

    /** Read by nothing that draws. */
    val unrelated = mutableIntStateOf(0)

    /** Drawn beside the sky, so that writing it makes a frame. */
    val beside = mutableIntStateOf(0)
    val bounds = Rect()
    private val path = Path()
    private val written = mutableIntStateOf(0)

    @Volatile
    var drawRuns = 0

    @Composable
    fun Screen() = Box(Modifier.fillMaxSize().background(Color.Gray)) {
      if (shown.value) {
        Box(Modifier.fillMaxSize().sky(sky)) {
          Backdrop()
          if (layered) Card(Modifier.align(Alignment.Center).graphicsLayer())
        }
        if (!layered) Card(Modifier.align(Alignment.Center))
      }
      Canvas(Modifier.size(8.dp)) {
        val even = beside.intValue % 2 == 0
        drawRect(if (even) Color.Red else Color.Blue)
      }
    }

    @Composable
    private fun Backdrop() = when (motion) {
      Motion.Draw -> Canvas(Modifier.fillMaxSize()) { drawRect(shade(moved.value)) }

      Motion.DrawInLayer -> Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        drawRect(shade(moved.value))
      }

      Motion.DrawInNestedLayer -> Box(Modifier.fillMaxSize().graphicsLayer()) {
        Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawRect(shade(moved.value)) }
      }

      Motion.Layer -> Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(
          Modifier.fillMaxSize()
            .graphicsLayer { translationY = if (moved.value) 0f else size.height }
            .background(Color.White),
        )
      }

      // Black at the glass, so that its color settles.
      Motion.SideEffects -> Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        drawRuns++
        written.intValue = drawRuns
        drawRect(Color.Black)
        drawCircle(Color.White, Random.nextFloat() * 9f, Offset(20f, size.height - 20f))
      }

      Motion.NewGradient -> Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        drawRect(Brush.verticalGradient(listOf(shade(moved.value), shade(moved.value))))
      }

      Motion.ReusedPath -> Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        drawRect(Color.Black)
        path.rewind()
        path.addRect(if (moved.value) size.toRect() else Size(1f, 1f).toRect())
        drawPath(path, Color.White)
      }

      Motion.Fade -> Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val gray = level.intValue
        drawRect(Color(gray, gray, gray))
      }

      Motion.Scroll -> Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        Box(Modifier.fillMaxWidth().height(2000.dp).background(Color.Black))
        Box(Modifier.fillMaxWidth().height(2000.dp).background(Color.White))
      }
    }

    private fun shade(white: Boolean) = if (white) Color.White else Color.Black

    @Composable
    private fun Card(modifier: Modifier) {
      val placed = modifier.size(120.dp).onGloballyPositioned {
        val box = it.boundsInWindow()
        bounds.set(box.left.toInt(), box.top.toInt(), box.right.toInt(), box.bottom.toInt())
      }
      Box(
        when (glass) {
          Glass.Blur -> placed.cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur)

          Glass.Scrim -> placed.cloudy(sky = sky, radius = 12.dp)

          Glass.Mirage -> placed.mirage(sky = sky) {
            filter(MirageShaders.Duotone) {
              shadow(Color.Blue)
              highlight(Color.Green)
              amount(1f)
            }
          }
        },
      ) {
        // Such as a progress indicator on the glass.
        Canvas(Modifier.size(8.dp)) { drawRect(shade(beside.intValue % 2 == 0)) }
      }
    }

    /** Called on the main thread, and never through a gesture. */
    fun move() {
      when (motion) {
        Motion.Scroll -> scroll.dispatchRawDelta(scroll.maxValue.toFloat())
        Motion.Fade -> level.intValue = 255
        else -> moved.value = true
      }
    }
  }

  private val main = Handler(Looper.getMainLooper())

  private fun onMain(block: () -> Unit) =
    InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  private fun Scene.onScreen(test: (ComponentActivity) -> Unit) {
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var activity: ComponentActivity
      scenario.onActivity {
        activity = it
        it.setContentView(ComposeView(it).apply { setContent { Screen() } })
      }
      test(activity)
    }
  }

  /** The middle of the glass as the window shows it, or `null` when the window cannot be read yet. */
  private fun Scene.glassColor(activity: ComponentActivity): Int? = colors(activity)?.second

  /** The colors of the backdrop and of the glass in the same frame. */
  private fun Scene.colors(activity: ComponentActivity): Pair<Int, Int>? {
    val center = Rect()
    onMain {
      center.set(
        bounds.centerX(),
        bounds.top - BESIDE,
        bounds.centerX() + 1,
        bounds.centerY(),
      )
    }
    if (center.left == 0) return null
    val column = Bitmap.createBitmap(1, center.height(), Bitmap.Config.ARGB_8888)
    val copied = CountDownLatch(1)
    var result = -1
    PixelCopy.request(
      activity.window,
      center,
      column,
      {
        result = it
        copied.countDown()
      },
      main,
    )
    copied.await(5, TimeUnit.SECONDS)
    if (result != PixelCopy.SUCCESS) return null
    return column.getPixel(0, 0) to column.getPixel(0, column.height - 1)
  }

  /** Waits until the glass kept one color for a while, which includes the end of a running blur. */
  private fun Scene.settledColor(activity: ComponentActivity): Int {
    var color: Int? = null
    var since = 0
    repeat(100) {
      Thread.sleep(100)
      val now = glassColor(activity)
      since = if (now != null && now == color) since + 1 else 0
      color = now
      if (since >= SETTLED) return checkNotNull(color)
    }
    error("the glass never settled")
  }

  private fun distance(a: Int, b: Int) = abs(AndroidColor.red(a) - AndroidColor.red(b)) +
    abs(AndroidColor.green(a) - AndroidColor.green(b)) +
    abs(AndroidColor.blue(a) - AndroidColor.blue(b))

  /** Frames the window draws during [block]. */
  private fun frames(activity: ComponentActivity, block: () -> Unit): Int {
    val count = AtomicInteger()
    val listener = Window.OnFrameMetricsAvailableListener { _, _: FrameMetrics, _ ->
      count.incrementAndGet()
    }
    onMain { activity.window.addOnFrameMetricsAvailableListener(listener, main) }
    block()
    onMain { activity.window.removeOnFrameMetricsAvailableListener(listener) }
    return count.get()
  }

  private fun check(glass: Glass, layered: Boolean) {
    for (motion in Motion.entries - Motion.SideEffects) {
      val name = "$motion under $glass" + if (layered) " in a layer" else ""
      val scene = Scene(motion, glass, layered)
      scene.onScreen { activity ->
        val before = scene.settledColor(activity)
        // A state that changes all the time must not keep the refreshes going once the motion ended.
        scene.whileWritingState {
          onMain(scene::move)
          // A busy device may take a while.
          val deadline = SystemClock.uptimeMillis() + 5000
          while (SystemClock.uptimeMillis() < deadline) {
            val color = scene.glassColor(activity)
            if (color != null && distance(before, color) > MOVED) break
            Thread.sleep(50)
          }
          val after = scene.settledColor(activity)
          assertTrue(
            "$name: the glass kept ${Integer.toHexString(before)}",
            distance(before, after) > MOVED,
          )

          // The last frames may take a while. A loop never ends.
          var version = 0L
          var frames = 0
          for (attempt in 1..6) {
            version = scene.sky.contentVersion
            frames = frames(activity) { Thread.sleep(1000) }
            if (frames == 0) break
          }
          assertEquals("$name: frames of a still screen", 0, frames)
          assertEquals("$name: refreshes of a still screen", version, scene.sky.contentVersion)
        }

        // Only the glass itself moves. The first frame after a motion still belongs to it.
        scene.moveOnGlass(2)
        Thread.sleep(200)
        val version = scene.sky.contentVersion
        val drawn = frames(activity) { scene.moveOnGlass(30) }
        assertTrue("$name: the test made $drawn frames", drawn > 10)
        assertEquals("$name: refreshes for the glass itself", version, scene.sky.contentVersion)
      }
    }
  }

  private fun Scene.moveOnGlass(frames: Int) = repeat(frames) {
    onMain { beside.intValue++ }
    Thread.sleep(20)
  }

  /** The glass shows the backdrop of the same frame, also when that starts to move after a rest. */
  private fun checkLag(glass: Glass, layered: Boolean) {
    val scene = Scene(Motion.Fade, glass, layered)
    scene.onScreen { activity ->
      val dark = AndroidColor.green(scene.settledColor(activity))
      onMain { scene.level.intValue = 240 }
      val bright = AndroidColor.green(scene.settledColor(activity))
      onMain { scene.level.intValue = 0 }
      scene.settledColor(activity)
      scene.moveOnGlass(10)

      val lags = (1..24).mapNotNull { step ->
        onMain { scene.level.intValue = step * 10 }
        val (backdrop, shown) = scene.colors(activity) ?: return@mapNotNull null
        val level = (AndroidColor.green(shown) - dark) * 240f / (bright - dark)
        ((AndroidColor.green(backdrop) - level) / 10).roundToInt()
      }
      println("LAG $glass layered=$layered $lags")
      // That a rest is over shows in the first frame of the motion, or in the next one on a busy device.
      assertTrue(
        "$glass: frames behind: $lags",
        lags.size > 12 && lags.all { it <= 1 } && lags.count { it == 1 } <= 3,
      )
    }
  }

  /** Below API 28 a capture ends after its frame. */
  @Test
  @SdkSuppress(minSdkVersion = 28)
  fun scrimKeepsUp() = checkLag(Glass.Scrim, layered = false)

  /** The GL filter of the versions in between finishes a frame or two later. */
  @Test
  @SdkSuppress(minSdkVersion = 33)
  fun mirageInALayerKeepsUp() = checkLag(Glass.Mirage, layered = true)

  /** Runs [block] while another thread keeps writing a state that nothing draws. */
  private fun Scene.whileWritingState(block: () -> Unit) {
    // Not an interrupt: runOnMainSync swallows it.
    val done = AtomicBoolean()
    val writer = thread {
      while (!done.get()) {
        onMain { unrelated.intValue++ }
        Thread.sleep(16)
      }
    }
    try {
      block()
    } finally {
      done.set(true)
      writer.join()
    }
  }

  @Test
  fun blur() = check(Glass.Blur, layered = false)

  @Test
  fun blurInALayer() = check(Glass.Blur, layered = true)

  @Test
  fun scrim() = check(Glass.Scrim, layered = false)

  @Test
  fun mirage() = check(Glass.Mirage, layered = false)

  @Test
  fun mirageInALayer() = check(Glass.Mirage, layered = true)

  /** A change that arrives while the blur of the frame before it still runs. */
  @Test
  fun blurCatchesTheLastChange() {
    val scene = Scene(Motion.DrawInLayer, Glass.Blur, layered = false)
    scene.onScreen { activity ->
      val black = scene.settledColor(activity)
      repeat(8) { round ->
        val white = round % 2 == 0
        repeat(5) {
          onMain { scene.beside.intValue++ }
          Thread.sleep(16)
        }
        // From within a frame, so that the next one comes while the blur of this one runs.
        onMain {
          scene.beside.intValue++
          main.postDelayed({ scene.moved.value = white }, 16)
        }
        val color = scene.settledColor(activity)
        assertEquals("round $round", white, distance(black, color) > MOVED)
      }
    }
  }

  /**
   * Comparing runs the draw blocks of the backdrop again. One that writes a state, or draws something else
   * each time, must not keep the screen drawing.
   */
  @Test
  fun drawBlocksWithSideEffectsStayStill() {
    for (glass in Glass.entries) {
      for (layered in listOf(false, true)) {
        val name = "$glass layered=$layered"
        val scene = Scene(Motion.SideEffects, glass, layered)
        scene.onScreen { activity ->
          scene.settledColor(activity)
          scene.whileWritingState {
            scene.moveOnGlass(10)
            Thread.sleep(500)
            val runs = scene.drawRuns
            val frames = frames(activity) { Thread.sleep(1000) }
            assertEquals("$name: frames of a still screen", 0, frames)
            assertEquals("$name: runs of the draw block on a still screen", runs, scene.drawRuns)
            val moved = frames(activity) { scene.moveOnGlass(30) }
            println("RUNS $name frames=$moved runs=${scene.drawRuns - runs}")
          }
        }
      }
    }
  }

  @Test
  fun probeDrawBlocks() {
    val probe = com.skydoves.cloudy.internal.Probe
    val names = listOf("all on", "compare late", "no last refresh", "no refresh on attach", "all off")
    for ((c, name) in names.withIndex()) {
      probe.front = c != 1 && c != 4
      probe.settle = c != 2 && c != 4
      probe.attach = c != 3 && c != 4
      for (glass in Glass.entries) {
        for (layered in listOf(false, true)) {
          var extra = 0
          repeat(4) { n ->
            val scene = Scene(Motion.SideEffects, glass, layered)
            scene.onScreen { activity ->
              scene.settledColor(activity)
              scene.whileWritingState {
                scene.moveOnGlass(10)
                val moved = SystemClock.uptimeMillis()
                Thread.sleep(500)
                val asked = SystemClock.uptimeMillis()
                val runs = scene.drawRuns
                var lag = 0L
                onMain { lag = SystemClock.uptimeMillis() - asked }
                val seen = mutableListOf<String>()
                var last = runs
                repeat(2) {
                  val count = AtomicInteger()
                  val listener = Window.OnFrameMetricsAvailableListener { _, _: FrameMetrics, _ -> count.incrementAndGet() }
                  onMain { activity.window.addOnFrameMetricsAvailableListener(listener, main) }
                  val end = SystemClock.uptimeMillis() + 1000
                  while (SystemClock.uptimeMillis() < end) {
                    val now = scene.drawRuns
                    if (now != last) seen += "${SystemClock.uptimeMillis() - moved}ms +${now - last}"
                    last = now
                    Thread.sleep(2)
                  }
                  onMain { activity.window.removeOnFrameMetricsAvailableListener(listener) }
                  seen += "frames=${count.get()}"
                }
                if (last != runs) {
                  extra++
                  android.util.Log.i("PROBE", "EXTRA $name $glass layered=$layered n=$n main thread behind by $lag ms $seen")
                }
              }
            }
          }
          android.util.Log.i("PROBE", "SUM blocks $name $glass layered=$layered extra=$extra of 4")
        }
      }
    }
  }

  @Test
  fun stopsWatchingWithTheSky() {
    val scene = Scene(Motion.DrawInLayer, Glass.Mirage, layered = false)
    scene.onScreen { activity ->
      scene.settledColor(activity)
      onMain { scene.shown.value = false }
      Thread.sleep(500)
      val version = scene.sky.contentVersion
      val frames = frames(activity) {
        repeat(20) {
          onMain { scene.beside.intValue++ }
          Thread.sleep(32)
        }
      }
      assertTrue("the test made no frames", frames > 0)
      assertEquals(version, scene.sky.contentVersion)
    }
  }

  private companion object {
    const val SETTLED = 5

    /** How far above the glass its backdrop is looked at, in pixels. */
    const val BESIDE = 20
    const val MOVED = 60
  }
}
