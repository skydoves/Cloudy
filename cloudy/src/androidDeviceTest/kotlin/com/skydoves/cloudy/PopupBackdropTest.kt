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
import android.graphics.Rect
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A glass in a window of its own shows the part of the sky that lies behind it.
 *
 * The glass stands on black and changes nothing, so the screen looks the same with it and without it,
 * unless the glass samples another part.
 */
@SdkSuppress(minSdkVersion = 26)
internal class PopupBackdropTest {

  private enum class Glass { Overlay, Blur, Mirage }

  private enum class Host { SameWindow, Popup, Dialog }

  private class Scene(val glass: Glass, val host: Host) {
    val sky = Sky()
    val scroll = ScrollState(0)
    var shown by mutableStateOf(true)
    var place by mutableStateOf(IntOffset(90, 300))

    /** How far the backdrop moved without a scroll. */
    var shift by mutableFloatStateOf(0f)

    /** Drawn beside the sky, so that it changes the screen but not the backdrop. */
    var beside by mutableFloatStateOf(0f)
    var dialogWindow: Window? = null
    private var card: Pair<View, LayoutCoordinates>? = null

    @Volatile
    var draws = 0

    @Volatile
    var glassDraws = 0

    @Composable
    fun Screen() = Box(Modifier.fillMaxSize().background(Color.Gray)) {
      Box(Modifier.fillMaxSize().padding(start = 12.dp, top = 40.dp).sky(sky)) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
          Canvas(Modifier.fillMaxWidth().height(3000.dp)) {
            draws++
            // One pixel further is one step of a color.
            drawRect(ramp(Color.Red, Offset(shift, 0f), Offset(255f, 0f)))
            drawRect(
              ramp(Color.Green, Offset(0f, shift), Offset(0f, 255f)),
              blendMode = BlendMode.Plus,
            )
          }
        }
      }
      Canvas(Modifier.size(12.dp)) { drawRect(Color.Blue, Offset(beside, 0f)) }
      if (shown) {
        when (host) {
          Host.SameWindow -> Card(Modifier.padding(start = 40.dp, top = 160.dp))

          Host.Popup -> Popup(offset = place) { Card() }

          Host.Dialog -> Dialog(onDismissRequest = {}) {
            val window = (LocalView.current.parent as DialogWindowProvider).window
            SideEffect {
              window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
              window.setWindowAnimations(0)
              dialogWindow = window
            }
            Card()
          }
        }
      }
    }

    private fun ramp(color: Color, start: Offset, size: Offset) =
      Brush.linearGradient(listOf(Color.Black, color), start, start + size, TileMode.Mirror)

    @Composable
    private fun Card(modifier: Modifier = Modifier) {
      val view = LocalView.current
      Box(
        modifier.size(100.dp)
          .onGloballyPositioned { card = view to it }
          .drawBehind {
            draws++
            glassDraws++
          }
          .background(Color.Black)
          .then(
            when (glass) {
              Glass.Overlay -> Modifier.cloudy(sky, radius = 0.dp)
              Glass.Blur -> Modifier.cloudy(sky, radius = 2.dp, fallback = BlurFallback.CpuBlur)
              Glass.Mirage -> Modifier.mirage(sky) { filter(Same) }
            },
          ),
      )
    }

    /** Where the glass is on the screen, without its edges. */
    fun bounds(): Rect {
      val (view, coordinates) = checkNotNull(card)
      val window = IntArray(2)
      view.getLocationOnScreen(window)
      val inWindow = coordinates.positionInRoot()
      val left = window[0] + inWindow.x.roundToInt()
      val top = window[1] + inWindow.y.roundToInt()
      return Rect(left, top, left + coordinates.size.width, top + coordinates.size.height)
        .apply { inset(width() / 5, height() / 5) }
    }
  }

  private val instrumentation = InstrumentationRegistry.getInstrumentation()

  private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

  private fun Scene.run(test: (ComponentActivity) -> Unit) {
    assumeTrue(glass != Glass.Mirage || Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var activity: ComponentActivity
      scenario.onActivity {
        activity = it
        it.window.setWindowAnimations(0)
        it.setContentView(ComposeView(it).apply { setContent { Screen() } })
      }
      test(activity)
    }
  }

  /** Waits until nothing draws anymore, and fails when something always does. */
  private fun Scene.settle(name: String) {
    val deadline = SystemClock.uptimeMillis() + 20_000
    while (SystemClock.uptimeMillis() < deadline) {
      val before = draws
      SystemClock.sleep(700)
      if (draws == before && before > 0) return
    }
    error("$name: a still screen keeps drawing")
  }

  /** A busy emulator sometimes returns no screenshot. */
  private fun screenshot(): Bitmap {
    repeat(5) {
      val shot = instrumentation.uiAutomation.takeScreenshot()
      if (shot != null) return shot.copy(Bitmap.Config.ARGB_8888, false)
      SystemClock.sleep(500)
    }
    error("the device returned no screenshot")
  }

  /**
   * A screenshot of a screen that stayed the same for two seconds. The CPU blur of an old Android runs beside
   * the frames, so on a busy device it may come later than [settle] waits.
   */
  private fun stillScreenshot(name: String): Bitmap {
    var last = screenshot()
    var since = SystemClock.uptimeMillis()
    val deadline = since + 30_000
    while (SystemClock.uptimeMillis() < deadline) {
      SystemClock.sleep(500)
      val next = screenshot()
      if (!next.sameAs(last)) {
        last = next
        since = SystemClock.uptimeMillis()
      } else if (SystemClock.uptimeMillis() - since >= 2_000) {
        return next
      }
    }
    error("$name: the screen keeps changing")
  }

  /** Compares the glass with what the screen shows there once the glass is gone. */
  private fun Scene.assertShowsWhatIsBehind(step: String) {
    val name = "$glass in $host, $step"
    settle(name)
    lateinit var bounds: Rect
    onMain { bounds = bounds() }
    val glass = stillScreenshot(name)
    onMain { shown = false }
    settle(name)
    val behind = stillScreenshot(name)
    val blue = (bounds.top until bounds.bottom step 3).sumOf { y ->
      (bounds.left until bounds.right step 3).count { x -> behind.getPixel(x, y) and 0xFF >= 8 }
    }
    Log.i("CENTER", "$name: $blue blue points at $bounds")
    if (blue > 0) keep(name, glass, behind)
    var difference = 0L
    var count = 0
    for (y in bounds.top until bounds.bottom step 3) {
      for (x in bounds.left until bounds.right step 3) {
        val a = glass.getPixel(x, y)
        val b = behind.getPixel(x, y)
        // The backdrop has no blue. A system dialog above the scene would make both pictures the same.
        assertTrue("$name: another window covers the scene", b and 0xFF < 8)
        for (shift in listOf(16, 8, 0)) {
          difference += abs((a shr shift and 0xFF) - (b shr shift and 0xFF))
        }
        count++
      }
    }
    val pixels = difference.toDouble() / count
    assertTrue("$name: about $pixels pixels off at $bounds", pixels < 3)
    onMain { shown = true }
    settle(name)
  }

  private fun shell(command: String): String =
    ParcelFileDescriptor.AutoCloseInputStream(
      instrumentation.uiAutomation.executeShellCommand(command),
    ).use { it.readBytes().decodeToString() }

  private fun keep(name: String, vararg shots: Bitmap) {
    val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
    val file = name.replace(Regex("[^A-Za-z]+"), "-")
    if (folder != null) {
      File(folder).mkdirs()
      shots.forEachIndexed { i, shot ->
        File(folder, "center_${file}_$i.png").outputStream().use {
          shot.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
      }
    }
    for (line in shell("dumpsys window windows").lines()) {
      if ("Window #" in line || "mOwnerUid" in line || "mCurrentFocus" in line || "Frames:" in line) {
        Log.i("CENTER", line.trim())
      }
    }
  }

  private fun forEachGlass(host: Host, test: Scene.(ComponentActivity) -> Unit) {
    for (glass in Glass.entries) {
      if (glass == Glass.Mirage && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) continue
      val scene = Scene(glass, host)
      scene.run { scene.test(it) }
    }
  }

  @Test
  fun sameWindow() = forEachGlass(Host.SameWindow) { followsTheScroll() }

  @Test
  fun popup() = forEachGlass(Host.Popup) { followsTheScroll() }

  @Test
  fun dialog() = forEachGlass(Host.Dialog) { followsTheScroll() }

  /** Neither a touch nor `Sky.invalidate()` tells of the change, as in an animation. */
  @Test
  fun popupOverAnAnimation() = forEachGlass(Host.Popup) { followsAnAnimation() }

  @Test
  fun dialogOverAnAnimation() = forEachGlass(Host.Dialog) { followsAnAnimation() }

  private fun Scene.followsAnAnimation() {
    settle("$glass in $host")
    repeat(10) {
      onMain { shift += 9f }
      SystemClock.sleep(16)
    }
    assertShowsWhatIsBehind("after an animation")
  }

  private fun Scene.followsTheScroll() {
    assertShowsWhatIsBehind("at first")
    onMain { scroll.dispatchRawDelta(333f) }
    assertShowsWhatIsBehind("after a scroll")
  }

  @Test
  fun popupThatMoves() = forEachGlass(Host.Popup) {
    settle("$glass in $host")
    onMain { place = IntOffset(217, 555) }
    // Not again after hiding it, which would place it anew.
    assertShowsWhatIsBehind("after it moved")
  }

  @Test
  fun dialogWhoseWindowMoves() = forEachGlass(Host.Dialog) {
    settle("$glass in $host")
    onMain { checkNotNull(dialogWindow).move(x = 61, y = 207) }
    assertShowsWhatIsBehind("after its window moved")
  }

  /** Such as split screen, or a rotation that the activity handles. */
  @Test
  fun skyWhoseWindowChanges() = forEachGlass(Host.Dialog) { activity ->
    settle("$glass in $host")
    onMain {
      checkNotNull(dialogWindow).move(x = 61, y = 407)
      activity.window.setLayout(800, 1300)
      activity.window.move(x = 47, y = 133)
    }
    assertShowsWhatIsBehind("after the window of the sky moved")
  }

  private fun Window.move(x: Int, y: Int) {
    attributes = attributes.apply {
      gravity = Gravity.TOP or Gravity.START
      this.x = x
      this.y = y
    }
  }

  /** A glass in the window of its sky sets the measure. */
  @Test
  fun aMovingBackdropRefreshesNoMoreThanInTheSameWindow() {
    var usual = 0L
    val scene = Scene(Glass.Overlay, Host.SameWindow)
    scene.run { usual = scene.costOf { scene.shift += 3f }.first }
    assertTrue("$usual refreshes in the same window", usual >= CHANGES / 2)
    for (host in listOf(Host.Popup, Host.Dialog)) {
      forEachGlass(host) {
        val (refreshes, glassDraws) = costOf { shift += 3f }
        val counts = "$glass in $host: $refreshes refreshes (usually $usual), $glassDraws draws"
        assertTrue(counts, refreshes <= usual + 8)
        // The window of the glass may draw before that of the sky, and then draws again.
        assertTrue(counts, glassDraws <= 2 * refreshes + 16)
      }
    }
  }

  @Test
  fun aChangeBesideTheBackdropRefreshesNothing() {
    for (host in listOf(Host.Popup, Host.Dialog)) {
      forEachGlass(host) {
        val (refreshes, glassDraws) = costOf { beside = (beside + 1f) % 9f }
        val counts = "$glass in $host: $refreshes refreshes, $glassDraws draws for $CHANGES changes"
        assertTrue(counts, refreshes <= 2)
        assertTrue(counts, glassDraws <= 4)
      }
    }
  }

  /** How often the captures were refreshed and the glass was drawn for [CHANGES] frames with a [change]. */
  private fun Scene.costOf(change: () -> Unit): Pair<Long, Int> {
    settle("$glass in $host")
    val version = sky.contentVersion
    val before = glassDraws
    repeat(CHANGES) {
      val drawn = CountDownLatch(1)
      onMain {
        change()
        // The second callback runs after the frame that shows the change.
        val frames = Choreographer.getInstance()
        frames.postFrameCallback { frames.postFrameCallback { drawn.countDown() } }
      }
      assertTrue("no frame came", drawn.await(10, TimeUnit.SECONDS))
    }
    settle("$glass in $host")
    return sky.contentVersion - version to glassDraws - before
  }

  /** [settle] ends it when the glass never comes to rest. */
  @Test
  fun aStillPopupDrawsNothing() = forEachGlass(Host.Popup) { drawsNothing() }

  @Test
  fun aStillDialogDrawsNothing() = forEachGlass(Host.Dialog) { drawsNothing() }

  private fun Scene.drawsNothing() {
    // The glass has to come to rest after a change too, not only after it appeared.
    onMain { shift += 90f }
    settle("$glass in $host")
    val before = draws
    val version = sky.contentVersion
    SystemClock.sleep(2000)
    assertEquals("$glass in $host: draws of a still screen", before, draws)
    assertEquals("$glass in $host: refreshes of a still screen", version, sky.contentVersion)
  }
}

private const val CHANGES = 40

private class PopupUniforms : ShaderUniforms()

private val Same = MirageShader.imageFilter("same", ::PopupUniforms) { content, xy ->
  content.eval(xy)
}
