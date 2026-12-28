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
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color as ComposeColor

/**
 * The blur that a shader gets its content through, seen by a shader that changes nothing. The content is
 * black on the left and white on the right, and its size in px is odd.
 */
@SdkSuppress(minSdkVersion = 29)
internal class MirageContentBlurTest {

  @get:Rule
  val rule = createComposeRule()

  private class NoUniforms : ShaderUniforms()

  private var radius by mutableStateOf(RADIUS.dp)

  private fun soft(radius: Dp) = MirageShader.imageFilter(
    name = "soft",
    uniformsFactory = ::NoUniforms,
    contentBlur = { radius },
  ) { content, xy -> content.eval(xy) }

  @Composable
  private fun Halves(modifier: Modifier = Modifier) = Row(modifier.fillMaxSize()) {
    // Layers of their own, which a recording only refers to.
    Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer().background(ComposeColor.Black))
    Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer().background(ComposeColor.White))
  }

  @Test
  @SdkSuppress(minSdkVersion = 33)
  fun blursItsOwnContent() {
    show { Box(Modifier.fillMaxSize().mirage { filter(soft(radius)) }) { Halves() } }
    awaitBlur(RADIUS)
  }

  @Test
  fun blursTheBackdropAndFollowsTheRadius() {
    show {
      val sky = rememberSky()
      Box(Modifier.fillMaxSize().sky(sky)) {
        Halves()
        Box(Modifier.fillMaxSize().mirage(sky = sky) { filter(soft(radius)) })
      }
    }
    awaitBlur(RADIUS)
    radius = (RADIUS * 2).dp
    awaitBlur(RADIUS * 2)
    radius = 0.dp
    awaitBlur(0)
  }

  @Test
  fun blursForAShaderFromSourceText() {
    val shader = MirageShader.imageFilter(
      name = "text",
      uniformsFactory = ::NoUniforms,
      agsl = "half4 main(float2 xy) { return content.eval(xy); }",
      contentBlur = { radius },
    )
    show {
      val sky = rememberSky()
      Box(Modifier.fillMaxSize().sky(sky)) {
        Halves()
        Box(Modifier.fillMaxSize().mirage(sky = sky) { filter(shader) })
      }
    }
    awaitBlur(RADIUS)
  }

  private fun show(content: @Composable () -> Unit) = rule.setContent {
    CompositionLocalProvider(LocalDensity provides Density(1f)) {
      Box(Modifier.testTag("root").size(WIDTH.dp, HEIGHT.dp)) { content() }
    }
  }

  private fun awaitBlur(radius: Int) {
    val deadline = System.currentTimeMillis() + TIMEOUT_MS
    var wrong: String?
    do {
      rule.mainClock.advanceTimeByFrame()
      rule.waitForIdle()
      wrong = mistakeIn(
        rule.onNodeWithTag("root").captureFrame().asAndroidBitmap()
          .copy(Bitmap.Config.ARGB_8888, false),
        sigma = if (radius == 0) 0f else 0.57735f * radius + 0.5f,
      )
    } while (wrong != null && System.currentTimeMillis() < deadline)
    assertNull(wrong)
  }

  private fun mistakeIn(image: Bitmap, sigma: Float): String? {
    val middle = image.width / 2
    if (sigma == 0f) {
      val dark = Color.green(image.getPixel(middle - 2, 0))
      val light = Color.green(image.getPixel(middle + 2, 0))
      return "the border is soft: $dark, $light".takeIf { dark != 0 || light != 255 }
    }
    val step = sigma.roundToInt()
    // The share of white that a Gaussian leaves this many deviations from the border.
    val expected = mapOf(
      0 to 0,
      middle - step to 40,
      middle to 128,
      middle + step to 215,
      image.width - 1 to 255,
    )
    for (y in listOf(0, image.height / 2, image.height - 1)) {
      for ((x, light) in expected) {
        val pixel = image.getPixel(x, y)
        if (Color.alpha(pixel) != 255) return "the pixel at $x, $y is not opaque"
        val actual = Color.green(pixel)
        if (abs(actual - light) > TOLERANCE) return "$actual instead of $light at $x, $y"
      }
    }
    return null
  }

  private companion object {
    const val WIDTH = 201
    const val HEIGHT = 81
    const val RADIUS = 12

    const val TOLERANCE = 16
    const val TIMEOUT_MS = 5_000L
  }
}
