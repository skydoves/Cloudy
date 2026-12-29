@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.mirage
import com.skydoves.cloudy.shaders.CloudyTextures
import kotlin.test.Test
import kotlin.test.assertTrue

class Check {
  private val picture = render {
    HeroCard(image = { Checkers() }, title = { Box(Modifier.size(80.dp, 30.dp).background(Color.Red)) })
  }

  @Test
  fun keepsTheLook() {
    val expected = render {
      Checkers(Modifier.mirage { filter(CloudyTextures.Reeded) { ribWidth(16.dp) } })
    }
    val difference = maxDifference(picture, expected, 0 until SIDE, 0 until 205)
    assertTrue(difference <= 2f, "difference $difference")
  }

  @Test
  fun leavesTheTitleAlone() = assertTrue(difference(picture[20, 225], Color.Red) <= 1f)

  /** Android 10 to 12 only runs a filter on a captured backdrop. */
  @Test
  fun filtersTheBackdrop() {
    val sky = Regex("(\\w+)(: Sky)?\\s*=\\s*rememberSky\\(\\)").find(source)?.groupValues?.get(1)
    assertTrue(sky != null && Regex("\\.sky\\(\\s*(sky\\s*=\\s*)?$sky\\s*,?\\s*\\)") in source, "nothing records a backdrop")
    assertTrue(
      Regex("(mirage|cloudy)\\(\\s*($sky\\b(?!\\s*=)|(?:(?!\\.sky\\()[\\s\\S]){0,300}?\\bsky\\s*=\\s*$sky\\b)") in source,
      "no effect takes the sky",
    )
  }
}
