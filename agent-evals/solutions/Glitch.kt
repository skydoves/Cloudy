@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.shaderFunction
import com.skydoves.cloudy.mirage

fun Modifier.glitch(center: () -> Offset, amount: () -> Float): Modifier = mirage {
  imageFilter {
    val ring by shaderFunction(Float2, Float1, Float1) { p, r -> abs(length(p) - r) }
    val left = content(xy - float2(6f, 0f))
    val here = content(xy)
    val right = content(xy + float2(6f, 0f))
    var color by local(half4(left.r, here.g, right.b, here.a))
    val before = color
    If(ring(xy - uniform(center), float1(50f)) lessThan 8f) {
      color = color.copy(rgb = 1f - color.rgb)
    }
    mix(before, color, uniform(amount))
  }
}
