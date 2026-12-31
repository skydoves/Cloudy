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
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import android.graphics.Color as Pixel

@SdkSuppress(minSdkVersion = 33)
internal class BackdropAfterRestTest {
  @Test
  fun glassAndSourceChangeTogetherAfterRest() = afterRest(independent = false)

  @Test
  fun onlyTheSourceChangesInFrontOfAnIndependentLayer() = afterRest(independent = true)

  private fun afterRest(independent: Boolean) {
    val worker = HandlerThread("window-copy").apply { start() }
    try {
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        val sky = Sky()
        var phase by mutableStateOf(0)
        val drawn = BooleanArray(3)
        val done = List(3) { CountDownLatch(1) }
        val frames = arrayOfNulls<Bitmap>(3)
        scenario.onActivity { activity ->
          val decor = activity.window.decorView
          val main = Handler(Looper.getMainLooper())
          fun copyFirst(index: Int) {
            if (!drawn[index]) {
              drawn[index] = true
              // Hold the next UI traversal until the render thread submits this frame.
              main.postAtFrontOfQueue {
                SystemClock.sleep(250)
                val image = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
                PixelCopy.request(activity.window, image, { status ->
                  if (status == PixelCopy.SUCCESS) frames[index] = image
                  done[index].countDown()
                }, Handler(worker.looper))
                done[index].await(4, TimeUnit.SECONDS)
              }
            }
          }

          activity.setContentView(
            ComposeView(activity).apply {
              setContent {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                  Canvas(Modifier.fillMaxSize().sky(sky)) {
                    drawRect(if (phase == 1) Color.White else Color.Black)
                    if (independent) copyFirst(phase)
                  }
                  val card = Modifier.size(120.dp)
                  val glass = if (independent) {
                    card.graphicsLayer {}
                  } else {
                    card.drawWithContent {
                      val index = phase
                      drawContent()
                      copyFirst(index)
                    }
                  }
                  Box(glass.marked(sky))
                }
              }
            },
          )
        }
        for (i in 0..2) {
          if (i > 0) scenario.onActivity { phase = i }
          assertTrue(done[i].await(8, TimeUnit.SECONDS))
          val image = checkNotNull(frames[i])
          if (i == 2) {
            val x = image.width / 2
            val y = image.height / 2
            val source = image.getPixel(image.width / 10, y)
            val glass = image.getPixel(x, y)
            assertTrue("source should be black", Pixel.green(source) < 8)
            assertTrue(
              "stale glass after rest: ${glass.toUInt().toString(16)}",
              Pixel.green(glass) < 8 && Pixel.red(glass) in 56..72,
            )
          }
          Thread.sleep(500)
          if (i == 1) {
            val stable = CountDownLatch(1)
            var copied = false
            scenario.onActivity { activity ->
              PixelCopy.request(activity.window, image, { status ->
                copied = status == PixelCopy.SUCCESS
                stable.countDown()
              }, Handler(worker.looper))
            }
            assertTrue(stable.await(4, TimeUnit.SECONDS) && copied)
            val white = image.getPixel(image.width / 2, image.height / 2)
            assertTrue("the filter must have shown white", Pixel.green(white) in 120..136)
          }
          image.recycle()
        }
      }
    } finally {
      worker.quitSafely()
    }
  }
}
