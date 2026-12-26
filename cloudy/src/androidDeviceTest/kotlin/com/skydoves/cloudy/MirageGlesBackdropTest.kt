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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs
import android.graphics.Color as AndroidColor

/**
 * The API 29-32 backdrop filter runs outside the draw pass and caches its result. The backdrop itself
 * never changes here, so a result that ignores what else went into it stays on screen forever.
 */
@SdkSuppress(minSdkVersion = 29, maxSdkVersion = 32)
internal class MirageGlesBackdropTest {

  @get:Rule
  val rule = createComposeRule()

  private var highlight by mutableStateOf(Color.Red)
  private var cardX by mutableStateOf(0)
  private var shader by mutableStateOf<FilterShader<DuotoneTestUniforms>>(TestShaders.Duotone)

  /** A backdrop that is white on the left half and black on the right, under a card half as wide. */
  private fun setCard() {
    rule.setContent {
      val sky = rememberSky()
      Box(Modifier.testTag("root").size(200.dp).sky(sky)) {
        Canvas(Modifier.fillMaxSize()) {
          drawRect(Color.Black)
          drawRect(Color.White, size = size.copy(width = size.width / 2))
        }
        Box(
          Modifier
            .offset { IntOffset(cardX * 100.dp.roundToPx(), 0) }
            .size(100.dp)
            .graphicsLayer()
            .mirage(sky = sky) {
              filter(shader) {
                shadow(Color.Blue)
                highlight(this@MirageGlesBackdropTest.highlight)
                amount(1f)
              }
            },
        )
      }
    }
  }

  @Test
  fun followsAUniformChange() {
    setCard()
    awaitCard(Color.Red)
    highlight = Color.Green
    awaitCard(Color.Green)
  }

  @Test
  fun theLastOfSeveralQuickUniformChangesWins() {
    setCard()
    awaitCard(Color.Red)
    for (color in listOf(Color.Green, Color.Cyan, Color.Yellow, Color.Magenta)) {
      highlight = color
      rule.mainClock.advanceTimeByFrame()
    }
    awaitCard(Color.Magenta)
  }

  @Test
  fun followsTheNodeAcrossTheBackdrop() {
    setCard()
    awaitCard(Color.Red)
    cardX = 1
    awaitCard(Color.Blue)
  }

  @Test
  fun followsAShaderChange() {
    setCard()
    awaitCard(Color.Red)
    shader = MirageShader.colorFilter(
      name = "solid-green",
      uniformsFactory = ::DuotoneTestUniforms,
      agsl = SOLID_GREEN,
      sksl = SOLID_GREEN,
    )
    awaitCard(Color.Green)
  }

  private fun awaitCard(expected: Color) {
    val deadline = System.currentTimeMillis() + TIMEOUT_MS
    var actual: Int
    do {
      // The result lands on a coroutine of the test clock, which stands still while the app is idle.
      rule.mainClock.advanceTimeByFrame()
      rule.waitForIdle()
      actual = cardCenter()
    } while (!near(actual, expected.toArgb()) && System.currentTimeMillis() < deadline)
    assertTrue(
      "expected #${Integer.toHexString(expected.toArgb())}, was #${Integer.toHexString(actual)}",
      near(actual, expected.toArgb()),
    )
  }

  private fun cardCenter(): Int {
    val root = rule.onNodeWithTag("root").captureToImage().asAndroidBitmap()
    val x = root.width * (if (cardX == 0) 1 else 3) / 4
    return root.getPixel(x, root.height / 4)
  }

  private fun near(a: Int, b: Int): Boolean = abs(AndroidColor.red(a) - AndroidColor.red(b)) < 24 &&
    abs(AndroidColor.green(a) - AndroidColor.green(b)) < 24 &&
    abs(AndroidColor.blue(a) - AndroidColor.blue(b)) < 24

  private companion object {
    const val TIMEOUT_MS = 5_000L

    const val SOLID_GREEN =
      "half4 kernel(float2 p, half4 src) { return half4(0.0, 1.0, 0.0, 1.0); }"
  }
}
