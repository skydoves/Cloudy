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
package demo.tilt

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberGyroLightSource
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import demo.component.Dial
import demo.component.GlassChrome
import demo.component.Plate
import demo.component.Recipe
import demo.theme.LocalLettering
import demo.theme.Palette
import demo.world.WorldArt

/**
 * One large glass disc lit by the tilt of the device, to check by eye that the light keeps coming
 * from the world's up however the device is held.
 */
@Composable
fun TiltScene(art: WorldArt, onBack: () -> Unit) {
  val sky = rememberSky()
  var sweep by remember { mutableFloatStateOf(0.5f) }
  val light = rememberGyroLightSource(tiltGain = sweep * MAX_TILT_GAIN)
  val recipe = remember {
    Recipe(
      summary = "The light follows the tilt sensor. It needs Android 13 or later, or an iPhone. " +
        "Everywhere else it stays still.",
      code = """
        var sweep by remember { mutableFloatStateOf(0.5f) }
        val light = rememberGyroLightSource(tiltGain = sweep * ${MAX_TILT_GAIN}f)
        Modifier.cloudy(sky, light = light)
      """.trimIndent(),
      dials = listOf(Dial("Light sweep", { sweep }) { sweep = it }),
    )
  }

  BoxWithConstraints(Modifier.fillMaxSize()) {
    // The disc fills most of a short window, so an open recipe goes beside it instead of over it.
    val sideBySide = maxWidth > maxHeight
    Plate(art.plate, Modifier.sky(sky))
    BoxWithConstraints(
      Modifier
        .safeDrawingPadding()
        .fillMaxHeight()
        .fillMaxWidth(if (sideBySide) 1f - RECIPE_SHARE else 1f),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        Modifier
          .size(min(maxWidth, maxHeight) * 0.84f)
          .cloudy(
            sky = sky,
            radius = 10.dp,
            tint = Color(0x4D080A18),
            light = light,
            shape = CircleShape,
          ),
        contentAlignment = Alignment.Center,
      ) {
        BasicText(
          "Turn the phone.\nThe bright edge stays on the side that points up.",
          style = LocalLettering.current.body.copy(textAlign = TextAlign.Center),
          modifier = Modifier.fillMaxWidth(0.62f).padding(8.dp),
        )
      }
    }
    GlassChrome(
      sky,
      light,
      recipe,
      Palette.Gold,
      onBack,
      recipeShare = if (sideBySide) RECIPE_SHARE else 1f,
    )
  }
}

private const val MAX_TILT_GAIN = 6f

/** How much of a landscape window's width the recipe card and its button take. */
private const val RECIPE_SHARE = 0.6f
