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

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Picks between the shader and the overlay fallback of `Modifier.liquidGlass` by API level. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal class LiquidGlassModifierTest {

  @Test
  @Config(sdk = [Build.VERSION_CODES.S, Build.VERSION_CODES.S_V2])
  fun `below API 33 the fallback overlay is drawn inside the lens only`() {
    val image = renderDesaturatingLens()
    assertEquals(FALLBACK_OVERLAY_ON_GREEN, image.getPixel(CENTER, CENTER))
    assertEquals(Color.Green.toArgb(), image.getPixel(OUTSIDE_LENS, OUTSIDE_LENS))
  }

  /** Robolectric does not run the shader, so this only proves that the fallback is not used. */
  @Test
  @Config(sdk = [Build.VERSION_CODES.TIRAMISU, Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
  fun `from API 33 the fallback overlay is not drawn`() {
    assertNotEquals(FALLBACK_OVERLAY_ON_GREEN, renderDesaturatingLens().getPixel(CENTER, CENTER))
  }

  /** Such as a lens that is dragged to the edge. The shader paints nothing there either. */
  @Test
  @Config(sdk = [Build.VERSION_CODES.S])
  fun `below API 33 a lens over the edge paints only inside its node`() {
    for (zoom in listOf(1f, 1.5f)) {
      val image = render {
        Box(
          Modifier
            .size(100.dp)
            .liquidGlass(
              lensCenter = Offset.Zero,
              lensSize = DpSize(60.dp, 60.dp),
              saturation = 0f,
              tint = Color.Red.copy(alpha = 0.5f),
              rimWidth = 4.dp,
              zoom = zoom,
            )
            .background(Color.Green),
        )
      }
      val surroundings = image.getPixel(5, 5)
      for (i in 0 until image.width) {
        assertEquals("zoom $zoom, above at $i", surroundings, image.getPixel(i, BOX_TOP - 1))
        assertEquals("zoom $zoom, beside at $i", surroundings, image.getPixel(BOX_TOP - 1, i))
      }
      assertNotEquals("zoom $zoom", Color.Green.toArgb(), image.getPixel(BOX_TOP + 5, BOX_TOP + 5))
    }
  }

  /** Such as the shadow or the badge of a card. */
  @Test
  @Config(sdk = [Build.VERSION_CODES.S])
  fun `below API 33 content that overflows its node stays whole under a magnifying lens`() {
    val image = render {
      Box(
        Modifier
          .size(100.dp)
          .liquidGlass(lensCenter = Offset(50f, 0f), lensSize = DpSize(60.dp, 60.dp), zoom = 1.5f)
          .drawBehind { drawRect(Color.Blue, Offset(0f, -20f), Size(100f, 120f)) },
      )
    }
    for (y in BOX_TOP - 20 until BOX_TOP) {
      assertEquals("row $y", Color.Blue.toArgb(), image.getPixel(CENTER, y))
    }
  }

  @Test
  @Config(sdk = [Build.VERSION_CODES.S])
  fun `below API 33 the rim is a stroke as wide as rimWidth`() {
    for (rimWidth in listOf(4, 12)) {
      assertEquals(
        rimWidth,
        strokeWidth {
          liquidGlass(
            lensCenter = Offset(50f, 50f),
            lensSize = DpSize(60.dp, 60.dp),
            cornerRadius = 0.dp,
            rimWidth = rimWidth.dp,
            zoom = 1f,
          )
        },
      )
    }
  }

  @Suppress("DEPRECATION")
  @Test
  @Config(sdk = [Build.VERSION_CODES.S])
  fun `below API 33 the deprecated edge keeps its stroke width`() {
    for ((edge, width) in listOf(0f to 0, 0.2f to 4, 0.6f to 12)) {
      assertEquals(
        width,
        strokeWidth {
          liquidGlass(
            lensCenter = Offset(50f, 50f),
            lensSize = Size(60f, 60f),
            cornerRadius = 0f,
            edge = edge,
            zoom = 1f,
          )
        },
      )
    }
  }

  private fun strokeWidth(glass: @Composable Modifier.() -> Modifier): Int {
    val image = render { Box(Modifier.size(100.dp).glass().background(Color.Black)) }
    val rows = BOX_TOP until CENTER
    return rows.count { y -> image.getPixel(CENTER, y) != Color.Black.toArgb() }
  }

  private fun renderDesaturatingLens(): Bitmap = render {
    Box(
      Modifier
        .size(100.dp)
        .liquidGlass(
          lensCenter = Offset(50f, 50f),
          lensSize = DpSize(40.dp, 40.dp),
          saturation = 0f,
          rimWidth = 0.dp,
        )
        .background(Color.Green),
    )
  }

  private companion object {
    const val CENTER = 100
    const val BOX_TOP = 50
    const val OUTSIDE_LENS = 60

    /** 30% gray over green; the shader would turn green into gray instead. */
    val FALLBACK_OVERLAY_ON_GREEN = 0xFF29DB29.toInt()
  }
}
