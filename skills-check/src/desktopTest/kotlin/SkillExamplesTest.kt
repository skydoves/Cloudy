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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import snippets.FrostedNavigation
import snippets.GlassLoupe
import snippets.PearlCover
import snippets.renderPng
import snippets.spotlight
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

private const val SIDE = 400

/** Draws the examples of the skill, with the skill's own recipe, and checks that each effect is visible. */
class SkillExamplesTest {
  private val plain = render { Stripes() }

  @Test
  fun frostedNavigationBlursOnlyItsSurface() {
    val picture = render { FrostedNavigation(background = { Stripes() }, tabs = {}) }
    // The bar is 128 pixels high at density 2.
    assertTrue(contrast(picture, 320..380) < contrast(plain, 320..380) / 3)
    assertTrue(difference(picture, plain, 0..200) == 0)
  }

  @Test
  fun glassLoupeBendsTheMap() {
    val picture = render { GlassLoupe(map = { Stripes() }, label = {}) }
    assertTrue(difference(picture, plain, 110..290) > 40)
    assertTrue(difference(picture, plain, 0..80) <= 1)
  }

  @Test
  fun pearlCoverChangesTheCover() {
    val picture = render { PearlCover(cover = { Stripes() }) }
    assertTrue(difference(picture, plain, 0 until SIDE) > 40)
  }

  @Test
  fun spotlightShadesOutsideItsCircle() {
    val picture = render { Stripes(Modifier.spotlight({ Offset(200f, 200f) }, { 100f })) }
    assertTrue(difference(picture, plain, 190..210, 150..250) <= 1)
    assertTrue(difference(picture, plain, 0..40) > 150)
  }

  private fun render(content: @Composable () -> Unit): BufferedImage {
    val file = File.createTempFile("skill", ".png")
    try {
      renderPng(file, SIDE, SIDE, content)
      return ImageIO.read(file)
    } finally {
      file.delete()
    }
  }

  private fun difference(
    a: BufferedImage,
    b: BufferedImage,
    ys: IntRange,
    xs: IntRange = 0 until
      SIDE,
  ): Int = ys.maxOf { y ->
    xs.maxOf { x ->
      listOf(0, 8, 16).maxOf {
        abs((a.getRGB(x, y) shr it and 0xFF) - (b.getRGB(x, y) shr it and 0xFF))
      }
    }
  }

  private fun contrast(image: BufferedImage, ys: IntRange): Int {
    val values = ys.map { image.getRGB(SIDE / 2, it) and 0xFF }
    return values.max() - values.min()
  }
}

@Composable
private fun Stripes(modifier: Modifier = Modifier) = Canvas(modifier.size((SIDE / 2).dp)) {
  for (row in 0 until SIDE / 8) {
    val color = if (row % 2 == 0) Color.White else Color(0xFF203040)
    drawRect(color, Offset(0f, row * 8f), Size(size.width, 8f))
  }
}
