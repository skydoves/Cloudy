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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import android.graphics.Color as AndroidColor

internal class EnteringGlassTest {

  @get:Rule
  val rule = createComposeRule()

  @Test
  @SdkSuppress(minSdkVersion = 29, maxSdkVersion = 32)
  fun filteredGlass() = enteringGlass(128) { marked(it) }

  @Test
  @SdkSuppress(minSdkVersion = 28, maxSdkVersion = 30)
  fun blurredGlass() = enteringGlass(255) {
    cloudy(sky = it, radius = 4.dp, fallback = BlurFallback.CpuBlur)
  }

  private fun enteringGlass(green: Int, glass: Modifier.(Sky) -> Modifier) {
    var inside by mutableStateOf(false)
    var frozen = false
    rule.setContent {
      val sky = rememberSky()
      val frame = rememberGraphicsLayer()
      Box(Modifier.size(160.dp, 80.dp).testTag("root").background(Color.Black)) {
        Box(Modifier.offset(40.dp).size(80.dp).sky(sky).background(Color.White))
        Box(Modifier.offset(40.dp).size(80.dp).background(Color.Black))
        Box(
          Modifier
            .offset { IntOffset(if (inside) 40.dp.roundToPx() else 0, 0) }
            .size(80.dp)
            .drawWithContent {
              // Keep the first draw after the move, before a second blur or blit can replace it.
              if (!frozen) {
                frame.record { this@drawWithContent.drawContent() }
                frozen = inside
              }
              drawLayer(frame)
            }
            .glass(sky),
        )
      }
    }
    fun sample(eighth: Int): Int {
      val image = rule.onNodeWithTag("root").captureFrame().asAndroidBitmap()
      return AndroidColor.green(image.getPixel(image.width * eighth / 8, image.height / 2))
    }
    rule.waitUntil(5_000) { kotlin.math.abs(sample(3) - green) <= 4 }
    assertEquals(0, sample(1))
    rule.runOnIdle { inside = true }
    rule.waitForIdle()
    assertEquals(green.toDouble(), sample(3).toDouble(), 4.0)
    assertEquals(green.toDouble(), sample(5).toDouble(), 4.0)
  }
}
