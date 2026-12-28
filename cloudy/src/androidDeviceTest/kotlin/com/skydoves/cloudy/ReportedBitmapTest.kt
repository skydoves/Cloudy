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
import android.graphics.Canvas
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** An app may keep the bitmap of [CloudyState.Success.Captured] and draw it at any later time. */
@SdkSuppress(maxSdkVersion = Build.VERSION_CODES.R)
internal class ReportedBitmapTest {

  @get:Rule
  val rule = createComposeRule()

  private var color by mutableStateOf(Color.Red)
  private var shown by mutableStateOf(true)
  private val bitmaps = mutableListOf<Bitmap>()

  private val keep: (CloudyState) -> Unit = {
    if (it is CloudyState.Success.Captured) bitmaps += it.bitmap.bitmap
  }

  @Test
  fun backdropBlur() = check {
    val sky = remember { Sky() }
    Box(Modifier.size(100.dp)) {
      Box(Modifier.fillMaxSize().sky(sky).background(color))
      Box(
        Modifier.fillMaxSize().cloudy(
          sky = sky,
          radius = 10.dp,
          fallback = BlurFallback.CpuBlur,
          onStateChanged = keep,
        ),
      )
    }
  }

  @Test
  fun contentBlur() = check {
    Box(Modifier.size(100.dp).cloudy(radius = 10.dp, onStateChanged = keep)) {
      Box(Modifier.fillMaxSize().background(color))
    }
  }

  private fun check(content: @Composable () -> Unit) {
    rule.setContent { if (shown) content() }
    awaitBitmaps(1)
    for (next in listOf(Color.Green, Color.Blue)) {
      val before = bitmaps.size
      color = next
      awaitBitmaps(before + 1)
    }
    draw("after newer blurs")
    shown = false
    rule.waitForIdle()
    draw("after the blur left the screen")
  }

  private fun awaitBitmaps(count: Int) {
    repeat(100) {
      rule.waitForIdle()
      if (rule.runOnIdle { bitmaps.size } >= count) return
      Thread.sleep(50)
    }
    assertTrue("${bitmaps.size} bitmaps instead of $count", bitmaps.size >= count)
  }

  /** Drawing a recycled bitmap throws. */
  private fun draw(moment: String) = rule.runOnIdle {
    val canvas = Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))
    bitmaps.forEachIndexed { i, bitmap ->
      val problem = runCatching { canvas.drawBitmap(bitmap, 0f, 0f, null) }.exceptionOrNull()
      if (problem != null) {
        throw AssertionError("bitmap $i of ${bitmaps.size}, $moment", problem)
      }
    }
  }
}
