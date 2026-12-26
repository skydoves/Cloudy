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
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File

/**
 * Captures each public effect once, so that CI can show which of them a pull request changes.
 *
 * It asserts only that the effect draws something. A case is skipped where the library documents the
 * effect as unsupported.
 */
@SdkSuppress(minSdkVersion = 26) // captureToImage needs PixelCopy
@RunWith(Parameterized::class)
internal class EffectScreenshotTest(private val effect: Effect) {

  /**
   * @property overSky whether the effect samples the sky behind the card instead of the card's content.
   * @property reportsState whether [modifier] calls `onStateChanged`.
   */
  internal class Effect(
    val name: String,
    val minSdk: Int = 26,
    val overSky: Boolean = true,
    val reportsState: Boolean = false,
    val modifier: @Composable (Sky, onStateChanged: (CloudyState) -> Unit) -> Modifier,
  ) {
    override fun toString(): String = name
  }

  @get:Rule
  val rule = createComposeRule()

  private var enabled by mutableStateOf(false)
  private var state by mutableStateOf<CloudyState>(CloudyState.Nothing)

  @Test
  fun capture() {
    assumeTrue("needs API ${effect.minSdk}", Build.VERSION.SDK_INT >= effect.minSdk)
    rule.setContent {
      val sky = rememberSky()
      Box(Modifier.testTag("root").size(200.dp).sky(sky), Alignment.Center) {
        if (effect.overSky) Pattern()
        val modifier = if (enabled) effect.modifier(sky) { state = it } else Modifier
        Box(Modifier.size(CARD.dp).then(modifier)) {
          if (!effect.overSky) Pattern()
        }
      }
    }
    val plain = captureRoot()

    enabled = true
    if (effect.reportsState) {
      // The CPU blur draws a placeholder first, which would pass for the effect.
      rule.waitUntil(TIMEOUT_MS) { state is CloudyState.Success }
    }
    var last = captureRoot()
    val deadline = System.currentTimeMillis() + TIMEOUT_MS
    var settled = false
    while (!settled && System.currentTimeMillis() < deadline) {
      rule.mainClock.advanceTimeByFrame()
      val next = captureRoot()
      settled = next.sameAs(last) && !next.sameAs(plain)
      last = next
    }
    write(last)
    assertTrue("$effect drew nothing, or kept changing", settled)
  }

  private fun captureRoot(): Bitmap {
    rule.waitForIdle()
    val root = rule.onNodeWithTag("root")
    val image = try {
      root.captureToImage()
    } catch (_: ComposeTimeoutException) {
      // It waits 2 s for a frame, but compiling a shader for its first frame can take longer in CI.
      root.captureToImage()
    }.asAndroidBitmap()
    return image.copy(Bitmap.Config.ARGB_8888, false)
  }

  /** The name is what CI matches between two runs, so renaming a case shows up as missing and new. */
  private fun write(image: Bitmap) {
    val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    val file = File(dir, "band_api${Build.VERSION.SDK_INT}_${effect.name}_actual.png")
    file.parentFile?.mkdirs()
    file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  internal companion object {
    private const val CARD = 160
    private const val TIMEOUT_MS = 10_000L

    @JvmStatic
    @Parameterized.Parameters(name = "{0}")
    fun effects(): List<Effect> = listOf(
      Effect("content_blur", overSky = false, reportsState = true) { _, onStateChanged ->
        Modifier.cloudy(onStateChanged = onStateChanged)
      },
      skyBlur("sky_blur_tint", tint = Color.Red.copy(alpha = 0.3f)),
      skyBlur("sky_blur_top_to_bottom", CloudyProgressive.TopToBottom()),
      skyBlur("sky_blur_bottom_to_top", CloudyProgressive.BottomToTop()),
      skyBlur("sky_blur_edges", CloudyProgressive.Edges()),
      Effect("liquid_glass", overSky = false) { _, _ ->
        Modifier.liquidGlass(lensCenter = cardCenter())
      },
      Effect("liquid_glass_colored", overSky = false) { _, _ ->
        Modifier.liquidGlass(
          lensCenter = cardCenter(),
          dispersion = 0.5f,
          saturation = 1.5f,
          contrast = 1.2f,
          tint = Color.Cyan.copy(alpha = 0.2f),
        )
      },
      // The looks of the migration table in the README.
      thinFilm("oil_slick", 5.5f, floatArrayOf(1f, 1.30f, 1.72f), 0.05f, 0.07f, 0.75f, 0f),
      thinFilm("soap_bubble", 1.7f, floatArrayOf(1f, 1.11f, 1.26f), 0.22f, 0.50f, 0.22f, 0f),
      thinFilm("metallic_foil", 3.6f, floatArrayOf(1f, 1.26f, 1.62f), 0.03f, 0.05f, 0.82f, 0.45f),
      thinFilm("pearl", 2.4f, floatArrayOf(1f, 1.07f, 1.18f), 0.46f, 0.58f, 0.20f, 0.45f),
      // Foil moves with the clock, and generator shaders need AGSL.
      Effect("foil", minSdk = 33) { sky, _ ->
        Modifier.mirage(sky = sky, clock = MirageClock.Fixed(0f)) { overlay(MirageShaders.Foil) }
      },
    )

    private fun skyBlur(
      name: String,
      progressive: CloudyProgressive = CloudyProgressive.None,
      tint: Color = Color.Transparent,
    ) = Effect(name, reportsState = true) { sky, onStateChanged ->
      Modifier.cloudy(
        sky = sky,
        progressive = progressive,
        tint = tint,
        fallback = BlurFallback.CpuBlur,
        onStateChanged = onStateChanged,
      )
    }

    /** Lens shaders need the OpenGL ES path (API 29) or AGSL (API 33). */
    private fun thinFilm(
      name: String,
      gain: Float,
      kRGB: FloatArray,
      floor: Float,
      washout: Float,
      modulate: Float,
      rimBoost: Float,
    ) = Effect(name, minSdk = 29) { sky, _ ->
      Modifier.mirage(sky = sky) {
        filter(MirageShaders.ThinFilm) {
          thinFilmGain(gain)
          thinFilmKRGB(kRGB[0], kRGB[1], kRGB[2], 0f)
          thinFilmFloor(floor)
          thinFilmWashout(washout)
          thinFilmModulate(modulate)
          thinFilmRimBoost(rimBoost)
        }
      }
    }

    @Composable
    private fun cardCenter(): Offset = with(LocalDensity.current) {
      Offset(CARD.dp.toPx() / 2f, CARD.dp.toPx() / 2f)
    }

    /** Sharp in both directions, so that blur, refraction and color changes are all visible. */
    @Composable
    private fun Pattern() = Canvas(Modifier.fillMaxSize()) {
      drawRect(Brush.verticalGradient(listOf(Color(0xFF222244), Color(0xFFEEAA33))))
      val cell = size.width / 16f
      for (row in 0 until 16) {
        for (column in 0 until 16 step 2) {
          drawRect(
            color = Color.White.copy(alpha = 0.75f),
            topLeft = Offset((column + row % 2) * cell, row * cell),
            size = Size(cell, cell),
          )
        }
      }
    }
  }
}
