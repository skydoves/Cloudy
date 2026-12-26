@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.float2
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.length
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.mirageResolution
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.sampleContent
import com.skydoves.cloudy.edsl.smoothstep
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.mirage

class VignetteUniforms : ShaderUniforms() {
  val strength by uniform(0.6f)
}

private val Vignette = MirageShader.composite("vignette", ::VignetteUniforms) { xy ->
  val src = sampleContent(xy)
  val d = length(xy / mirageResolution - float2(0.5f, 0.5f))
  half4(src.rgb * (1f - strength * smoothstep(0.3f, 0.75f, d)), src.a)
}

fun Modifier.vignette(strength: () -> Float): Modifier =
  mirage { filter(Vignette) { strength(strength()) } }
