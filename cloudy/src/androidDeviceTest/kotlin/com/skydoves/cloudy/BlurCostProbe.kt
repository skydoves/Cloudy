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
import android.graphics.LinearGradient
import android.graphics.Shader
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.util.Collections

/** What `cloudy(radius)` costs. Uses the public API only, so that older versions run the same file. */
internal class BlurCostProbe {
  private enum class Scene { Flat, FortyCards, OneCard, BlurredList, BehindADialog }

  /** What changes: nothing in the content, what a layer in it draws, or only the alpha of such a layer. */
  private enum class Change { Beside, Drawing, Alpha }

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private var beside by mutableIntStateOf(0)
  private var drawing by mutableIntStateOf(0)
  private var alpha by mutableIntStateOf(0)
  private var place by mutableIntStateOf(0)
  private var shown by mutableStateOf(true)
  private var lastBlur = 0L
  private var draws = 0
  private var blurs = 0

  private val picture by lazy {
    val soft = Bitmap.createBitmap(400, 240, Bitmap.Config.ARGB_8888)
    val paint = android.graphics.Paint().apply {
      shader = LinearGradient(0f, 0f, 400f, 240f, 0xFF20C0A0.toInt(), 0xFFD04080.toInt(), Shader.TileMode.CLAMP)
    }
    android.graphics.Canvas(soft).drawPaint(paint)
    soft.copy(Bitmap.Config.HARDWARE, false).asImageBitmap()
  }

  private fun Modifier.blurred() = cloudy(radius = 12.dp) {
    if (it is CloudyState.Success.Captured) {
      blurs++
      lastBlur = System.nanoTime()
    }
  }

  /** The part of a content that changes, in a layer of its own unless [flat]. */
  @Composable
  private fun Badge(flat: Boolean = false) = Canvas(
    // An offset in a lambda is a layer as well.
    if (flat) {
      Modifier.size(80.dp, 30.dp)
    } else {
      Modifier.offset { IntOffset(place % 5 * 9, 0) }.size(80.dp, 30.dp)
        .graphicsLayer { this.alpha = 1f - (this@BlurCostProbe.alpha % 10) / 20f }
    },
  ) {
    draws++
    // Another color for each step, so that a copy of the window tells which one the blur shows.
    drawRect(Color(0xFF000000.toInt() or (drawing * 0x070B0D and 0xFFFFFF)))
    drawCircle(Color.White, 12f, Offset((drawing * 7 % 200).toFloat(), 40f))
  }

  @Composable
  private fun Card(n: Int, badge: Boolean) = Column(
    Modifier.fillMaxWidth().padding(8.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(12.dp),
  ) {
    Row {
      Image(picture, null, Modifier.size(100.dp, 60.dp).clip(RoundedCornerShape(8.dp)))
      Column(Modifier.padding(start = 12.dp)) {
        BasicText("A title of card number $n")
        if (badge) Badge()
      }
    }
    BasicText("Some lines of text that wrap, as they do in a real app. They tell what the card is about, and a little more than that.")
  }

  @Composable
  private fun FortyCards() = Row(Modifier.fillMaxSize().background(Color.DarkGray)) {
    repeat(4) { column ->
      Column(Modifier.weight(1f)) {
        repeat(10) { row ->
          Box(Modifier.graphicsLayer {}.padding(4.dp).size(80.dp, 50.dp)) {
            if (row == 5) Badge() else Canvas(Modifier.fillMaxSize()) { drawRect(Color(0xFF3A7BE8)) }
            BasicText("Card $column $row")
          }
        }
      }
    }
  }

  @Composable
  private fun Screen(scene: Scene) = Box(Modifier.fillMaxSize().background(Color.LightGray)) {
    if (shown) {
      when (scene) {
        // No layer inside, so that every version follows it.
        Scene.Flat -> Column(Modifier.align(Alignment.Center).blurred().background(Color.White).padding(12.dp)) {
          Image(picture, null, Modifier.size(200.dp, 120.dp))
          Badge(flat = true)
          BasicText("Some lines of text that wrap, as they do in a real app. They tell what the card is about, and a little more than that.")
        }

        Scene.FortyCards -> Box(Modifier.fillMaxSize().blurred()) { FortyCards() }

        Scene.OneCard -> Box(Modifier.align(Alignment.Center).blurred()) { Card(0, badge = true) }

        Scene.BlurredList -> LazyColumn(Modifier.fillMaxSize()) {
          items(30) { Box(Modifier.blurred()) { Card(it, badge = it == 1) } }
        }

        Scene.BehindADialog -> {
          Box(Modifier.fillMaxSize().blurred()) {
            LazyColumn(Modifier.fillMaxSize()) { items(30) { Card(it, badge = it == 0) } }
          }
          Dialog({}) {
            Column(Modifier.size(240.dp, 160.dp).background(Color.White), horizontalAlignment = Alignment.CenterHorizontally) {
              Spacer(Modifier.height(40.dp))
              BasicText("Loading")
            }
          }
        }
      }
    }
    Canvas(Modifier.size(12.dp)) { drawRect(if (beside % 2 == 0) Color.Red else Color.Green) }
  }

  @Test(timeout = 300_000)
  fun cost() {
    val arguments = InstrumentationRegistry.getArguments()
    val version = arguments.getString("version") ?: "?"
    val variant = arguments.getString("variant") ?: ""
    val switches = runCatching { Class.forName("com.skydoves.cloudy.internal.BlurCost") }.getOrNull()
    val instance = switches?.getField("INSTANCE")?.get(null)
    switches?.getMethod("set", String::class.java)?.invoke(instance, variant)
    val thread = HandlerThread("frame-metrics").apply { start() }
    for (scene in Scene.entries) for (change in Change.entries) {
      if (scene == Scene.Flat && change == Change.Alpha) continue
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        val frames = Collections.synchronizedList(mutableListOf<Double>())
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
          frames += metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1e6
        }
        shown = true
        scenario.onActivity {
          it.setContentView(ComposeView(it).apply { setContent { Screen(scene) } })
          it.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
        }
        fun drive(steps: Int) = repeat(steps) {
          instrumentation.runOnMainSync {
            when (change) {
              Change.Beside -> beside++
              Change.Drawing -> drawing++
              Change.Alpha -> alpha++
            }
          }
          Thread.sleep(24)
        }
        Thread.sleep(1200)
        drive(20)
        frames.clear()
        var cpu = 0L
        var runs = 0
        var made = 0
        val parts = instance?.let { switches.getMethod("getParts").invoke(it) as MutableMap<*, *> }
        // How long the main thread is busy, waiting included. The same for every version.
        var busy = 0L
        var since = 0L
        instrumentation.runOnMainSync {
          android.os.Looper.getMainLooper().setMessageLogging { text ->
            if (text.startsWith(">")) {
              since = System.nanoTime()
            } else if (since != 0L) {
              busy += System.nanoTime() - since
              since = 0L
            }
          }
        }
        instrumentation.runOnMainSync {
          busy = 0L
          since = 0L
          cpu = Debug.threadCpuTimeNanos()
          runs = draws
          made = blurs
          parts?.clear()
        }
        val began = System.nanoTime()
        drive(STEPS)
        val took = (System.nanoTime() - began) / 1e9
        var line = ""
        instrumentation.runOnMainSync {
          cpu = Debug.threadCpuTimeNanos() - cpu
          android.os.Looper.getMainLooper().setMessageLogging(null)
          runs = draws - runs
          made = blurs - made
          line = parts?.entries?.joinToString(" ") { (name, part) ->
            fun value(getter: String) = (part!!.javaClass.getMethod(getter).invoke(part) as Number).toDouble()
            "[${name.toString().replace(' ', '-')} n=${value("getCount").toInt()} cpu=%.2f wall=%.2f]"
              .format(value("getCpu") / 1e6 / STEPS, value("getWall") / 1e6 / STEPS)
          }.orEmpty()
        }
        // The last change counts from here.
        val settled = frames.size
        Thread.sleep(1500)
        val after = frames.size - settled
        Thread.sleep(700)
        val late = frames.size - settled - after
        val seen = frames.take(settled).sorted()
        Log.i(
          "PROBE",
          "BLUR $version ${variant.ifEmpty { "-" }} $scene $change cpu=%.3f busy=%.3f frames=%d total=%.1f runs=%.1f blursPerSecond=%.1f after=%d late=%d %s".format(
            cpu / 1e6 / STEPS,
            busy / 1e6 / STEPS,
            settled,
            seen.getOrElse(seen.size / 2) { 0.0 },
            runs.toDouble() / STEPS,
            made / took,
            after,
            late,
            line,
          ),
        )
        instrumentation.runOnMainSync { shown = false }
      }
    }
    thread.quitSafely()
  }

  /** Reads the pictures on the screen instead of the reported states. Without the top, where [beside] shows. */
  private inner class Eye(private val activity: ComponentActivity, private val handler: Handler) {
    private val copy = Bitmap.createBitmap(270, 540, Bitmap.Config.ARGB_8888)
    private val pixels = IntArray(270 * 540)

    fun look(): Int {
      val decor = activity.window.decorView
      val done = java.util.concurrent.CountDownLatch(1)
      var code = -1
      android.view.PixelCopy.request(
        activity.window,
        android.graphics.Rect(0, decor.height / 10, decor.width, decor.height),
        copy,
        {
          code = it
          done.countDown()
        },
        handler,
      )
      done.await(5, java.util.concurrent.TimeUnit.SECONDS)
      check(code == android.view.PixelCopy.SUCCESS) { "no copy of the window: $code" }
      copy.getPixels(pixels, 0, 270, 0, 0, 270, 540)
      return pixels.contentHashCode()
    }
  }

  /** How often the picture changes while the content does, and how long a single change takes to show. */
  @Test(timeout = 400_000)
  fun seen() {
    val arguments = InstrumentationRegistry.getArguments()
    val version = arguments.getString("version") ?: "?"
    val variant = arguments.getString("variant") ?: ""
    val switches = runCatching { Class.forName("com.skydoves.cloudy.internal.BlurCost") }.getOrNull()
    switches?.getMethod("set", String::class.java)?.invoke(switches.getField("INSTANCE").get(null), variant)
    val thread = HandlerThread("copier").apply { start() }
    val name = "$version ${variant.ifEmpty { "-" }}"
    for (scene in Scene.entries) {
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        lateinit var activity: ComponentActivity
        shown = true
        scenario.onActivity {
          activity = it
          it.setContentView(ComposeView(it).apply { setContent { Screen(scene) } })
        }
        Thread.sleep(1500)
        val eye = Eye(activity, Handler(thread.looper))
        fun drivenBy(change: () -> Unit, block: () -> Unit) {
          val stop = java.util.concurrent.atomic.AtomicBoolean()
          val driver = kotlin.concurrent.thread {
            while (!stop.get()) {
              instrumentation.runOnMainSync(change)
              Thread.sleep(16)
            }
          }
          try {
            block()
          } finally {
            stop.set(true)
            driver.join()
          }
        }
        drivenBy({ drawing++ }) {
          Thread.sleep(500)
          var pictures = 0
          var last = eye.look()
          val from = drawing
          val began = System.nanoTime()
          var longest = 0L
          var changedAt = began
          while (System.nanoTime() - began < 4_000_000_000) {
            val now = eye.look()
            if (now != last) {
              pictures++
              longest = maxOf(longest, System.nanoTime() - changedAt)
              changedAt = System.nanoTime()
            }
            last = now
          }
          longest = maxOf(longest, System.nanoTime() - changedAt)
          Log.i("PROBE", "SEEN $name $scene perSecond=%.1f longestStill=%.0f changesPerSecond=%.1f".format(pictures / 4.0, longest / 1e6, (drawing - from) / 4.0))
        }
        Thread.sleep(1200)
        for (kind in listOf("drawing", "alpha", "place")) {
          if (scene == Scene.Flat && kind != "drawing") continue
          val took = mutableListOf<Double>()
          drivenBy({ beside++ }) {
            repeat(8) {
              Thread.sleep(700)
              val old = eye.look()
              var changed = 0L
              instrumentation.runOnMainSync {
                changed = System.nanoTime()
                when (kind) {
                  "drawing" -> drawing++
                  "alpha" -> alpha++
                  else -> place++
                }
              }
              while (eye.look() == old && System.nanoTime() - changed < 2_000_000_000) Unit
              took += (System.nanoTime() - changed) / 1e6
            }
          }
          Log.i("PROBE", "DELAY $name $scene $kind ${took.joinToString(",") { "%.0f".format(it) }}")
          // Every try ran into the end: this version does not follow such a change.
          if (took.all { it > 1990 }) break
        }
        instrumentation.runOnMainSync { shown = false }
      }
    }
    thread.quitSafely()
  }

  private companion object {
    const val STEPS = 80
  }
}
