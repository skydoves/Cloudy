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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.graphics.Color as ComposeColor

/**
 * What `content.eval` reads past the edge of the content on the AGSL band. Each shader paints a pixel red
 * where the sample was opaque and green where it was transparent. The content is opaque in some quarters
 * only, so that a shader that ignores its offset shows as well.
 *
 * API 33 and 34 repeat the edge color, and later versions read transparent.
 */
@SdkSuppress(minSdkVersion = 33)
internal class MirageContentEdgeTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private val repeatsTheEdge = Build.VERSION.SDK_INT < 35

  private class NoUniforms : ShaderUniforms()

  /** Reads the content a quarter of its size away in the direction ([x], [y]). */
  private fun quarterAway(x: Int, y: Int): CompositeShader<*> {
    val source = "half4 main(float2 xy) { " +
      "half a = content.eval(xy + mirageResolution * 0.25 * float2($x.0, $y.0)).a; " +
      "return a > 0.5 ? half4(1.0, 0.0, 0.0, 1.0) : half4(0.0, 1.0, 0.0, 1.0); }"
    return MirageShader.composite("edge", ::NoUniforms, agsl = source, sksl = source)
  }

  private fun Modifier.opaqueColumns(vararg quarters: Int) = drawBehind {
    for (i in quarters) {
      drawRect(ComposeColor.Blue, Offset(size.width * i / 4, 0f), size.copy(width = size.width / 4))
    }
  }

  private fun Modifier.opaqueRows(vararg quarters: Int) = drawBehind {
    for (i in quarters) {
      drawRect(
        ComposeColor.Blue,
        Offset(0f, size.height * i / 4),
        size.copy(
          height =
          size.height / 4,
        ),
      )
    }
  }

  /** The colors at the centers of a 4x4 grid, one letter each: R opaque, G transparent. */
  private fun capture(content: @Composable () -> Unit): String {
    composeTestRule.setContent { Box(Modifier.testTag("root")) { content() } }
    composeTestRule.waitForIdle()
    val bitmap = composeTestRule.onNodeWithTag("root").captureToImage().asAndroidBitmap()
      .copy(Bitmap.Config.ARGB_8888, false)
    return (0 until 4).joinToString("/") { row ->
      (0 until 4).joinToString("") { column ->
        val x = bitmap.width * (2 * column + 1) / 8
        val y = bitmap.height * (2 * row + 1) / 8
        when (bitmap.getPixel(x, y)) {
          Color.RED -> "R"
          Color.GREEN -> "G"
          else -> "?"
        }
      }
    }
  }

  @Test
  fun selfLitReadsPastTheRightEdge() {
    val shader = quarterAway(1, 0)
    val actual = capture {
      Box(Modifier.size(80.dp).mirage { filter(shader) }.opaqueColumns(0, 3))
    }
    assertEquals(if (repeatsTheEdge) "GGRR/GGRR/GGRR/GGRR" else "GGRG/GGRG/GGRG/GGRG", actual)
  }

  @Test
  fun selfLitReadsPastTheTopEdge() {
    val shader = quarterAway(0, -1)
    val actual = capture {
      Box(Modifier.size(80.dp).mirage { filter(shader) }.opaqueRows(0, 3))
    }
    assertEquals(if (repeatsTheEdge) "RRRR/RRRR/GGGG/GGGG" else "GGGG/RRRR/GGGG/GGGG", actual)
  }

  @Test
  fun backdropReadsPastTheCard() {
    val shader = quarterAway(1, 0)
    val actual = capture {
      val sky = rememberSky()
      Box(Modifier.size(80.dp)) {
        Box(Modifier.size(80.dp).sky(sky).opaqueColumns(0, 3))
        Box(Modifier.size(80.dp).mirage(sky = sky) { filter(shader) })
      }
    }
    assertEquals(if (repeatsTheEdge) "GGRR/GGRR/GGRR/GGRR" else "GGRG/GGRG/GGRG/GGRG", actual)
  }

  /** The parent shows the left half of the content, and only the quarter right after that is opaque. */
  @Test
  fun readsContentPastTheClipOfAParent() {
    val shader = quarterAway(1, 0)
    val actual = capture {
      Box(Modifier.size(40.dp, 80.dp).clipToBounds()) {
        Box(
          Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
            .size(80.dp).mirage { filter(shader) }.opaqueColumns(2),
        )
      }
    }
    assertEquals("GGRR/GGRR/GGRR/GGRR", actual)
  }
}
