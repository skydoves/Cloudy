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
import android.os.SystemClock
import android.util.Log
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.CaptureProbe
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** Temporary, for a measurement in CI. */
internal class LayerProbe {
  private val copier = Handler(HandlerThread("copier").apply { start() }.looper)
  private var shown by mutableStateOf(true)
  private var there by mutableStateOf(true)
  private var step by mutableFloatStateOf(0f)

  private fun onMain(block: () -> Unit) =
    InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  private fun Modifier.glass(sky: Sky, mirage: Boolean) = if (mirage) {
    mirage(sky) {
      filter(MirageShaders.Duotone) {
        shadow(Color.Black)
        highlight(Color.White)
        amount(1f)
      }
    }
  } else {
    cloudy(sky, radius = 12.dp, fallback = BlurFallback.CpuBlur)
  }

  @Composable
  private fun Stripes(modifier: Modifier) = Canvas(modifier) {
    drawRect(Color(0xFF3355AA))
    for (i in 0..8 step 2) drawRect(Color.Yellow, Offset(i * size.width / 9, 0f), Size(size.width / 9, size.height))
  }

  private fun show(
    mirage: Boolean,
    backdrop: @Composable () -> Unit,
    test: (ComponentActivity) -> Unit,
  ) = ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
    lateinit var activity: ComponentActivity
    shown = true
    scenario.onActivity {
      activity = it
      it.setContentView(ComposeView(it).apply {
        setContent {
          if (shown) {
            val sky = remember { Sky() }
            Box(Modifier.fillMaxSize().background(Color.White).sky(sky)) {
              Canvas(Modifier.fillMaxSize()) { drawRect(Color.White) }
              backdrop()
              Box(Modifier.offset(40.dp, 60.dp).graphicsLayer().size(240.dp).glass(sky, mirage))
            }
          }
        }
      })
    }
    Thread.sleep(1200)
    test(activity)
    onMain { shown = false }
    Thread.sleep(100)
  }

  private fun shot(activity: ComponentActivity): Bitmap? {
    val picture = Bitmap.createBitmap(activity.window.decorView.width, activity.window.decorView.height, Bitmap.Config.ARGB_8888)
    val done = CountDownLatch(1)
    var code = -1
    PixelCopy.request(activity.window, picture, {
      code = it
      done.countDown()
    }, copier)
    done.await(5, TimeUnit.SECONDS)
    return picture.takeIf { code == PixelCopy.SUCCESS }
  }

  private fun save(picture: Bitmap, name: String) {
    val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    File(folder).mkdirs()
    File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  @Test
  fun pictures() {
    for (mirage in listOf(false, true)) {
      for ((mode, name) in listOf(0 to "main", 2 to "replay", 1 to "product")) {
        CaptureProbe.mode = mode
        show(mirage, {
          Stripes(Modifier.offset(50.dp, 80.dp).size(90.dp).graphicsLayer(translationX = 200f, alpha = 0.5f))
          Stripes(Modifier.offset(80.dp, 190.dp).size(90.dp).graphicsLayer(rotationZ = 30f, scaleX = 1.5f, alpha = 0.7f))
        }) {
          val picture = shot(it)!!
          save(Bitmap.createBitmap(picture, 0, 0, picture.width, minOf(picture.height, picture.width * 11 / 10)), "layer_${if (mirage) "mirage" else "blur"}_$name")
        }
      }
    }
  }

  /** How many of the captures of a scene that moves are replays. */
  @Test
  fun share() {
    val card: @Composable (Modifier) -> Unit = { Stripes(it.size(120.dp)) }
    val scenes: Map<String, @Composable () -> Unit> = mapOf(
      "fade in place" to { card(Modifier.offset(60.dp, 90.dp).graphicsLayer { alpha = 1f - step / 2 }) },
      "swipe by offset" to { card(Modifier.offset { IntOffset((step * 400).toInt(), 200) }) },
      "swipe by layer, opaque" to { card(Modifier.graphicsLayer { translationX = step * 400 }) },
      "swipe by layer, fading" to { card(Modifier.graphicsLayer { translationX = step * 400; alpha = 1f - step / 2 }) },
      "button that shrinks" to { card(Modifier.offset(60.dp, 90.dp).graphicsLayer { scaleX = 1f - step / 10; scaleY = scaleX }) },
      "button that shrinks and fades" to { card(Modifier.offset(60.dp, 90.dp).graphicsLayer { scaleX = 1f - step / 10; scaleY = scaleX; alpha = 1f - step / 2 }) },
      "grows and fades" to { card(Modifier.offset(60.dp, 90.dp).graphicsLayer { scaleX = 1f + step / 2; scaleY = scaleX; alpha = 1f - step / 2 }) },
      "turns and fades" to { card(Modifier.offset(60.dp, 90.dp).graphicsLayer { rotationZ = step * 90; alpha = 1f - step / 2 }) },
      "AnimatedVisibility fade and slide" to { AnimatedVisibility(there, enter = fadeIn(tween(300)) + slideInHorizontally(tween(300)), exit = fadeOut(tween(300)) + slideOutHorizontally(tween(300))) { card(Modifier) } },
      "AnimatedVisibility fade and scale" to { AnimatedVisibility(there, enter = fadeIn(tween(300)) + scaleIn(tween(300), 0.8f), exit = fadeOut(tween(300)) + scaleOut(tween(300), 0.8f)) { card(Modifier) } },
      "list items that come and go" to {
        LazyColumn(Modifier.fillMaxSize()) {
          items(if (there) listOf(1, 2, 3) else listOf(1, 3), key = { it }) { card(Modifier.animateItem()) }
        }
      },
    )
    CaptureProbe.mode = 1
    for ((name, scene) in scenes) {
      step = 0f
      there = true
      show(false, scene) {
        CaptureProbe.replayed = 0
        CaptureProbe.asBefore = 0
        repeat(4) { n ->
          onMain { there = !there }
          repeat(20) { i ->
            onMain { step = if (n % 2 == 0) (i + 1) / 20f else 1f - (i + 1) / 20f }
            Thread.sleep(17)
          }
        }
        Thread.sleep(500)
      }
      Log.i("GLASS", "SHARE $name: replayed=${CaptureProbe.replayed} as before=${CaptureProbe.asBefore}")
    }
  }

  /** A card behind the window, not behind the looked-at pixels, makes the way of capturing change all the time. */
  @Test
  fun switching() {
    for (mirage in listOf(false, true)) {
      for ((mode, name) in listOf(0 to "main", 1 to "product")) {
        CaptureProbe.mode = mode
        CaptureProbe.replayed = 0
        CaptureProbe.asBefore = 0
        var other = 0
        var samples = 0
        step = 0f
        show(mirage, {
          Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawRect(Color(0xFF00C080)) }
          Stripes(Modifier.offset(0.dp, 400.dp).size(90.dp).graphicsLayer {
            translationX = step * 300
            // Opaque in every other step.
            alpha = if ((step * 60).toInt() % 2 == 0) 1f else 0.5f
          })
        }) { activity ->
          fun look(): Int? {
            val picture = Bitmap.createBitmap(108, 240, Bitmap.Config.ARGB_8888)
            val done = CountDownLatch(1)
            var code = -1
            PixelCopy.request(activity.window, picture, {
              code = it
              done.countDown()
            }, copier)
            done.await(5, TimeUnit.SECONDS)
            return if (code == PixelCopy.SUCCESS) picture.getPixel(40, 45) else null
          }
          val still = look()!!
          val end = SystemClock.uptimeMillis() + 60_000
          var n = 0
          while (n < 600 && SystemClock.uptimeMillis() < end) {
            onMain { step = (n % 60) / 60f }
            n++
            repeat(2) {
              val now = look()
              if (now != null) {
                samples++
                if (listOf(0, 8, 16).any { abs((now shr it and 255) - (still shr it and 255)) > 6 }) {
                  other++
                  if (other < 6) Log.i("GLASS", "COLOR mirage=$mirage $name n=$n ${Integer.toHexString(now)} instead of ${Integer.toHexString(still)}")
                }
              }
            }
          }
          Log.i("GLASS", "SUM switching mirage=$mirage $name: $n steps, $samples copies, other color or missing=$other, replayed=${CaptureProbe.replayed} as before=${CaptureProbe.asBefore}")
        }
      }
    }
  }
}
