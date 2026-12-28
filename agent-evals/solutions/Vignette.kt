@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.mirage

fun Modifier.vignette(strength: () -> Float): Modifier = mirage {
  imageFilter {
    val src = content(xy)
    val d = length(xy / resolution - 0.5f)
    src.copy(rgb = src.rgb * (1f - uniform(strength) * smoothstep(0.3f, 0.75f, d)))
  }
}
