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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.Else
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.branch
import com.skydoves.cloudy.edsl.greaterThan
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.mirage
import snippets.Cells
import snippets.FrostedNavigation
import snippets.GlassLoupe
import snippets.ReededPanel
import snippets.dim
import snippets.renderPng
import snippets.spotlight
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val SIDE = 400

private class TwoGains : ShaderUniforms() {
  val first by uniform(1f)
  val second by uniform(2f)
}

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
  fun reededPanelChangesOnlyItsArea() {
    val picture = render { ReededPanel(background = { Stripes() }, controls = {}) }
    // The panel is 144 pixels high at density 2, with 32 pixels below it.
    assertTrue(difference(picture, plain, 240..350, 60..340) > 40)
    assertTrue(difference(picture, plain, 0..200) == 0)
  }

  @Test
  fun spotlightShadesOutsideItsCircle() {
    val picture = render { Stripes(Modifier.spotlight({ Offset(200f, 200f) }, { 50.dp })) }
    assertTrue(difference(picture, plain, 190..210, 150..250) <= 1)
    assertTrue(difference(picture, plain, 0..40) > 150)
  }

  @Test
  fun dimDarkensTheContent() {
    val picture = render { Stripes(Modifier.mirage { filter(dim { 0.5f }) }) }
    // The third row is inside a white stripe.
    assertTrue((picture.getRGB(200, 3) and 0xFF) in 120..135)
  }

  @Test
  fun cellsHideTheStripes() {
    val picture = render { Stripes(Modifier.mirage { filter(Cells) { cell(20f) } }) }
    assertTrue(contrast(picture, 100..300) < contrast(plain, 100..300) / 3)
  }

  /** When the first part fails, the library no longer needs the type: remove the advice from the skill. */
  @Test
  fun branchOfUniformsNeedsItsType() {
    assertFailsWith<ClassCastException> {
      MirageShader.generate("untyped", ::TwoGains) { xy ->
        val gain = branch(xy.x greaterThan 1f) { first } Else { second }
        half4(gain)
      }
    }
    MirageShader.generate("typed", ::TwoGains) { xy ->
      half4(branch<Float1>(xy.x greaterThan 1f) { first } Else { second })
    }
    MirageShader.imageFilter {
      content(xy) * branch(xy.x greaterThan 1f) { uniform(1f) }.Else { uniform(2f) }
    }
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
