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

import android.util.Log
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.Rules
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs

/** Glass items of a list in the sky show what is behind them after a change, and then draw nothing. */
internal class GlassItemsTest {
  private enum class Glass { Blur, Mirage }

  private enum class Start { Scroll, Finger, Resize, AddItem, Backdrop }

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val list = LazyListState()
  private val keys = mutableStateListOf<Int>()
  private var height by mutableIntStateOf(400)
  private var resizes = false
  private var shift by mutableIntStateOf(0)
  private var skyAt = Offset.Zero
  private var skySize = Size.Zero
  private var density = 1f
  private var frames = 0
  private var sky = Sky()

  private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

  private fun Modifier.glass(glass: Glass) = when (glass) {
    Glass.Blur -> cloudy(sky = sky, radius = 8.dp, fallback = BlurFallback.CpuBlur)
    Glass.Mirage -> marked(sky)
  }

  /** Bands that are wide enough for the middle of a glass to have one color. */
  @Composable
  private fun Bands() = Canvas(Modifier.fillMaxSize().graphicsLayer()) {
    val band = 100.dp.toPx()
    for (i in 0..(size.height / band).toInt()) {
      val gray = 40 + (i * 50 + shift) % 200
      drawRect(Color(gray, gray, gray), Offset(0f, i * band), Size(size.width, band))
    }
  }

  @Composable
  private fun Screen(glass: Glass) = Box(
    Modifier.padding(top = 60.dp).size(240.dp, height.dp)
      .onGloballyPositioned {
        skyAt = it.positionOnScreen()
        skySize = Size(it.size.width.toFloat(), it.size.height.toFloat())
      }
      .sky(sky),
  ) {
    Bands()
    LazyColumn(Modifier.fillMaxSize(), list) {
      items(keys.size, { keys[it] }) {
        Box(Modifier.fillMaxWidth().height(50.dp).padding(start = 60.dp)) {
          Box(Modifier.fillMaxSize().glass(glass))
        }
      }
    }
  }

  /** The worst difference between a glass and the backdrop next to it, in the middle of each band. */
  private fun worst(glass: Glass): String? {
    val shot = instrumentation.uiAutomation.takeScreenshot() ?: return "no screenshot"
    val high = if (resizes) height else 400
    if (abs(skySize.height / density - high) > 2) return "the sky is ${skySize.height / density} dp high, not $high"
    var y = MIDDLE * density
    var worst = 0
    var where = ""
    while (y < skySize.height - 8 * density) {
      val row = (skyAt.y + y).toInt()
      val behind = shot.getPixel((skyAt.x + 20 * density).toInt(), row) and 255
      val shown = shot.getPixel((skyAt.x + 150 * density).toInt(), row)
      val red = shown shr 16 and 255
      val blue = shown and 255
      val api = android.os.Build.VERSION.SDK_INT
      val filtered = maxOf(abs(red - behind / 2 - 64), abs(blue - behind / 2))
      val off = when {
        // No shader runs below API 29.
        glass != Glass.Mirage || api < 29 -> maxOf(abs(red - behind), abs(blue - behind))

        // There a list of glasses shows the filter without its gain, on main as well. It still tells the age.
        api < 33 -> minOf(filtered, maxOf(abs(red - minOf(behind + 64, 255)), abs(blue - behind)))

        else -> filtered
      }
      if (off > worst) {
        worst = off
        where = "at ${(y / density).toInt()} dp behind=$behind shown=${Integer.toHexString(shown)}"
      }
      y += 100 * density
    }
    return if (worst > 6) "off by $worst $where" else null
  }

  private fun change(start: Start, round: Int) {
    when (start) {
      Start.Scroll -> repeat(12) {
        onMain { list.dispatchRawDelta(if (round % 2 == 0) 61f else -37f) }
        Thread.sleep(33)
      }

      Start.Finger -> {
        val x = (skyAt.x + skySize.width / 2).toInt()
        val from = (skyAt.y + skySize.height * if (round % 2 == 0) 0.8f else 0.3f).toInt()
        val to = (skyAt.y + skySize.height * if (round % 2 == 0) 0.2f else 0.7f).toInt()
        val output = instrumentation.uiAutomation.executeShellCommand("input swipe $x $from $x $to 200")
        // Read to the end, which waits for the command.
        android.os.ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
      }

      Start.Resize -> onMain { height = if (round % 2 == 0) 300 else 400 }

      Start.AddItem -> onMain { keys.add(1, 1000 + round) }

      Start.Backdrop -> repeat(6) {
        onMain { shift += 30 }
        Thread.sleep(33)
      }
    }
  }

  private fun check(glass: Glass) {
    instrumentation.uiAutomation.executeShellCommand("settings put global hide_error_dialogs 1").close()
    val problems = mutableListOf<String>()
    for (start in Start.entries) {
      resizes = start == Start.Resize
      onMain {
        sky = Sky()
        height = 400
        shift = 0
        keys.clear()
        keys.addAll(0 until 200)
      }
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        scenario.onActivity {
          density = it.resources.displayMetrics.density
          it.setContentView(ComposeView(it).apply { setContent { Box(Modifier.fillMaxSize()) { Screen(glass) } } })
          it.window.decorView.viewTreeObserver
            .addOnDrawListener(ViewTreeObserver.OnDrawListener { frames++ })
        }
        Thread.sleep(2000)
        worst(glass)?.let { problems += "$start at first: $it" }
        repeat(4) { round ->
          change(start, round)
          // A fling goes on after the finger, and one more capture follows a second after its end.
          if (start == Start.Finger) {
            // Once the list stands still, and before the capture that follows a second later.
            var moving = true
            while (moving) {
              val was = list.firstVisibleItemIndex * 100_000 + list.firstVisibleItemScrollOffset
              Thread.sleep(100)
              moving = was != list.firstVisibleItemIndex * 100_000 + list.firstVisibleItemScrollOffset
            }
            Thread.sleep(200)
            val soon = worst(glass)
            Log.i("PROBE", "ITEMS $glass Soon $round picture=${soon ?: "right"} frames=0")
            if (soon != null) problems += "$start $round soon: $soon"
          }
          Thread.sleep(if (start == Start.Finger) 5000 else 2000)
          val picture = worst(glass)
          var before = 0
          var version = 0L
          onMain {
            before = frames
            version = sky.contentVersion
          }
          Thread.sleep(3000)
          var after = 0
          var refreshes = 0L
          onMain {
            after = frames - before
            refreshes = sky.contentVersion - version
          }
          Log.i("PROBE", "ITEMS $glass $start $round at=${list.firstVisibleItemIndex} picture=${picture ?: "right"} frames=$after refreshes=$refreshes")
          if (picture != null) problems += "$start $round: $picture"
          if (after != 0) problems += "$start $round: $after frames, $refreshes refreshes"
        }
      }
    }
    assertEquals(glass.name, emptyList<String>(), problems)
  }

  /** Only measured: what each rule does for a list that was scrolled. The names say what is switched off. */
  @Test(timeout = 900_000)
  fun rulesOneByOne() {
    val ways = listOf(
      Triple(true, true, false) to "nothing",
      Triple(false, true, false) to "reach",
      Triple(true, false, false) to "skip",
      Triple(false, false, false) to "reach+skip",
      Triple(false, true, true) to "reach, old refresh",
      Triple(false, false, true) to "reach+skip, old refresh",
      Triple(true, false, true) to "skip, old refresh",
    )
    try {
      for ((rules, off) in ways) {
        Rules.reachesOverlays = rules.first
        Rules.skipsUnplaced = rules.second
        Rules.refreshesMissed = rules.third
        for (start in listOf(Start.Scroll, Start.Finger)) {
          resizes = false
          onMain {
            sky = Sky()
            height = 400
            shift = 0
            keys.clear()
            keys.addAll(0 until 200)
          }
          ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity {
              density = it.resources.displayMetrics.density
              it.setContentView(ComposeView(it).apply { setContent { Box(Modifier.fillMaxSize()) { Screen(Glass.Mirage) } } })
              it.window.decorView.viewTreeObserver
                .addOnDrawListener(ViewTreeObserver.OnDrawListener { frames++ })
            }
            Thread.sleep(1500)
            val seen = (0..1).map { round ->
              change(start, round)
              // A scroll without an end counts for five seconds.
              Thread.sleep(6500)
              val picture = worst(Glass.Mirage)
              var before = 0
              onMain { before = frames }
              Thread.sleep(5000)
              var after = 0
              onMain { after = frames - before }
              "frames=$after picture=${picture ?: "right"}"
            }
            Log.i("PROBE", "RULES off=[$off] $start $seen")
          }
        }
      }
    } finally {
      Rules.reachesOverlays = true
      Rules.skipsUnplaced = true
      Rules.refreshesMissed = false
    }
  }

  /** How a glass is kept off the screen. */
  private enum class Hidden { NotPlaced, ParentDoesNotDraw }

  private var hidden by mutableStateOf(true)

  @Composable
  private fun SomeAreHidden(glass: Glass, how: Hidden) = Box(
    Modifier.padding(top = 60.dp).size(240.dp, 400.dp)
      .onGloballyPositioned {
        skyAt = it.positionOnScreen()
        skySize = Size(it.size.width.toFloat(), it.size.height.toFloat())
      }
      .sky(sky),
  ) {
    Bands()
    val layer = Modifier.graphicsLayer()
    Box(Modifier.fillMaxSize().then(layer)) {
      repeat(8) { i ->
        val place = Modifier.padding(start = 60.dp, top = (i * 50).dp).fillMaxWidth().height(50.dp)
        val off = i % 4 == 1
        val hiding = when {
          !off -> Modifier

          how == Hidden.NotPlaced -> Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) { if (!hidden) placeable.place(0, 0) }
          }

          else -> Modifier.drawWithContent { if (!hidden) drawContent() }
        }
        // Without a layer of its own, like an item that is not placed yet.
        Box(place.then(hiding)) { Box(Modifier.fillMaxSize().then(if (off) Modifier else layer).glass(glass)) }
      }
    }
  }

  /** A glass that is not on the screen keeps nothing busy, and shows the newest backdrop once it is. */
  private fun checkHidden(glass: Glass) {
    instrumentation.uiAutomation.executeShellCommand("settings put global hide_error_dialogs 1").close()
    val problems = mutableListOf<String>()
    for (how in Hidden.entries) {
      onMain {
        sky = Sky()
        shift = 0
        hidden = true
      }
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        scenario.onActivity {
          density = it.resources.displayMetrics.density
          it.setContentView(ComposeView(it).apply { setContent { Box(Modifier.fillMaxSize()) { SomeAreHidden(glass, how) } } })
          it.window.decorView.viewTreeObserver
            .addOnDrawListener(ViewTreeObserver.OnDrawListener { frames++ })
        }
        fun look(step: String, seconds: Int, picture: Boolean) {
          Thread.sleep(2000)
          val wrong = if (picture) worst(glass) else null
          var before = 0
          onMain { before = frames }
          Thread.sleep(seconds * 1000L)
          var after = 0
          onMain { after = frames - before }
          Log.i("PROBE", "HIDDEN $glass $how $step picture=${wrong ?: "right"} frames=$after")
          if (wrong != null) problems += "$how $step: $wrong"
          if (after != 0) problems += "$how $step: $after frames"
        }
        look("at first", 10, picture = false)
        change(Start.Backdrop, 0)
        look("after a change", 10, picture = false)
        onMain { sky.invalidate() }
        look("after invalidate", 10, picture = false)
        onMain { hidden = false }
        look("shown", 3, picture = true)
        onMain { hidden = true }
        Thread.sleep(500)
        change(Start.Backdrop, 1)
        Thread.sleep(1000)
        onMain { hidden = false }
        look("shown again", 3, picture = true)
      }
    }
    assertEquals(glass.name, emptyList<String>(), problems)
  }

  @Test(timeout = 700_000)
  fun blurOffTheScreen() = checkHidden(Glass.Blur)

  @Test(timeout = 700_000)
  fun mirageOffTheScreen() = checkHidden(Glass.Mirage)

  @Test(timeout = 700_000)
  fun blur() = check(Glass.Blur)

  @Test(timeout = 700_000)
  fun mirage() = check(Glass.Mirage)

  private companion object {
    /** In a band, away from its edges and from the edge between two glasses. */
    const val MIDDLE = 62
  }
}
