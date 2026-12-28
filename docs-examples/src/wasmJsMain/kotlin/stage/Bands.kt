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

package stage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.liquidGlass
import com.skydoves.cloudy.mirage
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import examples.dots
import org.jetbrains.compose.resources.Font
import stage.resources.Res
import stage.resources.martian_code
import kotlin.math.roundToInt

private val Paper =
  listOf(Color(0xFFFF5A1F), Color(0xFFF3EFE4), Color(0xFF2B3BFF), Color(0xFFC8F03C))
private val Inks =
  listOf(Color(0xFF1A0A3C), Color(0xFFE0218A), Color(0xFFFFF2DC), Color(0xFF0B3D2E))

/**
 * Lines of code as wide as the page, each drawn with the effect that it names. The page puts a label at
 * the top of each band, and has the same lines as text for when this does not run (`bands.ts`).
 *
 * `v0` to `v3` are the values in the lines, and `grow0` to `grow3` the shares of the height. `only` keeps
 * one line, for the head of its page.
 */
@Composable
internal fun Bands(props: Props) {
  val only = props.text("only")?.toInt()
  Column(Modifier.fillMaxSize()) {
    for (index in 0..3) {
      if (only != null && only != index) continue
      val share = props.number("grow$index", 1f, 0.05f..9f)
      Band(index, props.number("v$index", 0f, 0f..100f), Modifier.weight(share))
    }
  }
}

@OptIn(ExperimentalMirage::class)
@Composable
private fun Band(index: Int, value: Float, modifier: Modifier) {
  BoxWithConstraints(
    modifier.fillMaxWidth().clipToBounds().background(Paper[index]),
  ) {
    val number = value.roundToInt()
    val phone = maxWidth < 600.dp
    when (index) {
      0 -> Line(".cloudy($number.dp)", Inks[0], Modifier.cloudy(radius = value.dp))

      1 -> {
        val sky = rememberSky()
        Line(".cloudy(sky, $number.dp)", Inks[1], Modifier.sky(sky).background(Paper[1]))
        // The letters of a phone are small, so the glass stays next to the name of the API.
        val bar = maxWidth * if (phone) 0.24f else 0.3f
        val start = if (phone) maxWidth * 0.55f else 0.dp
        Box(
          Modifier
            .padding(top = LABEL.dp)
            .offset { IntOffset((start + (maxWidth - bar - start) * (value / 40f)).roundToPx(), 0) }
            .width(bar)
            .fillMaxHeight()
            .cloudy(sky = sky, radius = value.dp, tint = Color.White.copy(alpha = 0.3f))
            .border(1.5.dp, Color.White),
        )
      }

      2 -> {
        val lens = if (phone) {
          DpSize(maxWidth * 0.3f, min(maxHeight * 0.7f, maxWidth * 0.42f))
        } else {
          DpSize(maxWidth * 0.48f, min(maxHeight * 0.86f, maxWidth * 0.5f))
        }
        Line(
          ".liquidGlass(center)",
          Inks[2],
          Modifier
            .liquidGlass(
              lensCenter = Offset(constraints.maxWidth * value, constraints.maxHeight / 2f),
              lensSize = lens,
              cornerRadius = min(lens.width, lens.height) / 2,
              refractionHeight = 0.6f,
              refractionAmount = 0.55f,
              dispersion = 0.7f,
              tint = Color.White.copy(alpha = 0.08f),
            )
            .background(Paper[2]),
        )
      }

      // The blur gives the edges of the letters a slope, which the dots turn into smaller dots.
      else -> Line(
        ".mirage{dots($number.dp)}",
        Inks[3],
        Modifier.mirage { dots(value.dp) }.cloudy(radius = value.dp * 0.45f),
      )
    }
  }
}

/** Large text for a shader example, in the colors of the shader band. */
@Composable
fun Lines(modifier: Modifier = Modifier) {
  Column(Modifier.fillMaxSize().background(Paper[3])) {
    Column(modifier.fillMaxSize()) {
      for (text in listOf("half", "tone")) Line(text, Inks[3], Modifier.weight(1f), label = 0f)
    }
  }
}

@Composable
private fun Line(text: String, ink: Color, modifier: Modifier, label: Float = LABEL) {
  val measurer = rememberTextMeasurer()
  val family = FontFamily(Font(Res.font.martian_code, FontWeight.ExtraBold))
  val block = remember(text, family) {
    measurer.measure(text, TextStyle(fontFamily = family, fontSize = 200.sp), softWrap = false)
  }
  Canvas(modifier.fillMaxSize()) {
    // The letters fill the width and the height, so a band that opens stretches them.
    val across = size.width * 0.965f / block.size.width
    val top = label * density
    val down = (size.height - top) * 0.94f / (block.size.height * INK)
    withTransform({
      translate(
        (size.width - block.size.width * across) / 2f,
        top - block.size.height * down * ABOVE_INK,
      )
      scale(across, down, Offset.Zero)
    }) { drawText(block, ink) }
  }
}

/** The part of the line box that the letters fill, from the top of `l` to the bottom of `y`. */
private const val INK = 0.95f
private const val ABOVE_INK = 0.07f

/** The height of the page's label at the top of a band, in dp. */
private const val LABEL = 30f
