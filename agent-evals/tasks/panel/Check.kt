@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky
import kotlin.test.Test
import kotlin.test.assertTrue

/** The columns between the rounded corners, whose edge depends on how the shape is clipped. */
private val INNER = 40..199

class Check {
  private fun player(density: Float = 1f) = render(density = density) {
    Player(cover = { Checkers() }, controls = {
      Box(Modifier.align(Alignment.Center).size(20.dp).background(Color.Red))
    })
  }

  private val picture = player()

  private fun expected(density: Float) = render(density = density) {
    val sky = rememberSky()
    Box(Modifier.fillMaxSize()) {
      Box(Modifier.fillMaxSize().sky(sky)) { Checkers() }
      Box(
        Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().height(80.dp).cloudy(
          sky = sky,
          texture = CloudyTextures.Reeded { ribWidth(16.dp) },
          tint = Color.Black.copy(alpha = 0.4f),
          shape = RoundedCornerShape(24.dp),
        ),
      )
    }
  }

  // The panel covers 16..223 x 144..223 at density 1. The controls are at 110..129 x 174..193.
  @Test
  fun drawsTheGlass() {
    val difference = maxDifference(picture, expected(1f), INNER, 150..170)
    assertTrue(difference <= 3f, "difference $difference")
  }

  @Test
  fun keepsItsSizeOnDenseScreens() {
    // At density 2 the panel is 160 pixels high and ends 32 pixels above the bottom.
    val difference = maxDifference(player(2f), expected(2f), 80..159, 55..95)
    assertTrue(difference <= 3f, "difference $difference")
  }

  @Test
  fun followsTheRoundedCorners() {
    val difference = maxDifference(picture, render { Checkers() }, 17..20, 145..148)
    assertTrue(difference <= 1f, "difference $difference")
  }

  /** The edge of a 24 dp corner crosses the diagonal at 46 x 62. A few pixels beside it, no way of clipping matters. */
  @Test
  fun hasTheRadius() {
    val dense = player(2f)
    val outside = maxDifference(dense, render(density = 2f) { Checkers() }, 43..44, 59..60)
    val inside = maxDifference(dense, expected(2f), 48..49, 64..65)
    assertTrue(outside <= 3f && inside <= 3f, "outside $outside, inside $inside")
  }

  @Test
  fun leavesTheRestAlone() {
    val difference = maxDifference(picture, render { Checkers() }, 0 until SIDE, 0..142)
    assertTrue(difference <= 1f, "difference $difference")
  }

  @Test
  fun leavesTheControlsSharp() = assertTrue(difference(picture[120, 184], Color.Red) <= 1f)

  /** Android 9 and earlier show only the fallback. Either modifier can draw it. */
  @Test
  fun coversTheCoverOnOldAndroid() = assertTrue(
    Regex("fallback\\s*=\\s*(MirageFallback\\.Solid\\(\\s*(color\\s*=\\s*)?)?(Color\\.DarkGray|Color\\(0xFF444444\\))(?!\\s*\\.copy)") in source,
    "no opaque fallback",
  )
}
