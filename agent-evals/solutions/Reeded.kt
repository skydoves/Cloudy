@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.*
import com.skydoves.cloudy.mirage

class ReededUniforms : ShaderUniforms() {
  val reed by uniform(24f)
  val bend by uniform(0f)
}

private val Reeded = MirageShader.imageFilter("reeded", ::ReededUniforms) { content, xy ->
  val u by local(fract(xy.x / reed) * 2f - 1f)
  val x by local(clamp(xy.x + bend * u * u * u, float1(0.5f), mirageResolution.x - 0.5f))
  val y = List(5) { clamp(xy.y + (it * 2f - 4f), float1(0.5f), mirageResolution.y - 0.5f) }
  val sum = y.map { content.eval(float2(x, it)).rgb }.reduce { a, b -> a + b }
  val shade = select(abs(u) greaterThan 0.9f, float1(0.7f), float1(1f))
  half4(sum * (shade * 0.2f), half(1f))
}

/** Shows the content through a sheet of vertical glass reeds. */
fun Modifier.reeded(reed: () -> Float, bend: () -> Float): Modifier = mirage {
  filter(Reeded) {
    reed(reed())
    bend(bend())
  }
}
