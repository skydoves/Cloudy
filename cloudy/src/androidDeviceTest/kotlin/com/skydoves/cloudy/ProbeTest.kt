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
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import android.view.PixelCopy
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.Probe
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.random.Random

/** Temporary, for a measurement in CI. */
@SdkSuppress(minSdkVersion = 26)
internal class ProbeTest {
  private val tick = mutableIntStateOf(0)
  private val besides = mutableIntStateOf(0)
  private val unrelated = mutableIntStateOf(0)
  private val main = Handler(Looper.getMainLooper())
  private val copier = Handler(HandlerThread("copier").apply { start() }.looper)

  @Volatile private var drawRuns = 0
  private val frames = AtomicInteger()

  /** Only the library of this branch has the switch. */
  private val code = InstrumentationRegistry.getArguments().getString("code") ?: "pr"
  private val cases = if (code == "pr") listOf("a+b", "a+b without hiding") else listOf(code)

  private fun set(c: Int) {
    Probe.hide = c != 1
  }

  private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  private fun say(line: String) = line.chunked(3500).forEach { Log.i("PROBE", it) }

  private fun show(content: @Composable () -> Unit, test: (ComponentActivity) -> Unit) =
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var activity: ComponentActivity
      val listener = Window.OnFrameMetricsAvailableListener { _, _: FrameMetrics, _ -> frames.incrementAndGet() }
      scenario.onActivity {
        activity = it
        it.window.addOnFrameMetricsAvailableListener(listener, copier)
        it.setContentView(ComposeView(it).apply { setContent { content() } })
      }
      Thread.sleep(800)
      test(activity)
    }

  /** The whole window, made small, in one copy. */
  private fun copy(activity: ComponentActivity): Pair<Int, Bitmap> {
    val picture = Bitmap.createBitmap(108, 240, Bitmap.Config.ARGB_8888)
    val done = CountDownLatch(1)
    var code = -1
    PixelCopy.request(activity.window, picture, { code = it; done.countDown() }, copier)
    done.await(5, TimeUnit.SECONDS)
    return code to picture
  }

  private fun hex(color: Int) = Integer.toHexString(color)

  /** The same place in the same layers, with a glass or with a plain box. */
  @Composable
  private fun TwoLayers(glass: Boolean) {
    val sky = androidx.compose.runtime.remember { Sky() }
    Box(Modifier.fillMaxSize().background(Color.Black).sky(sky)) {
      Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        Probe.log { "backdrop ${tick.intValue}" }
        drawRect(if (tick.intValue % 2 == 0) Color.Black else Color.White)
      }
      Box(Modifier.align(Alignment.Center).graphicsLayer()) {
        val box = Modifier.graphicsLayer().size(120.dp)
        Box(if (glass) box.cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur) else box) {
          Canvas(Modifier.fillMaxSize()) { drawRect(Color.Red) }
        }
      }
    }
  }

  @Test
  fun probeTwoLayers() {
    Probe.on = true
    val names = cases + "no glass"
    val wrong = IntArray(names.size)
    val samples = IntArray(names.size)
    val rounds = IntArray(names.size)
    val captures = IntArray(names.size)
    repeat(30) { launch ->
      for ((c, name) in names.withIndex()) {
        set(c)
        tick.intValue = 0
        val before = Probe.captures
        show({ TwoLayers(glass = name != "no glass") }) { activity ->
          repeat(6) { round ->
            repeat(1 + round) {
              onMain { tick.intValue++ }
              Thread.sleep(17)
            }
            val start = SystemClock.uptimeMillis()
            val seen = mutableListOf<String>()
            var bad = 0
            var good = 0
            var n = 0
            while (n < 6 || (bad > 0 && good < 3 && SystemClock.uptimeMillis() - start < 3000)) {
              val at = SystemClock.uptimeMillis() - start
              val drawn = frames.get()
              val (code, picture) = copy(activity)
              val color = picture.getPixel(54, 120)
              samples[c]++
              n++
              seen += "$at ms frame $drawn code=$code glass=${hex(color)} beside=${hex(picture.getPixel(10, 60))}"
              if (color == android.graphics.Color.RED) {
                good++
              } else {
                good = 0
                bad++
                wrong[c]++
                if (bad == 1) {
                  val asked = SystemClock.uptimeMillis()
                  var lag = 0L
                  onMain {
                    lag = SystemClock.uptimeMillis() - asked
                    say("STEPS main thread behind by $lag ms ${Probe.take()}")
                  }
                  save(picture, "wrong_${name.replace(' ', '-')}_${launch}_$round")
                }
              }
              Thread.sleep(if (bad > 0) 8 else 40)
            }
            if (bad > 0) {
              rounds[c]++
              say("WRONG $name launch=$launch round=$round tick=${tick.intValue} $seen")
            }
          }
        }
        captures[c] += Probe.captures - before
      }
    }
    for ((c, name) in names.withIndex()) say("SUM glass $name wrong=${wrong[c]} of ${samples[c]} copies, in ${rounds[c]} of 180 rounds, captures=${captures[c]}")
  }

  private fun save(picture: Bitmap, name: String) {
    val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    File(folder).mkdirs()
    File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  /** The scene of drawBlocksWithSideEffectsStayStill. */
  @Composable
  private fun SideEffects(glass: String, layered: Boolean) {
    val sky = androidx.compose.runtime.remember { Sky() }
    Box(Modifier.fillMaxSize().background(Color.Gray)) {
      val placed = Modifier.align(Alignment.Center)
      val card: @Composable (Modifier) -> Unit = { modifier ->
        val box = modifier.size(120.dp)
        Box(
          when (glass) {
            "blur" -> box.cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur)
            "scrim" -> box.cloudy(sky = sky, radius = 12.dp)
            else -> box.mirage(sky = sky) { filter(MirageShaders.Duotone) { amount(1f) } }
          },
        ) { Canvas(Modifier.size(8.dp)) { drawRect(if (besides.intValue % 2 == 0) Color.White else Color.Black) } }
      }
      Box(Modifier.fillMaxSize().sky(sky)) {
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
          drawRuns++
          drawRect(Color.Black)
          drawCircle(Color.White, Random.nextFloat() * 9f, Offset(20f, size.height - 20f))
        }
        if (layered) card(placed.graphicsLayer())
      }
      if (!layered) card(placed)
    }
  }

  @Test
  fun probeDrawBlocks() {
    Probe.on = false
    for ((c, name) in cases.withIndex()) {
      set(c)
      var extra = 0
      var count = 0
      for (glass in listOf("blur", "scrim", "mirage")) {
        for (layered in listOf(false, true)) {
          repeat(5) { n ->
            count++
            show({ SideEffects(glass, layered) }) {
              Thread.sleep(700)
              val done = AtomicBoolean()
              val writer = thread {
                while (!done.get()) {
                  onMain { unrelated.intValue++ }
                  Thread.sleep(16)
                }
              }
              repeat(10) {
                onMain { besides.intValue++ }
                Thread.sleep(20)
              }
              val moved = SystemClock.uptimeMillis()
              Thread.sleep(500)
              val asked = SystemClock.uptimeMillis()
              val runs = drawRuns
              val drawn = frames.get()
              var lag = 0L
              onMain { lag = SystemClock.uptimeMillis() - asked }
              val seen = mutableListOf<String>()
              var last = runs
              var lastFrame = drawn
              while (SystemClock.uptimeMillis() - asked < 3000) {
                val now = drawRuns
                val frame = frames.get()
                if (now != last || frame != lastFrame) seen += "${SystemClock.uptimeMillis() - moved} ms runs+${now - last} frames+${frame - lastFrame}"
                last = now
                lastFrame = frame
                Thread.sleep(2)
              }
              done.set(true)
              writer.join()
              if (last != runs) {
                extra++
                say("EXTRA $name $glass layered=$layered n=$n main thread behind by $lag ms $seen")
              }
            }
          }
        }
      }
      say("SUM blocks $name extra=$extra of $count")
    }
  }
}
