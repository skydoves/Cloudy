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
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import android.graphics.Color as AndroidColor

/**
 * The very first frame of a screen whose backdrop sits in a layer of its own and whose glass is there from
 * the start. The backdrop around the glass has to be on screen, and so does the blur.
 *
 * A compose test rule only shows settled frames, so this reads the window of a plain activity while the
 * main thread is held after the first frame.
 */
@SdkSuppress(minSdkVersion = 26)
internal class FirstFrameBackdropTest {

  private enum class Backdrop { Layer, Scroll, Lazy }

  private enum class Glass { Blur, Scrim, Plain, Mirage }

  @Composable
  private fun Row(index: Int) = Box(
    Modifier.fillMaxWidth().height(ROW).background(
      if (index % 2 ==
        0
      ) {
        Color.Red
      } else {
        Color.White
      },
    ),
  )

  @Composable
  private fun Rows(backdrop: Backdrop) = when (backdrop) {
    Backdrop.Layer -> Column(Modifier.fillMaxSize().graphicsLayer { translationY = 1f }) {
      repeat(ROWS) { Row(it) }
    }

    Backdrop.Scroll -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
      repeat(ROWS) { Row(it) }
    }

    Backdrop.Lazy -> LazyColumn(Modifier.fillMaxSize()) { items(ROWS) { Row(it) } }
  }

  private fun Modifier.duotone(sky: Sky): Modifier = mirage(sky = sky) {
    filter(MirageShaders.Duotone) {
      shadow(Color.Blue)
      highlight(Color.Green)
      amount(1f)
    }
  }

  private val glassBounds = Rect()

  @Composable
  private fun Scene(backdrop: Backdrop, glass: Glass, inside: Boolean) {
    val sky = rememberSky()

    @Composable
    fun Card(modifier: Modifier) {
      val placed = modifier.size(160.dp).onGloballyPositioned {
        val bounds = it.boundsInWindow()
        glassBounds.set(
          bounds.left.toInt(),
          bounds.top.toInt(),
          bounds.right.toInt(),
          bounds.bottom.toInt(),
        )
      }
      Box(
        when (glass) {
          Glass.Blur -> placed.cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur)
          Glass.Scrim -> placed.cloudy(sky = sky, radius = 12.dp)
          Glass.Plain -> placed.cloudy(sky = sky, radius = 0.dp)
          Glass.Mirage -> placed.duotone(sky)
        },
      )
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
      Box(Modifier.fillMaxSize().sky(sky)) {
        Rows(backdrop)
        if (inside) Card(Modifier.align(Alignment.Center))
      }
      if (!inside) Card(Modifier.align(Alignment.Center))
    }
  }

  /** The window right after its first frame. The main thread is held, so no second frame can follow. */
  private fun firstFrame(content: @Composable () -> Unit): Bitmap {
    val copies = HandlerThread("first-frame").apply { start() }
    var frame: Bitmap? = null
    val done = CountDownLatch(1)
    try {
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        scenario.onActivity { activity ->
          activity.setContentView(ComposeView(activity).apply { setContent(content) })
          val decor = activity.window.decorView
          decor.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
              override fun onPreDraw(): Boolean {
                if (glassBounds.isEmpty) return true
                decor.viewTreeObserver.removeOnPreDrawListener(this)
                Handler(Looper.getMainLooper()).postAtFrontOfQueue {
                  frame = copyWindow(activity, Handler(copies.looper))
                  done.countDown()
                }
                return true
              }
            },
          )
        }
        assertTrue("no frame was drawn", done.await(30, TimeUnit.SECONDS))
      }
    } finally {
      copies.quitSafely()
    }
    return checkNotNull(frame) { "the window could not be copied" }
  }

  private fun copyWindow(activity: ComponentActivity, handler: Handler): Bitmap? {
    val decor = activity.window.decorView
    val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
    // The render thread may still be busy with the frame.
    SystemClock.sleep(FRAME_SETTLE_MS)
    repeat(10) {
      val copied = CountDownLatch(1)
      var result = -1
      PixelCopy.request(
        activity.window,
        bitmap,
        {
          result = it
          copied.countDown()
        },
        handler,
      )
      copied.await(5, TimeUnit.SECONDS)
      if (result == PixelCopy.SUCCESS) return bitmap
      SystemClock.sleep(FRAME_SETTLE_MS)
    }
    return null
  }

  private fun check(glass: Glass, inside: Boolean = false) {
    for (backdrop in Backdrop.entries) {
      glassBounds.setEmpty()
      val frame = firstFrame { Scene(backdrop, glass, inside) }
      val name = "$backdrop under $glass"
      // Beside the glass and over its whole height, every pixel belongs to a row.
      val beside = glassBounds.left / 2
      val rows = (glassBounds.top until glassBounds.bottom).map { frame.getPixel(beside, it) }
      assertEquals("$name: pixels without backdrop", 0, rows.count { AndroidColor.red(it) < 200 })
      assertTrue("$name: red rows", rows.any { AndroidColor.green(it) < 50 })
      assertTrue("$name: white rows", rows.any { AndroidColor.green(it) > 200 })

      if (glass == Glass.Blur) {
        val blended = (glassBounds.top until glassBounds.bottom).count {
          AndroidColor.green(frame.getPixel(glassBounds.centerX(), it)) in 50..200
        }
        assertTrue("$name: blurred pixels in the first frame, was $blended", blended > 20)
      }
    }
  }

  @Test
  fun blur() = check(Glass.Blur)

  @Test
  fun blurInsideTheSky() = check(Glass.Blur, inside = true)

  @Test
  fun scrim() = check(Glass.Scrim)

  @Test
  fun plainBackdrop() = check(Glass.Plain)

  @Test
  fun mirage() = check(Glass.Mirage)

  private companion object {
    const val ROWS = 40
    val ROW = 40.dp
    const val FRAME_SETTLE_MS = 300L
  }
}
