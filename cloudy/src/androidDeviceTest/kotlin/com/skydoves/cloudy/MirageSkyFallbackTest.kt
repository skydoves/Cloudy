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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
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
 * What `mirage(sky)` shows in the frames that cannot draw the effect. The backdrop is red, the effect
 * turns it blue and the fallback is green, so a red pixel is a backdrop that should have been hidden.
 */
@SdkSuppress(minSdkVersion = 26) // captureToImage needs PixelCopy for windows
internal class MirageSkyFallbackTest {

  @get:Rule
  val rule = createComposeRule()

  private val solid = MirageFallback.Solid(Color.Green)
  private var cardSize by mutableIntStateOf(100)
  private var skySize by mutableIntStateOf(200)
  private var backdrop by mutableStateOf(Color.Red)
  private lateinit var shown: Sky
  private var current by mutableStateOf<FilterShader<NoUniforms>?>(HIDE)

  private fun setCard(
    fallback: MirageFallback,
    layered: Boolean = false,
    recording: Boolean = true,
  ) {
    rule.setContent {
      val sky = rememberSky()
      shown = sky
      Box(
        Modifier.testTag(
          "root",
        ).size(skySize.dp).then(if (recording) Modifier.sky(sky) else Modifier),
      ) {
        Box(Modifier.fillMaxSize().graphicsLayer().drawBehind { drawRect(backdrop) })
        Box(
          Modifier
            .size(cardSize.dp)
            .then(if (layered) Modifier.graphicsLayer() else Modifier)
            .mirage(sky = sky, fallback = fallback) { current?.let { filter(it) } },
        )
      }
    }
  }

  @Test
  @SdkSuppress(maxSdkVersion = 28)
  fun solidHidesTheBackdropWhereTheEffectIsNotSupported() {
    setCard(solid)
    assertCard(Color.Green)
  }

  @Test
  @SdkSuppress(maxSdkVersion = 28)
  fun contentReplacesTheEffectWhereItIsNotSupported() {
    setCard(MirageFallback.Content(Modifier.background(Color.Yellow)))
    assertCard(Color.Yellow)
  }

  @Test
  @SdkSuppress(maxSdkVersion = 28)
  fun theBackdropShowsWithoutAFallback() {
    setCard(MirageFallback.None)
    assertCard(Color.Red)
  }

  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun solidHidesTheBackdropUntilTheFirstResult() {
    rule.mainClock.autoAdvance = false
    setCard(solid)
    awaitEffect(Color.Green)
  }

  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun contentDoesNotShowWhereTheEffectIsSupported() {
    setCard(MirageFallback.Content(Modifier.background(Color.Yellow)))
    awaitEffect(Color.Red)
  }

  /** An overlay has no content to bind, so checking whether it draws must not build a filter effect. */
  @Test
  @SdkSuppress(minSdkVersion = 33)
  fun anOverlayDrawsWithAFallback() {
    rule.setContent {
      val sky = rememberSky()
      Box(Modifier.testTag("root").size(200.dp).sky(sky)) {
        Box(Modifier.fillMaxSize().background(Color.Red))
        Box(Modifier.size(100.dp).mirage(sky = sky, fallback = solid) { overlay(FILL) })
      }
    }
    awaitEffect(Color.Green)
  }

  @Test
  @SdkSuppress(minSdkVersion = 29, maxSdkVersion = 32)
  fun solidHidesTheBackdropAfterAChangeOfSize() {
    setCard(solid)
    awaitEffect(Color.Green)
    cardSize = 160
    assertHiddenForAWhile()
    awaitEffect(Color.Green)
  }

  @Test
  @SdkSuppress(minSdkVersion = 29, maxSdkVersion = 32)
  fun solidHidesTheBackdropOfAShaderThatNeverRenders() {
    current = REFUSED
    setCard(solid)
    repeat(ATTEMPT_FRAMES) {
      rule.mainClock.advanceTimeBy(FRAME_MS)
      assertCard(Color.Green)
    }
  }

  /** The result of the first shader must not stand in for one that never renders. */
  @Test
  @SdkSuppress(minSdkVersion = 29, maxSdkVersion = 32)
  fun solidReplacesTheResultOfAnotherShader() {
    setCard(solid)
    awaitEffect(Color.Green)
    current = REFUSED
    assertCard(Color.Green)
  }

  /** The capture of the smaller sky does not reach the far corner of the card. */
  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun solidHidesTheBackdropAfterTheSkyGrows() {
    skySize = 120
    cardSize = 400
    setCard(solid)
    awaitEffect(Color.Green)
    skySize = 200
    assertHiddenForAWhile()
    awaitEffect(Color.Green)
  }

  @Test
  fun solidShowsForAnEmptyPipeline() {
    current = null
    setCard(solid)
    assertCard(Color.Green)
  }

  @Test
  fun solidHidesTheBackdropWithoutACapture() {
    setCard(solid, recording = false)
    assertCard(Color.Green)
  }

  /** Below a layer the capture is only asked for in the first frame, so that frame has none. */
  @Test
  @SdkSuppress(minSdkVersion = 29)
  fun solidHidesTheBackdropUntilTheFirstCapture() {
    rule.mainClock.autoAdvance = false
    setCard(solid, layered = true)
    awaitEffect(Color.Green)
  }

  @Test
  fun solidHidesABackdropThatMoves() {
    setCard(solid)
    val shows = if (Build.VERSION.SDK_INT >= 29) Color.Blue else Color.Green
    if (shows == Color.Blue) awaitEffect(Color.Green) else assertCard(shows)
    val version = shown.contentVersion
    repeat(12) {
      backdrop = if (it % 2 == 0) Color.Magenta else Color.Red
      rule.mainClock.advanceTimeByFrame()
      assertCard(shows, Color.Green)
    }
    // Capturing the backdrop would be for nothing where only the cover shows.
    if (shows == Color.Green) assertEquals(version, shown.contentVersion)
  }

  /** Whatever draws in the next frames, it is not the backdrop. */
  private fun assertHiddenForAWhile() = repeat(5) {
    rule.mainClock.advanceTimeByFrame()
    assertCard(Color.Green, Color.Blue)
  }

  /** Advances to the effect. Until then every frame shows [before]. */
  private fun awaitEffect(before: Color) {
    val deadline = System.currentTimeMillis() + TIMEOUT_MS
    while (!near(card(), Color.Blue)) {
      assertCard(before, Color.Blue)
      assertTrue("the effect never showed", System.currentTimeMillis() < deadline)
      rule.mainClock.advanceTimeByFrame()
    }
  }

  private fun assertCard(expected: Color, orElse: Color = expected) {
    val actual = card()
    assertTrue(
      "expected ${hex(expected.toArgb())}, was ${hex(actual)} on API ${Build.VERSION.SDK_INT}",
      near(actual, expected) || near(actual, orElse),
    )
  }

  /** The far corner of the card, which is the last part that a stale capture or result reaches. */
  private fun card(): Int {
    rule.waitForIdle()
    val root = rule.onNodeWithTag("root").captureToImage().asAndroidBitmap()
    val corner = with(rule.density) { (minOf(cardSize, skySize) - 5).dp.roundToPx() }
    return root.getPixel(corner, corner)
  }

  private fun hex(color: Int): String = "#${Integer.toHexString(color)}"

  private fun near(actual: Int, expected: Color): Boolean {
    val argb = expected.toArgb()
    return abs(AndroidColor.red(actual) - AndroidColor.red(argb)) < 24 &&
      abs(AndroidColor.green(actual) - AndroidColor.green(argb)) < 24 &&
      abs(AndroidColor.blue(actual) - AndroidColor.blue(argb)) < 24
  }

  private class NoUniforms : ShaderUniforms()

  private companion object {
    const val TIMEOUT_MS = 10_000L
    const val FRAME_MS = 100L

    /** Past the last of the attempts, which end after 600 ms. */
    const val ATTEMPT_FRAMES = 10

    fun hide(name: String, body: String): FilterShader<NoUniforms> {
      val source = "half4 main(float2 p) { $body }"
      return MirageShader.imageFilter(name, ::NoUniforms, agsl = source, sksl = source)
    }

    val HIDE = hide("hide", "half4 c = content.eval(p); return half4(0.0, 0.0, c.r, c.a);")

    /** Translates to GLSL ES, but no driver compiles it. */
    val REFUSED = hide("refused", "return half4(notDeclared(p), 0.0, 0.0, 1.0);")

    const val BLUE = "half4 main(float2 p) { return half4(0.0, 0.0, 1.0, 1.0); }"
    val FILL = MirageShader.generate("fill", ::NoUniforms, agsl = BLUE, sksl = BLUE)
  }
}
