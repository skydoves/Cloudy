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
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** Temporary: whether a number of black and white cells can be read below one, two and three glasses. */
internal class BitsProbeTest {
  private enum class Kind { Cloudy, Mark, Mixed }

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private var number by mutableIntStateOf(0)
  private lateinit var skies: List<Sky>

  /** The same number in four columns of three by four cells. */
  @Composable
  private fun Number() = Canvas(Modifier.size((COLUMN * 4).dp, (CELL * 4).dp)) {
    val cell = CELL.dp.toPx()
    for (column in 0..3) {
      for (bit in 0..11) {
        val at = Offset((column * 3 + bit % 3) * cell, (bit / 3) * cell)
        drawRect(if (number shr bit and 1 == 1) Color.White else Color.Black, at, Size(cell, cell))
      }
    }
  }

  private fun Modifier.glass(kind: Kind, depth: Int, sky: Sky) =
    if (kind == Kind.Mark || kind == Kind.Mixed && depth == 2) {
      marked(sky)
    } else {
      val red = Color.Red.copy(alpha = 0.25f)
      cloudy(sky = sky, radius = 4.dp, tint = red, fallback = BlurFallback.CpuBlur)
    }

  /** The glass of [depth] covers the columns from [depth] on, and so a part of the glass before it. */
  @Composable
  private fun Nested(kind: Kind, depth: Int) {
    if (depth == 0) return Number()
    val sky = skies[depth - 1]
    Box(Modifier.size((COLUMN * 4).dp, (CELL * 4).dp)) {
      Box(Modifier.sky(sky)) { Nested(kind, depth - 1) }
      Box(
        Modifier.offset(x = (COLUMN * depth).dp).size((COLUMN * (4 - depth)).dp, (CELL * 4).dp)
          .glass(kind, depth, sky),
      )
    }
  }

  private fun copy(activity: ComponentActivity): Bitmap {
    repeat(20) {
      val view = activity.window.decorView
      val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
      val done = CountDownLatch(1)
      var code = -1
      PixelCopy.request(activity.window, picture, {
        code = it
        done.countDown()
      }, Handler(Looper.getMainLooper()))
      done.await(10, TimeUnit.SECONDS)
      if (code == PixelCopy.SUCCESS) return picture
      Thread.sleep(200)
    }
    error("no copy")
  }

  private fun expected(kind: Kind, depth: Int, inner: Int, red: Boolean): Int {
    val mark = kind == Kind.Mark || kind == Kind.Mixed && depth == 2
    return (inner * (if (mark) 0.5f else 0.75f) + if (red) 63.75f else 0f).toInt()
  }

  private fun check(kind: Kind) {
    val api = android.os.Build.VERSION.SDK_INT
    if (api < 29 && kind != Kind.Cloudy) return
    skies = List(3) { Sky() }
    val problems = mutableListOf<String>()
    val worst = IntArray(4)
    val white = IntArray(4) { 255 }
    val black = IntArray(4)
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var activity: ComponentActivity
      lateinit var root: ComposeView
      scenario.onActivity {
        activity = it
        root = ComposeView(it)
        it.setContentView(
          root.apply {
            setContent {
              Box(Modifier.fillMaxSize().background(Color.Blue)) {
                Box(Modifier.offset(8.dp, 100.dp)) { Nested(kind, 3) }
              }
            }
          },
        )
      }
      Thread.sleep(1500)
      for (n in listOf(0, 4095, 1365, 2730, 1, 2048, 291, 3804, 1911, 2184)) {
        instrumentation.runOnMainSync { number = n }
        Thread.sleep(3500)
        val picture = copy(activity)
        val at = IntArray(2)
        instrumentation.runOnMainSync { root.getLocationInWindow(at) }
        val density = root.resources.displayMetrics.density
        fun pixel(column: Int, bit: Int) = picture.getPixel(
          at[0] + ((8 + (column * 3 + bit % 3 + 0.5f) * CELL) * density).toInt(),
          at[1] + ((100 + (bit / 3 + 0.5f) * CELL) * density).toInt(),
        )
        var full = 255f
        for (column in 0..3) {
          if (column > 0) full = expected(kind, column, full.toInt(), red = false).toFloat()
          var read = 0
          for (bit in 0..11) {
            val green = pixel(column, bit) shr 8 and 255
            if (n shr bit and 1 == 1) white[column] = minOf(white[column], green) else black[column] = maxOf(black[column], green)
            if (green > full / 2) read = read or (1 shl bit)
            if (column > 0) {
              val inner = pixel(column - 1, bit)
              for (shift in listOf(16, 8)) {
                val wanted = expected(kind, column, inner shr shift and 255, red = shift == 16)
                worst[column] = maxOf(worst[column], abs((pixel(column, bit) shr shift and 255) - minOf(255, wanted)))
              }
            }
          }
          if (read != n) problems += "$n read as $read below $column"
        }
      }
    }
    Log.i("PROBE", "BITS api=$api $kind whites=${white.toList()} blacks=${black.toList()} offFromInner=${worst.toList()} problems=$problems")
    assertEquals(kind.name, emptyList<String>(), problems)
  }

  @Test(timeout = 200_000)
  fun cloudy() = check(Kind.Cloudy)

  @Test(timeout = 200_000)
  fun mark() = check(Kind.Mark)

  @Test(timeout = 200_000)
  fun mixed() = check(Kind.Mixed)

  private companion object {
    const val CELL = 28
    const val COLUMN = CELL * 3
  }
}
