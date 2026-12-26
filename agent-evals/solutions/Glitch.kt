@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.*
import com.skydoves.cloudy.mirage

class GlitchUniforms : ShaderUniforms() {
  val center by uniform(Offset.Zero)
  val amount by uniform(1f)
}

private val Glitch = MirageShader.composite("glitch", ::GlitchUniforms) { xy ->
  val ring by shaderFunction(Float2Type, Float1Type, Float1Type) { p, r -> abs(length(p) - r) }
  val left = sampleContent(xy - float2(6f, 0f))
  val here = sampleContent(xy)
  val right = sampleContent(xy + float2(6f, 0f))
  val split = left.rgb * half3(1f, 0f, 0f) + here.rgb * half3(0f, 1f, 0f) + right.rgb * half3(0f, 0f, 1f)
  val before by local(half4(split, here.a))
  var color by local(before)
  If(float1(8f) greaterThan ring(xy - center, float1(50f))) {
    color = half4(half3(1f) - color.rgb, color.a)
  }
  mix(before, color, amount)
}

fun Modifier.glitch(center: () -> Offset, amount: () -> Float): Modifier =
  mirage { filter(Glitch) { center(center()); amount(amount()) } }
