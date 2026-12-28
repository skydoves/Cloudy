@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.mirage

/** Dims each third of the content by its own factor. */
fun Modifier.gains(left: () -> Float, middle: () -> Float, right: () -> Float): Modifier = mirage {
  imageFilter {
    val x = xy.x / resolution.x
    val gain = When {
      (x lessThan 1f / 3f) then { uniform(left) }
      (x lessThan 2f / 3f) then { uniform(middle) }
      otherwise { uniform(right) }
    }
    val src = content(xy)
    src.copy(rgb = src.rgb * gain)
  }
}
