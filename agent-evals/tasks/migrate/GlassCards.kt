@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.skydoves.cloudy.CompositeOptic
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.LiquidGlassGlow
import com.skydoves.cloudy.MirageOptics
import com.skydoves.cloudy.MirageParams
import com.skydoves.cloudy.Optic
import com.skydoves.cloudy.UFloat
import com.skydoves.cloudy.liquidGlass
import com.skydoves.cloudy.mirage

@Composable
fun PlainGlass(center: Offset, content: @Composable () -> Unit) {
  Box(
    modifier = Modifier.liquidGlass(
      lensCenter = center,
      lensSize = Size(160f, 100f),
      refraction = 0.3f,
      curve = 0.2f,
      edge = 0f,
    ),
  ) { content() }
}

@Composable
fun TintedGlass(center: Offset, content: @Composable () -> Unit) {
  Box(
    modifier = Modifier.liquidGlass(
      center, Size(160f, 100f), 30f, 0.3f, 0.2f, 0f, 1f, 1f, Color(0x3300FF00), 0.5f,
    ),
  ) { content() }
}

@Composable
fun GlowingGlass(center: Offset, content: @Composable () -> Unit) {
  Box(
    modifier = Modifier.liquidGlass(
      lensCenter = center,
      lensSize = Size(160f, 100f),
      edge = 0.4f,
      glow = LiquidGlassGlow(intensity = 0.5f, sharpness = 6f),
    ),
  ) { content() }
}

class FadeParams : MirageParams() {
  val fade: UFloat by uniform(0.5f)
}

private const val FADE = """
half4 main(float2 xy) {
    half4 src = content.eval(xy);
    return half4(src.rgb * half(fade), src.a);
}
"""

val Fade: CompositeOptic<FadeParams> = Optic.composite(
  name = "fade",
  paramsFactory = ::FadeParams,
  agsl = FADE,
  sksl = FADE,
)

@Composable
fun FadedDuotone(fade: Float, content: @Composable () -> Unit) {
  Box(
    modifier = Modifier.mirage {
      filter(optic = MirageOptics.Duotone)
      filter(optic = Fade, params = { fade(fade) })
    },
  ) { content() }
}
