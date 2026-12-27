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
import androidx.compose.ui.graphics.Color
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
  private enum class Motion { Draw, DrawInLayer, DrawInNestedLayer, Layer, Scroll }

  private enum class Glass { Blur, Scrim, Mirage }

  private class Scene(val motion: Motion, val glass: Glass, val layered: Boolean) {
    val sky = Sky()
    val moved = mutableStateOf(false)
    val scroll = ScrollState(0)
    val shown = mutableStateOf(true)

    /** Read by nothing that draws. */
    val unrelated = mutableIntStateOf(0)

    /** Drawn beside the sky, so that writing it makes a frame. */
    val beside = mutableIntStateOf(0)
    val bounds = Rect()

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
      )
    }

    /** Called on the main thread, and never through a gesture. */
    fun move() {
      if (motion == Motion.Scroll) {
        scroll.dispatchRawDelta(scroll.maxValue.toFloat())
      } else {
        moved.value = true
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
  private fun Scene.glassColor(activity: ComponentActivity): Int? {
    val center = Rect()
    onMain {
      center.set(
        bounds.centerX(),
        bounds.centerY(),
        bounds.centerX() + 1,
        bounds.centerY() + 1,
      )
    }
    if (center.left == 0) return null
    val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    val copied = CountDownLatch(1)
    var result = -1
    PixelCopy.request(
      activity.window,
      center,
      pixel,
      {
        result = it
        copied.countDown()
      },
      main,
    )
    copied.await(5, TimeUnit.SECONDS)
    return if (result == PixelCopy.SUCCESS) pixel.getPixel(0, 0) else null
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
    for (motion in Motion.entries) {
      val name = "$motion under $glass" + if (layered) " in a layer" else ""
      val scene = Scene(motion, glass, layered)
      scene.onScreen { activity ->
        val before = scene.settledColor(activity)
        // A state that changes all the time must not keep the refreshes going once the motion ended.
        scene.whileWritingState {
          onMain(scene::move)
          val after = scene.settledColor(activity)
          assertTrue(
            "$name: the glass kept ${Integer.toHexString(before)}",
            distance(before, after) > MOVED,
          )

          val version = scene.sky.contentVersion
          val frames = frames(activity) { Thread.sleep(1000) }
          assertEquals("$name: frames of a still screen", 0, frames)
          assertEquals("$name: refreshes of a still screen", version, scene.sky.contentVersion)
        }
      }
    }
  }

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
    const val MOVED = 60
  }
}
