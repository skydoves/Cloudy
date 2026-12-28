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
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.CaptureProbe
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Temporary, for a measurement in CI: whether the glass keeps up as well as before. */
internal class KeepsUpProbe {
  private var level by mutableIntStateOf(0)
  private var goal by mutableIntStateOf(0)
  private var shown by mutableStateOf(true)

  /** New pictures of the CPU blur, as the glass reports them. */
  private var pictures = 0
  private val frames = AtomicInteger()
  private val copier = Handler(HandlerThread("copier").apply { start() }.looper)
  private val instrumentation = InstrumentationRegistry.getInstrumentation()

  private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

  @Composable
  private fun Screen(blur: Boolean) {
    if (!shown) return
    val sky = rememberSky()
    LaunchedEffect(goal) { while (level < goal) withFrameNanos { level += 2 } }
    Box(Modifier.fillMaxSize().sky(sky)) {
      Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawRect(Color(level, level, level)) }
      Box(Modifier.align(Alignment.Center).graphicsLayer()) {
        Box(
          Modifier.graphicsLayer().size(120.dp).cloudy(
            sky = sky,
            radius = 12.dp,
            fallback = if (blur) BlurFallback.CpuBlur else BlurFallback.ColorOverlay(Color.Black.copy(alpha = 0.5f)),
            onStateChanged = { if (it is CloudyState.Success.Captured) pictures++ },
          ),
        )
      }
    }
  }

  /** The backdrop and the glass in one frame. */
  private fun look(activity: ComponentActivity, blur: Boolean): Pair<Int, Int>? {
    val view = activity.window.decorView
    val row = Bitmap.createBitmap(view.width / 2, 1, Bitmap.Config.ARGB_8888)
    val done = CountDownLatch(1)
    var code = -1
    val middle = view.height / 2
    PixelCopy.request(activity.window, Rect(0, middle, view.width / 2, middle + 1), row, {
      code = it
      done.countDown()
    }, copier)
    done.await(5, TimeUnit.SECONDS)
    if (code != PixelCopy.SUCCESS) return null
    val glass = row.getPixel(row.width - 3, 0) and 255
    return (row.getPixel(20, 0) and 255) to if (blur) glass else glass * 2
  }

  @Test
  fun follow() {
    val version = InstrumentationRegistry.getArguments().getString("version") ?: "?"
    for (blur in listOf(true, false)) {
      onMain {
        level = 0
        goal = 0
        shown = true
      }
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        lateinit var activity: ComponentActivity
        scenario.onActivity {
          activity = it
          it.window.addOnFrameMetricsAvailableListener({ _, _, _ -> frames.incrementAndGet() }, copier)
          it.setContentView(ComposeView(it).apply { setContent { Screen(blur) } })
        }
        Thread.sleep(1500)
        // One change after the other for 100 steps.
        frames.set(0)
        onMain {
          pictures = 0
          CaptureProbe.captures = 0
          goal = 200
        }
        val start = SystemClock.uptimeMillis()
        val late = mutableListOf<Int>()
        while (level < 196 && SystemClock.uptimeMillis() < start + 30_000) {
          look(activity, blur)?.let { (behind, glass) -> if (behind in 4..196) late += (behind - glass + 1) / 2 }
          Thread.sleep(25)
        }
        val took = SystemClock.uptimeMillis() - start
        val seen = "steps=${level / 2} ms=$took frames=${frames.get()} captures=${CaptureProbe.captures} pictures=$pictures"
        late.sort()
        val step = took / 100.0
        Log.i(
          "GLASS",
          "SUM $version blur=$blur moving $seen looks=${late.size} late steps p50=${late.getOrNull(late.size / 2)} " +
            "p90=${late.getOrNull(late.size * 9 / 10)} max=${late.lastOrNull()} msPerStep=%.1f".format(step),
        )
        // How long until the last change shows, after short motions.
        val waits = mutableListOf<Long>()
        onMain {
          goal = 0
          level = 0
        }
        Thread.sleep(1500)
        frames.set(0)
        onMain {
          pictures = 0
          CaptureProbe.captures = 0
        }
        repeat(12) { round ->
          val target = (round + 1) * 16
          onMain { goal = target }
          while (level < target) Thread.sleep(2)
          val since = SystemClock.uptimeMillis()
          while (SystemClock.uptimeMillis() < since + 3000) {
            val (_, glass) = look(activity, blur) ?: continue
            if (kotlin.math.abs(glass - target) <= 1) break
          }
          waits += SystemClock.uptimeMillis() - since
          Thread.sleep(400)
        }
        waits.sort()
        Log.i(
          "GLASS",
          "SUM $version blur=$blur stopping frames=${frames.get()} captures=${CaptureProbe.captures} pictures=$pictures " +
            "wait ms p50=${waits[6]} p90=${waits[10]} max=${waits.last()}",
        )
        onMain { shown = false }
        Thread.sleep(100)
      }
    }
  }
}
