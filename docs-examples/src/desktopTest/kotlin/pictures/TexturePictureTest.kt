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
package pictures

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.use
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import org.jetbrains.compose.resources.Font
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import pages.effects.texture.RipplePanel
import stage.resources.Res
import stage.resources.martian_code
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Draws the picture at the top of `effects/texture.md` with the `RipplePanel` of that page, and fails when
 * the page has other code than the picture. `./gradlew :docs-examples:desktopTest -PrecordPictures` draws it again.
 */
class TexturePictureTest {

  @Test
  fun thePictureShowsTheCodeOfThePage() {
    val file = File(System.getProperty("pictures"), "texture.png")
    val drawn = draw()
    if (System.getProperty("recordPictures").toBoolean()) {
      file.writeBytes(checkNotNull(drawn.encodeToData()).bytes)
      return
    }
    val saved = Image.makeFromEncoded(file.readBytes())
    assertEquals(saved.width to saved.height, drawn.width to drawn.height)
    val (before, after) = saved.bitmap() to drawn.bitmap()
    val differences = differences(before, after)
    assertTrue(
      differences < 400,
      "$differences pixels differ. If the page is right, record it again",
    )
    val label = labelColor(before).zip(labelColor(after)) { one, other -> abs(one - other) }.max()
    assertTrue(label < 4.0, "The label differs by $label of 255 on average")
  }

  private fun draw(): Image =
    ImageComposeScene(WIDTH, HEIGHT, Density(2f)) { BeforeAndAfter() }.use { scene ->
      // The first frame has no position for the panel yet
      repeat(3) { scene.render(it * 16_000_000L).close() }
      scene.render(3 * 16_000_000L)
    }
}

/** The background alone, and the same background with the panel of the page over it. */
@Composable
private fun BeforeAndAfter() {
  val sky = rememberSky()
  Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
    Background(Modifier.weight(1f))
    Box(Modifier.weight(1f)) {
      Background(Modifier.sky(sky))
      // The panel is as large as its place, and takes the size and the font of its text from here
      Box(Modifier.fillMaxSize().padding(24.dp), propagateMinConstraints = true) {
        CompositionLocalProvider(LocalTextStyle provides label()) { RipplePanel(sky) }
      }
    }
  }
}

@Composable
private fun label() = TextStyle(
  fontSize = 18.sp,
  fontFamily = FontFamily(Font(Res.font.martian_code, FontWeight.ExtraBold)),
)

/** Straight upright bars, because the texture moves the background to the left and the right. */
@Composable
private fun Background(modifier: Modifier) = Canvas(modifier.fillMaxSize()) {
  val bar = size.width / (BARS.size * 3)
  for (i in 0 until BARS.size * 3) {
    drawRect(BARS[i % BARS.size], Offset(i * bar, 0f), Size(bar + 1f, size.height))
  }
}

private val BARS = listOf(
  Color(0xFFFF5A1F),
  Color(0xFF1A0A3C),
  Color(0xFF2B3BFF),
  Color(0xFFC8F03C),
  Color(0xFFE0218A),
)

private const val WIDTH = 1472
private const val HEIGHT = 560

/** The label. Its edges depend on the system that draws it, so only its average color is compared. */
private val LABEL_X = 940..1276
private val LABEL_Y = 250..310

private val CHANNELS = listOf(0, 8, 16)

private fun Image.bitmap() = Bitmap().also {
  it.allocN32Pixels(width, height)
  check(readPixels(it)) { "no pixels" }
}

/** How many pixels of the two pictures, without the label, differ by more than rounding. */
private fun differences(a: Bitmap, b: Bitmap): Int = (0 until HEIGHT).sumOf { y ->
  (0 until WIDTH).count { x ->
    val one = a.getColor(x, y)
    val other = b.getColor(x, y)
    (x !in LABEL_X || y !in LABEL_Y) &&
      CHANNELS.any { abs((one shr it and 0xFF) - (other shr it and 0xFF)) > 3 }
  }
}

/** The average of each color channel in the place of the label. */
private fun labelColor(picture: Bitmap): List<Double> = CHANNELS.map { channel ->
  LABEL_Y.flatMap { y ->
    LABEL_X.map { x -> picture.getColor(x, y) shr channel and 0xFF }
  }.average()
}
