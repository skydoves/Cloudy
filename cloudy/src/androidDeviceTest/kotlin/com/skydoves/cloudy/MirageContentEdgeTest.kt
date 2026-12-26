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
import android.os.Build
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.graphics.Color as ComposeColor

/**
 * What `content.eval` reads past the edge of the content on the AGSL band. Each shader paints a pixel red
 * where the sample was opaque and green where it was transparent, over content that is opaque everywhere.
 *
 * API 33 and 34 repeat the edge color, and later versions read transparent.
 */
@SdkSuppress(minSdkVersion = 33)
internal class MirageContentEdgeTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private class NoUniforms : ShaderUniforms()

  private fun offsetProbe(x: Float, y: Float): CompositeShader<*> {
    val source = "half4 main(float2 xy) { " +
      "half a = content.eval(xy + mirageResolution * float2($x, $y)).a; " +
      "return a > 0.5 ? half4(1.0, 0.0, 0.0, 1.0) : half4(0.0, 1.0, 0.0, 1.0); }"
    return MirageShader.composite("edge", ::NoUniforms, agsl = source, sksl = source)
  }

  private fun capture(content: @Composable () -> Unit): Bitmap {
    composeTestRule.setContent { Box(Modifier.testTag("root")) { content() } }
    composeTestRule.waitForIdle()
    return composeTestRule.onNodeWithTag("root").captureToImage().asAndroidBitmap()
      .copy(Bitmap.Config.ARGB_8888, false)
  }

  /** The colors at the centers of a 4x4 grid, one letter each: R opaque, G transparent. */
  private fun Bitmap.grid(): String = (0 until 4).joinToString("/") { row ->
    (0 until 4).joinToString("") { column ->
      when (getPixel(width * (2 * column + 1) / 8, height * (2 * row + 1) / 8)) {
        Color.RED -> "R"
        Color.GREEN -> "G"
        else -> "?"
      }
    }
  }

  @Test
  fun selfLitReadsPastTheRightEdge() = assertSelfLit(0.5f, 0f, "RRGG/RRGG/RRGG/RRGG")

  @Test
  fun selfLitReadsPastTheTopEdge() = assertSelfLit(0f, -0.5f, "GGGG/GGGG/RRRR/RRRR")

  private fun assertSelfLit(x: Float, y: Float, expected: String) {
    val shader = offsetProbe(x, y)
    val actual = capture {
      Box(Modifier.size(80.dp).mirage { filter(shader) }.background(ComposeColor.Blue))
    }.grid()
    Log.i("MirageContentEdge", "self-lit $x,$y $actual")
    assertEquals(if (REPEATS_THE_EDGE) OPAQUE else expected, actual)
  }

  @Test
  fun backdropReadsPastTheCard() {
    val shader = offsetProbe(0.5f, 0f)
    val actual = capture {
      val sky = rememberSky()
      Box(Modifier.size(80.dp)) {
        Box(Modifier.size(80.dp).sky(sky).background(ComposeColor.Blue))
        Box(Modifier.size(80.dp).mirage(sky = sky) { filter(shader) })
      }
    }.grid()
    Log.i("MirageContentEdge", "backdrop $actual")
    assertEquals(if (REPEATS_THE_EDGE) OPAQUE else "RRGG/RRGG/RRGG/RRGG", actual)
  }

  /** The content is twice as wide as its clipping parent, and the sampled column lies past the clip only. */
  @Test
  fun readsPastAClipInsideTheContent() {
    val shader = offsetProbe(0.25f, 0f)
    val actual = capture {
      Box(Modifier.size(40.dp, 80.dp).clipToBounds()) {
        Box(
          Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
            .size(80.dp).mirage { filter(shader) }.background(ComposeColor.Blue),
        )
      }
    }.grid()
    Log.i("MirageContentEdge", "clipped $actual")
    assertEquals(OPAQUE, actual)
  }

  private companion object {
    val REPEATS_THE_EDGE = Build.VERSION.SDK_INT < 35
    const val OPAQUE = "RRRR/RRRR/RRRR/RRRR"
  }
}
