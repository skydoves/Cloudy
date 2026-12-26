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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A shader effect must leave everything outside its own node as it was. */
@OptIn(ExperimentalMirage::class)
@RunWith(AndroidJUnit4::class)
internal class ShaderEffectBoundsTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun liquidGlass_paintsOnlyInsideItsBounds() {
    assertPaintsOnlyInside {
      Modifier.liquidGlass(lensCenter = Offset(80f, 80f), lensSize = Size(80f, 80f))
    }
  }

  @Test
  fun mirage_paintsOnlyInsideItsBounds() {
    assertPaintsOnlyInside { Modifier.mirage { filter(MirageShaders.Duotone) } }
  }

  private fun assertPaintsOnlyInside(effect: @Composable () -> Modifier) {
    val pixels = capture(effect)
    val size = pixels.width
    for (y in 0 until size step 4) {
      for (x in 0 until size step 4) {
        val dpX = x * 240f / size
        val dpY = y * 240f / size
        if (dpX in 68f..172f && dpY in 68f..172f) continue
        assertEquals("pixel ($x, $y)", Color.White.toArgb(), pixels[x, y].toArgb())
      }
    }
  }

  private fun capture(effect: @Composable () -> Modifier): PixelMap {
    composeTestRule.setContent {
      Box(Modifier.size(240.dp).testTag("root").background(Color.White)) {
        Box(Modifier.offset(70.dp, 70.dp).size(100.dp).then(effect())) {
          Box(Modifier.fillMaxSize().background(Color.Green))
        }
      }
    }
    composeTestRule.waitForIdle()
    return composeTestRule.onNodeWithTag("root").captureToImage().toPixelMap()
  }
}
