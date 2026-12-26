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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Lenses share one shader from API 33, so each must still draw with its own arguments. */
@RunWith(AndroidJUnit4::class)
internal class LiquidGlassLensesTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private var rightTint by mutableStateOf(RedTint)

  @Test
  fun lensesOnOneScreen_keepTheirOwnArguments() {
    composeTestRule.setContent {
      Row {
        Lens("left", RedTint)
        Lens("right", rightTint)
      }
    }
    val red = centerOf("left")
    assertEquals(red, centerOf("right"))

    composeTestRule.runOnIdle { rightTint = BlueTint }
    assertNotEquals(red, centerOf("right"))
    assertEquals(red, centerOf("left"))
  }

  @Composable
  private fun Lens(tag: String, tint: Color) {
    val center = with(LocalDensity.current) { 50.dp.toPx() }
    Box(
      Modifier
        .testTag(tag)
        .size(100.dp)
        // Unclipped, the shader also paints over the sibling drawn before it.
        .clipToBounds()
        .liquidGlass(lensCenter = Offset(center, center), tint = tint)
        .background(Color.White),
    )
  }

  private fun centerOf(tag: String): Color {
    composeTestRule.waitForIdle()
    val pixels = composeTestRule.onNodeWithTag(tag).captureToImage().toPixelMap()
    return pixels[pixels.width / 2, pixels.height / 2]
  }

  private companion object {
    val RedTint = Color.Red.copy(alpha = 0.5f)
    val BlueTint = Color.Blue.copy(alpha = 0.5f)
  }
}
