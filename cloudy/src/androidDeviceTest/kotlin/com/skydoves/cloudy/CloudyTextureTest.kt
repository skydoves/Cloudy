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

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs
import android.graphics.Color as AndroidColor

/**
 * What `cloudy(sky, texture)` shows on each Android version. The backdrop is red, the texture turns it blue
 * and the fallback is green.
 */
@SdkSuppress(minSdkVersion = 26) // captureToImage needs PixelCopy for windows
internal class CloudyTextureTest {

  @get:Rule
  val rule = createComposeRule()

  private var cardSize by mutableIntStateOf(100)
  private var backdrop by mutableStateOf(Color.Red)
  private var tint by mutableStateOf(Color.Transparent)
  private lateinit var shown: Sky

  private fun setCard(modifier: (Sky) -> Modifier) {
    rule.setContent {
      val sky = rememberSky()
      shown = sky
      Box(Modifier.testTag("root").size(200.dp).sky(sky)) {
        Box(Modifier.fillMaxSize().graphicsLayer().drawBehind { drawRect(backdrop) })
        Box(Modifier.size(cardSize.dp).then(modifier(sky)))
      }
    }
  }

  private fun round(sky: Sky) =
    Modifier.cloudy(sky, Hide, tint = tint, fallback = Color.Green, shape = CircleShape)

  @Test
  fun theShapeClipsTheTextureAndTheFallback() {
    rule.mainClock.autoAdvance = false
    setCard(::round)
    awaitTexture(Color.Green) { assertPixel(Color.Red, at = 0.03f) }
    assertPixel(Color.Red, at = 0.03f)
  }

  @Test
  fun theTintLiesOverTheTextureAndTheFallback() {
    rule.mainClock.autoAdvance = false
    tint = Color.White.copy(alpha = 0.5f)
    setCard(::round)
    awaitTexture(Color.Green)
    assertPixel(Color.Red, at = 0.03f)
    tint = Color.Black.copy(alpha = 0.5f)
    rule.mainClock.advanceTimeByFrame()
    assertPixel(tint.compositeOver(if (RUNS_SHADERS) Color.Blue else Color.Green))
  }

  /** A corner in dp reads the density, also while the node records its layer. */
  @Test
  fun aTextureBelowALayerHidesTheBackdrop() {
    rule.mainClock.autoAdvance = false
    val shape = RoundedCornerShape(20.dp)
    setCard {
      Modifier.graphicsLayer().cloudy(it, Hide, fallback = Color.Green, shape = shape)
    }
    awaitTexture(Color.Green)
    assertPixel(Color.Red, at = 0.01f)
  }

  @Test
  @SdkSuppress(minSdkVersion = 29, maxSdkVersion = 32)
  fun theFallbackHidesTheBackdropAfterAChangeOfSize() {
    setCard(::round)
    awaitTexture(Color.Green)
    cardSize = 160
    awaitTexture(Color.Green)
    assertPixel(Color.Red, at = 0.03f)
  }

  @Test
  fun aBackdropThatMovesStaysHidden() {
    setCard(::round)
    awaitTexture(Color.Green)
    val version = shown.contentVersion
    repeat(12) {
      backdrop = if (it % 2 == 0) Color.Magenta else Color.Red
      rule.mainClock.advanceTimeByFrame()
      assertPixel(if (RUNS_SHADERS) Color.Blue else Color.Green)
    }
    // Capturing the backdrop would be for nothing where only the fallback shows.
    if (!RUNS_SHADERS) assertEquals(version, shown.contentVersion)
  }

  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun theFallbackLiesUnderATranslucentTexture() {
    setCard { Modifier.cloudy(it, HalfBlue, fallback = Color.Green) }
    awaitPixel(Color.Blue.copy(alpha = 0.5f).compositeOver(Color.Green))
  }

  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun theFallbackDoesNotShowAroundAShape() =
    assertNoLineAround { Modifier.cloudy(it, Plain, shape = RoundedCornerShape(20.dp)) }

  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun theFallbackDoesNotShowAtTheEdgeOfAClip() =
    assertNoLineAround { Modifier.clip(RoundedCornerShape(20.dp)).cloudy(it, Plain) }

  /** The fallback is black here, and would darken the edge of the round corners. */
  private fun assertNoLineAround(texture: (Sky) -> Modifier) {
    backdrop = Color.White
    setCard(texture)
    awaitPixel(Color.White)
    val root = rule.onNodeWithTag("root").captureToImage().asAndroidBitmap()
    val pixels = IntArray(root.width * root.height)
    root.getPixels(pixels, 0, root.width, 0, 0, root.width, root.height)
    val darkest = pixels.minOf { AndroidColor.red(it) }
    assertTrue("darkest pixel: $darkest", darkest > 235)
  }

  @Test
  fun aColorFilterWithAMatrixIsATextureOnEveryVersion() {
    setCard { Modifier.cloudy(it, RedToBlue) }
    awaitPixel(Color.Blue)
  }

  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun aContentBlurBeforeATextureBlursIt() {
    setCard { Modifier.cloudy(radius = 12.dp).cloudy(it, HalfSplit) }
    // Sharp, the left half is black and the right half is blue.
    awaitPixel(Color(0f, 0f, 0.5f), tolerance = 60)
  }

  /** Advances to the texture, or to the fallback where no shader runs. Until then every frame shows [before]. */
  private fun awaitTexture(before: Color, eachFrame: () -> Unit = {}) {
    val fallback = tint.compositeOver(before)
    if (!RUNS_SHADERS) {
      assertPixel(fallback)
      return eachFrame()
    }
    val texture = tint.compositeOver(Color.Blue)
    val deadline = System.currentTimeMillis() + TIMEOUT_MS
    while (!near(pixel(), texture)) {
      assertPixel(fallback, orElse = texture)
      eachFrame()
      assertTrue("the texture never showed", System.currentTimeMillis() < deadline)
      rule.mainClock.advanceTimeByFrame()
    }
  }

  private fun awaitPixel(expected: Color, tolerance: Int = TOLERANCE) {
    val deadline = System.currentTimeMillis() + TIMEOUT_MS
    while (!near(pixel(), expected, tolerance) && System.currentTimeMillis() < deadline) {
      rule.mainClock.advanceTimeByFrame()
    }
    assertPixel(expected, tolerance = tolerance)
  }

  private fun assertPixel(
    expected: Color,
    at: Float = 0.5f,
    orElse: Color = expected,
    tolerance: Int = TOLERANCE,
  ) {
    val actual = pixel(at)
    assertTrue(
      "expected ${hex(
        expected.toArgb(),
      )} at $at, was ${hex(actual)} on API ${Build.VERSION.SDK_INT}",
      near(actual, expected, tolerance) || near(actual, orElse, tolerance),
    )
  }

  /** The pixel at this fraction of the width and height of the card. */
  private fun pixel(at: Float = 0.5f): Int {
    rule.waitForIdle()
    val root = rule.onNodeWithTag("root").captureToImage().asAndroidBitmap()
    val position = with(rule.density) { (cardSize.dp.toPx() * at).toInt() }
    return root.getPixel(position, position)
  }

  private fun hex(color: Int): String = "#${Integer.toHexString(color)}"

  private fun near(actual: Int, expected: Color, tolerance: Int = TOLERANCE): Boolean {
    val argb = expected.toArgb()
    return abs(AndroidColor.red(actual) - AndroidColor.red(argb)) < tolerance &&
      abs(AndroidColor.green(actual) - AndroidColor.green(argb)) < tolerance &&
      abs(AndroidColor.blue(actual) - AndroidColor.blue(argb)) < tolerance
  }

  private class NoUniforms : ShaderUniforms()

  private companion object {
    const val TIMEOUT_MS = 10_000L
    const val TOLERANCE = 24

    val RUNS_SHADERS = Build.VERSION.SDK_INT >= 29

    fun filter(name: String, body: String) =
      MirageShader.imageFilter(name, ::NoUniforms, agsl = "half4 main(float2 p) { $body }")

    val Hide = filter("hide", "half4 c = content.eval(p); return half4(0.0, 0.0, c.r, c.a);")

    val Plain =
      filter("plain", "return content.eval(clamp(p, float2(0.5), mirageResolution - 0.5));")

    val HalfBlue = filter("halfBlue", "return half4(0.0, 0.0, 0.5, 0.5);")

    val HalfSplit = filter(
      "halfSplit",
      "return half4(0.0, 0.0, p.x < mirageResolution.x * 0.5 ? 0.0 : 1.0, 1.0);",
    )

    val RedToBlue = MirageShader.colorFilter(
      "redToBlue",
      ::NoUniforms,
      agsl = "half4 kernel(float2 p, half4 src) { return half4(0.0, 0.0, src.r, src.a); }",
      colorMatrix = {
        ColorMatrix(
          FloatArray(20).also {
            it[10] = 1f
            it[18] = 1f
          },
        )
      },
    )
  }
}
