@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.mirage

/** Shows the content through a sheet of vertical glass reeds. */
fun Modifier.reeded(reed: () -> Float, bend: () -> Float): Modifier = mirage {
  imageFilter {
    val u by local(fract(xy.x / uniform(reed)) * 2f - 1f)
    val x by local(clamp(xy.x + uniform(bend) * u * u * u, float1(0.5f), resolution.x - 0.5f))
    var sum = half3(0f)
    for (i in 0 until 5) {
      sum += content(float2(x, clamp(xy.y + (i * 2f - 4f), float1(0.5f), resolution.y - 0.5f))).rgb
    }
    half4(sum * (select(abs(u) greaterThan 0.9f, 0.7f, 1f) * 0.2f), half(1f))
  }
}
