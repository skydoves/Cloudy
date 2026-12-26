@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.skydoves.cloudy.ImageFilterShader
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.LiquidGlassDefaults
import com.skydoves.cloudy.LiquidGlassSpecular
import com.skydoves.cloudy.MirageShaders
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.UniformFloat
import com.skydoves.cloudy.liquidGlass
import com.skydoves.cloudy.mirage

@Composable
fun PlainGlass(center: Offset, content: @Composable () -> Unit) {
  Box(
    modifier = Modifier.liquidGlass(
      lensCenter = center,
      lensSize = Size(160f, 100f),
      refractionHeight = 0.3f,
      refractionAmount = 0.2f,
      rimWidth = 0f,
      specular = LiquidGlassDefaults.NoSpecular,
    ),
  ) { content() }
}

@Composable
fun TintedGlass(center: Offset, content: @Composable () -> Unit) {
  Box(
    modifier = Modifier.liquidGlass(
      center, Size(160f, 100f), 30f, 0.3f, 0.2f, 0f, 1f, 1f, Color(0x3300FF00), 10f,
    ),
  ) { content() }
}

@Composable
fun GlowingGlass(center: Offset, content: @Composable () -> Unit) {
  Box(
    modifier = Modifier.liquidGlass(
      lensCenter = center,
      lensSize = Size(160f, 100f),
      rimWidth = 8f,
      specular = LiquidGlassSpecular(intensity = 0.5f, sharpness = 6f),
    ),
  ) { content() }
}

class FadeParams : ShaderUniforms() {
  val fade: UniformFloat by uniform(0.5f)
}

private const val FADE = """
half4 main(float2 xy) {
    half4 src = content.eval(xy);
    return half4(src.rgb * half(fade), src.a);
}
"""

val Fade: ImageFilterShader<FadeParams> = MirageShader.imageFilter(
  name = "fade",
  uniformsFactory = ::FadeParams,
  agsl = FADE,
  sksl = FADE,
)

@Composable
fun FadedDuotone(fade: Float, content: @Composable () -> Unit) {
  Box(
    modifier = Modifier.mirage {
      filter(shader = MirageShaders.Duotone)
      filter(shader = Fade, uniforms = { fade(fade) })
    },
  ) { content() }
}
