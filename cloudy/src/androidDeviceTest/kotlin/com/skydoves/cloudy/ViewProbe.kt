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
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.CaptureProbe
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Temporary, for a measurement in CI. */
internal class ViewProbe {
  private val copier = Handler(HandlerThread("copier").apply { start() }.looper)
  private var shown by mutableStateOf(false)
  private var sky: Sky? = null

  private fun onMain(block: () -> Unit) =
    InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  private fun save(picture: Bitmap, name: String) {
    val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    File(folder).mkdirs()
    File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  private fun paint(canvas: android.graphics.Canvas) {
    canvas.drawColor(android.graphics.Color.YELLOW)
    val paint = android.graphics.Paint().apply { color = android.graphics.Color.BLUE }
    for (i in 0..20 step 2) canvas.drawRect(i * 60f, 0f, i * 60f + 60f, canvas.height.toFloat(), paint)
  }

  @Composable
  private fun Kind(kind: String) = when (kind) {
    "surface" -> AndroidView({ context ->
      SurfaceView(context).apply {
        holder.addCallback(object : SurfaceHolder.Callback {
          override fun surfaceCreated(holder: SurfaceHolder) = Unit
          override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
          override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            val canvas = holder.lockCanvas()
            paint(canvas)
            holder.unlockCanvasAndPost(canvas)
          }
        })
      }
    }, Modifier.fillMaxSize())

    else -> AndroidView({ context ->
      WebView(context).apply {
        // It measures itself to nothing otherwise.
        layoutParams = android.view.ViewGroup.LayoutParams(-1, -1)
        webViewClient = object : android.webkit.WebViewClient() {
          override fun onPageFinished(view: WebView, url: String) {
            Log.i("GLASS", "WEB finished ${view.width}x${view.height} content ${view.contentHeight}")
          }
        }
        val bars = (0..9).joinToString("") {
          "<div style='float:left;width:10vw;height:100vh;background:${if (it % 2 == 0) "blue" else "yellow"}'></div>"
        }
        loadData("<html><body style='margin:0'>$bars</body></html>", "text/html", "utf-8")
      }
    }, Modifier.fillMaxSize())
  }

  /** What a glass in a layer shows of a View with a surface of its own. */
  @Test
  fun pictures() {
    for (kind in listOf("web")) {
      for (glass in listOf("blur", "mirage")) {
        for ((mode, name) in listOf(0 to "main", 2 to "replay", 1 to "product")) {
          CaptureProbe.mode = mode
          shown = true
          ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity {
              it.setContentView(ComposeView(it).apply {
                setContent {
                  if (shown) {
                    val sky = remember { Sky() }.also { s -> this@ViewProbe.sky = s }
                    Box(Modifier.fillMaxSize().background(Color.White)) {
                      Box(Modifier.size(320.dp).sky(sky)) {
                        Kind(kind)
                        val placed = Modifier.offset(60.dp, 60.dp).graphicsLayer().size(160.dp)
                        Box(
                          if (glass == "blur") {
                            placed.cloudy(sky, radius = 12.dp, fallback = BlurFallback.CpuBlur)
                          } else {
                            placed.mirage(sky) {
                              filter(MirageShaders.Duotone) {
                                shadow(Color.Black)
                                highlight(Color.White)
                                amount(1f)
                              }
                            }
                          },
                        )
                      }
                    }
                  }
                }
              })
            }
            Thread.sleep(6000)
            repeat(3) {
              onMain { sky!!.invalidate() }
              Thread.sleep(700)
            }
            val shot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            if (shot != null) {
              val side = minOf(shot.width, shot.height)
              save(Bitmap.createBitmap(shot.copy(Bitmap.Config.ARGB_8888, false), 0, 0, side, side), "view_${kind}_${glass}_$name")
            }
            onMain { shown = false }
            Thread.sleep(100)
          }
          Log.i("GLASS", "PICTURE $kind $glass $name done")
        }
      }
    }
  }

  /** Whether the glass blinks or changes its colors in the frames around a View that comes or goes. */
  @Test
  fun switches() {
    val end = SystemClock.uptimeMillis() + 30 * 60_000
    for (glass in listOf("blur", "mirage")) {
      for ((mode, name) in listOf(0 to "main", 1 to "product")) {
        CaptureProbe.mode = mode
        var there by mutableStateOf(false)
        shown = true
        var missing = 0
        var colored = 0
        var samples = 0
        var switches = 0
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
          lateinit var activity: ComponentActivity
          scenario.onActivity {
            activity = it
            it.setContentView(ComposeView(it).apply {
              setContent {
                if (shown) {
                  val sky = remember { Sky() }
                  Box(Modifier.fillMaxSize().background(Color.Black).sky(sky)) {
                    Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawRect(Color(0xFF00C080)) }
                    // Away from the glass, so that nothing in it has to change.
                    if (there) AndroidView({ c -> View(c).apply { setBackgroundColor(android.graphics.Color.YELLOW) } }, Modifier.size(40.dp))
                    Box(Modifier.align(Alignment.Center).graphicsLayer()) {
                      val placed = Modifier.graphicsLayer().size(120.dp)
                      Box(
                        if (glass == "blur") {
                          placed.cloudy(sky, radius = 12.dp, fallback = BlurFallback.CpuBlur)
                        } else {
                          placed.mirage(sky) {
                            filter(MirageShaders.Duotone) {
                              shadow(Color.Black)
                              highlight(Color.White)
                              amount(1f)
                            }
                          }
                        },
                        contentAlignment = Alignment.Center,
                      ) { Box(Modifier.size(40.dp).background(Color.Red)) }
                    }
                  }
                }
              }
            })
          }
          Thread.sleep(1500)
          fun look(): Pair<Int, Int>? {
            val picture = Bitmap.createBitmap(108, 240, Bitmap.Config.ARGB_8888)
            val done = CountDownLatch(1)
            var code = -1
            PixelCopy.request(activity.window, picture, {
              code = it
              done.countDown()
            }, copier)
            done.await(5, TimeUnit.SECONDS)
            // The red content, and the glass beside it.
            return if (code == PixelCopy.SUCCESS) picture.getPixel(54, 120) to picture.getPixel(43, 120) else null
          }
          val still = look()!!
          Log.i("GLASS", "SWITCH $glass $name still content=${Integer.toHexString(still.first)} glass=${Integer.toHexString(still.second)}")
          for (n in 0 until 60) {
            if (SystemClock.uptimeMillis() > end) break
            onMain { there = !there }
            switches++
            val until = SystemClock.uptimeMillis() + 350
            while (SystemClock.uptimeMillis() < until) {
              val now = look() ?: continue
              samples++
              fun far(a: Int, b: Int) = listOf(0, 8, 16).any { kotlin.math.abs((a shr it and 255) - (b shr it and 255)) > 6 }
              if (far(now.first, still.first)) {
                missing++
                Log.i("GLASS", "BLINK $glass $name n=$n there=$there content=${Integer.toHexString(now.first)}")
              } else if (far(now.second, still.second)) {
                colored++
                Log.i("GLASS", "COLOR $glass $name n=$n there=$there glass=${Integer.toHexString(now.second)}")
              }
            }
          }
          onMain { shown = false }
          Thread.sleep(100)
        }
        Log.i("GLASS", "SUM switch $glass $name: $switches switches, $samples copies, missing=$missing, other color=$colored")
      }
    }
  }
}
