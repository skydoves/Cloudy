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
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.b
import com.skydoves.cloudy.edsl.g
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.r
import com.skydoves.cloudy.edsl.times
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

private class GainUniforms : ShaderUniforms() {
  val gain by uniform(1f)
}

private val Gain = MirageShader.imageFilter("gain", ::GainUniforms) { content, xy ->
  val src = content.eval(xy)
  half4(src.r * gain, src.g * gain, src.b * gain, src.a)
}

private val BlurredGain = MirageShader.imageFilter(
  name = "blurred-gain",
  uniformsFactory = ::GainUniforms,
  contentBlur = { 2.dp },
) { content, xy ->
  val src = content.eval(xy)
  half4(src.r * gain, src.g * gain, src.b * gain, src.a)
}

/**
 * Each of several glasses over one sky filters the part behind it, with its own size and uniforms.
 *
 * The backdrop stands still most of the time, so a glass that got a wrong picture keeps showing it.
 */
@SdkSuppress(minSdkVersion = 29)
internal class SeveralGlassesTest {

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private var shift by mutableIntStateOf(0)
  private val places = Array(COUNT) { Offset.Unspecified }

  private fun Modifier.gain(sky: Sky, i: Int, shader: FilterShader<GainUniforms> = Gain) =
    mirage(sky = sky) { filter(shader) { gain(GAINS[i]) } }

  /** One gray per band of [BAND], so that the middle of a glass has one color. */
  @Composable
  private fun Bands() = Canvas(Modifier.fillMaxSize().graphicsLayer()) {
    for (i in 0 until COUNT) {
      val gray = grayOf(i)
      drawRect(Color(gray, gray, gray), Offset(0f, i * BAND.toPx()), Size(size.width, BAND.toPx()))
    }
  }

  private fun grayOf(band: Int) = 80 + band * 50 - shift

  /** Glass [i] in the middle of band [i]. */
  @Composable
  private fun Glasses(outer: Modifier = Modifier, glass: Modifier.(Int) -> Modifier) {
    Box(Modifier.fillMaxSize().then(outer)) {
      repeat(COUNT) { i ->
        Box(
          Modifier.offset(x = 20.dp, y = BAND * i + 20.dp).size(widthOf(i), heightOf(i))
            .measured(i).glass(i),
        )
      }
    }
  }

  private fun Modifier.measured(i: Int) = onGloballyPositioned {
    places[i] = it.positionOnScreen() + Offset(it.size.width / 2f, it.size.height / 2f)
  }

  private fun check(
    beside: @Composable (Sky) -> Unit = {
    },
    inside: @Composable (Sky) -> Unit = {},
  ) {
    val sky = Sky()
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity {
        it.setContentView(
          ComposeView(it).apply {
            setContent {
              Box(Modifier.padding(top = 60.dp).size(240.dp, 400.dp)) {
                Box(Modifier.fillMaxSize().sky(sky)) {
                  Bands()
                  inside(sky)
                }
                beside(sky)
              }
            }
          },
        )
      }
      awaitRight("at first")
      instrumentation.runOnMainSync { shift = 20 }
      awaitRight("after a change")
      repeat(5) {
        instrumentation.runOnMainSync { shift += 3 }
        SystemClock.sleep(33)
      }
      awaitRight("after an animation")
    }
  }

  /** Waits until every glass is right, and looks again once anything that is late had its time. */
  private fun awaitRight(step: String) {
    val deadline = SystemClock.uptimeMillis() + TIMEOUT_MS
    while (wrong() != null && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(200)
    SystemClock.sleep(500)
    val wrong = wrong()
    assertTrue("$step: $wrong", wrong == null)
  }

  /** A busy emulator sometimes returns no screenshot. */
  private fun screenshot(): Bitmap {
    repeat(5) {
      val shot = instrumentation.uiAutomation.takeScreenshot()
      if (shot != null) return shot.copy(Bitmap.Config.ARGB_8888, false)
      SystemClock.sleep(500)
    }
    error("the device returned no screenshot")
  }

  private fun wrong(): String? {
    if (places.any { it.isUnspecified }) return "not every glass is laid out"
    val shot = screenshot()
    val problems = (0 until COUNT).mapNotNull { i ->
      val pixel = shot.getPixel(places[i].x.roundToInt(), places[i].y.roundToInt())
      val expected = grayOf(i) * GAINS[i]
      val isRight = listOf(16, 8, 0).all { abs((pixel shr it and 0xFF) - expected) <= TOLERANCE }
      "glass $i shows ${Integer.toHexString(
        pixel,
      )} instead of ${expected.roundToInt()} per channel".takeUnless {
        isRight
      }
    }
    return problems.takeIf { it.isNotEmpty() }?.joinToString()
  }

  @Test
  fun inTheSky() = check { sky -> Glasses { gain(sky, it) } }

  @Test
  fun besideTheSky() = check(beside = { sky -> Glasses { gain(sky, it) } })

  @Test
  fun inALayer() = check { sky -> Glasses(Modifier.graphicsLayer()) { gain(sky, it) } }

  @Test
  fun eachInALayer() = check { sky -> Glasses { graphicsLayer().gain(sky, it) } }

  @Test
  fun eachInAClip() = check { sky -> Glasses { clip(RoundedCornerShape(8.dp)).gain(sky, it) } }

  /** A glass without a result shows its fallback, which has a color that no result has. */
  @Test
  fun textures() = check { sky ->
    Glasses { cloudy(sky, Gain { gain(GAINS[it]) }, fallback = Color.Magenta) }
  }

  @Test
  fun withABlurOfTheContent() = check { sky -> Glasses { gain(sky, it, BlurredGain) } }

  /** One capture for the blur and one for the shaders, of the same sky. */
  @Test
  fun nextToABlur() = check { sky ->
    Glasses { gain(sky, it) }
    Box(Modifier.offset(x = 180.dp).size(50.dp).cloudy(sky, 8.dp, fallback = BlurFallback.CpuBlur))
  }

  @Test
  fun inPopups() = check(
    beside = { sky ->
      repeat(COUNT) { i ->
        val place = with(LocalDensity.current) {
          IntOffset(20.dp.roundToPx(), (BAND * i + 20.dp).roundToPx())
        }
        Popup(offset = place) {
          Box(Modifier.size(widthOf(i), heightOf(i)).measured(i).gain(sky, i))
        }
      }
    },
  )

  private companion object {
    const val COUNT = 4
    const val TOLERANCE = 6
    const val TIMEOUT_MS = 15_000L
    val BAND: Dp = 100.dp
    val GAINS = listOf(0.5f, 0.25f, 0.75f, 0.4f)

    fun widthOf(i: Int): Dp = (90 + 20 * i).dp

    fun heightOf(i: Int): Dp = (60 - 8 * i).dp
  }
}
