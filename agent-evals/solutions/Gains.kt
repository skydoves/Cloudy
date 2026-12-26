@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.*
import com.skydoves.cloudy.mirage

class GainsUniforms : ShaderUniforms() {
  val left by uniform(1f)
  val middle by uniform(1f)
  val right by uniform(1f)
}

private val Gains = MirageShader.imageFilter("gains", ::GainsUniforms) { content, xy ->
  val x = xy.x / mirageResolution.x
  val gain = When<Float1> {
    (x lessThan 1f / 3f) then { left }
    (x lessThan 2f / 3f) then { middle }
    otherwise { right }
  }
  val src = content.eval(xy)
  src.copy(rgb = src.rgb * gain)
}

/** Dims each third of the content by its own factor. */
fun Modifier.gains(left: () -> Float, middle: () -> Float, right: () -> Float): Modifier = mirage {
  filter(Gains) {
    left(left())
    middle(middle())
    right(right())
  }
}
