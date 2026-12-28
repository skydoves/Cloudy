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
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.Choreographer
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The backdrop shows something else for one frame and goes back right after it, before Cloudy could compare
 * that frame. A glass that captured it must not keep it.
 */
@SdkSuppress(minSdkVersion = 26) // The window is copied.
internal class BackdropReturnTest {

  private enum class Change { Draw, Layer }

  private var white by mutableStateOf(false)
  private var follows by mutableStateOf(true)
  private var blurState by mutableStateOf<CloudyState?>(null)
  private val scroll = NestedScrollDispatcher()
  private val main = Handler(Looper.getMainLooper())
  private lateinit var sky: Sky

  private fun onMain(block: () -> Unit) =
    InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  @Composable
  private fun Screen(change: Change, layered: Boolean) {
    val current = rememberSky(followsContent = follows)
    sky = current
    Box(Modifier.fillMaxSize().sky(current)) {
      val connection = object : NestedScrollConnection {}
      Box(Modifier.fillMaxSize().background(Color.Black).nestedScroll(connection, scroll)) {
        when (change) {
          Change.Draw -> Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            drawRect(if (white) Color.White else Color.Black)
          }

          Change.Layer -> Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = if (white) 1f else 0f }
              .background(Color.White),
          )
        }
      }
      // Their captures have different sizes.
      val layer = if (layered) Modifier.graphicsLayer() else Modifier
      Box(
        Modifier.align(Alignment.TopCenter).then(layer).size(100.dp)
          .cloudy(sky = current, radius = 6.dp, fallback = BlurFallback.CpuBlur) { blurState = it },
      )
      Box(
        Modifier.align(Alignment.BottomCenter).then(layer).size(100.dp)
          .cloudy(sky = current, radius = 40.dp, fallback = BlurFallback.CpuBlur),
      )
      Box(
        Modifier.align(Alignment.Center).then(layer).size(100.dp).mirage(sky = current) {
          filter(MirageShaders.Duotone) {
            shadow(Color.Black)
            highlight(Color.White)
            amount(1f)
          }
        },
      ) {
        // An app often shows what the blur reports, which makes one more frame.
        Canvas(Modifier.size(4.dp)) { if (blurState is CloudyState.Loading) drawRect(Color.Red) }
      }
    }
  }

  private fun show(change: Change, layered: Boolean = false, test: (ComponentActivity) -> Unit) =
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var activity: ComponentActivity
      scenario.onActivity {
        activity = it
        it.setContentView(ComposeView(it).apply { setContent { Screen(change, layered) } })
      }
      Thread.sleep(SETTLE_MS)
      test(activity)
    }

  /** How bright the three glasses are, from the top to the bottom. */
  private fun glasses(activity: ComponentActivity): List<Int> {
    val density = activity.resources.displayMetrics.density
    val content = activity.findViewById<android.view.View>(android.R.id.content)
    val place = IntArray(2)
    onMain { content.getLocationInWindow(place) }
    val x = place[0] + content.width / 2
    val half = (50 * density).toInt()
    return listOf(half, content.height / 2, content.height - half).map {
      val y = place[1] + it
      val pixel = activity.window.copyPixels(Rect(x, y, x + 1, y + 1)).getPixel(0, 0)
      android.graphics.Color.green(pixel)
    }
  }

  private fun assertGlassesShow(name: String, activity: ComponentActivity) {
    val start = SystemClock.uptimeMillis()
    val samples = mutableListOf<String>()
    var colors: List<Int>
    var at: Long
    do {
      // A frame from before can have the right color.
      Thread.sleep(SETTLE_MS)
      // Copying the window can take seconds on a busy device, so the last copy has to start late enough.
      at = SystemClock.uptimeMillis() - start
      colors = glasses(activity)
      samples += "$at ms: $colors"
    } while (!shown(colors) && at < 4000)
    assertTrue("$name: the backdrop is ${if (white) "white" else "black"}: $samples", shown(colors))
  }

  private fun shown(colors: List<Int>) = colors.all { if (white) it > 200 else it < 55 }

  /**
   * Changes the backdrop, back in the frame after that, and again in a message that already waits when that
   * frame is drawn. The first change starts the motion, so the captures get the second one.
   */
  private fun changeWithAFrameOfBefore() {
    val before = white
    white = !before
    val frames = Choreographer.getInstance()
    frames.postFrameCallback {
      frames.postFrameCallback {
        white = before
        // For this frame, not the next one.
        Snapshot.sendApplyNotifications()
        val again = Message.obtain(main) { white = !before }
        // The frame may schedule the next one, which holds back all other messages.
        again.isAsynchronous = true
        main.sendMessageAtFrontOfQueue(again)
      }
    }
  }

  private fun assertStandsStill(name: String) {
    var version: Long
    var attempt = 0
    // The last frames may take a while. A loop never ends.
    do {
      version = sky.contentVersion
      Thread.sleep(SETTLE_MS)
    } while (version != sky.contentVersion && ++attempt < 6)
    assertEquals("$name: refreshes of a still screen", version, sky.contentVersion)
  }

  private fun returns(change: Change, layered: Boolean) = show(change, layered) { activity ->
    repeat(4) { round ->
      val name = "$change layered=$layered round $round"
      onMain { changeWithAFrameOfBefore() }
      assertGlassesShow(name, activity)
      assertStandsStill(name)
    }
  }

  @Test
  fun drawing() = returns(Change.Draw, layered = false)

  @Test
  fun drawingBehindLayers() = returns(Change.Draw, layered = true)

  @Test
  fun layer() = returns(Change.Layer, layered = false)

  @Test
  fun layerBehindLayers() = returns(Change.Layer, layered = true)

  /** There is no comparing for a while after a scroll. */
  @Test
  fun whileAScrollRests() = show(Change.Draw) { activity ->
    onMain { white = true }
    assertGlassesShow("changed", activity)
    onMain {
      scroll.dispatchPreScroll(Offset(0f, 1f), NestedScrollSource.UserInput)
      white = false
    }
    assertGlassesShow("scrolled", activity)
    onMain {
      // Until the comparing that waits is due before the next frame.
      Thread.sleep(SCROLL_REST_MS)
      white = true
    }
    assertGlassesShow("went back", activity)
    assertStandsStill("after a scroll")
  }

  @Test
  fun rightAfterSwitchingOn() = show(Change.Draw) { activity ->
    repeat(4) { round ->
      onMain { follows = false }
      Thread.sleep(SETTLE_MS)
      onMain {
        follows = true
        changeWithAFrameOfBefore()
      }
      assertGlassesShow("round $round", activity)
      assertStandsStill("round $round")
    }
  }

  private companion object {
    const val SETTLE_MS = 500L

    /** Longer than a scroll without an end keeps the comparison waiting. */
    const val SCROLL_REST_MS = 5100L
  }
}
