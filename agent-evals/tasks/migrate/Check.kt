@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.LiquidGlassDefaults
import com.skydoves.cloudy.LiquidGlassSpecular
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.liquidGlass
import com.skydoves.cloudy.mirage
import com.skydoves.cloudy.shaders.CloudyTextures
import kotlin.test.Test
import kotlin.test.assertTrue

class ReferenceFade : ShaderUniforms() {
  val fade by uniform(0.5f)
}

private const val REFERENCE = """
half4 main(float2 xy) {
    half4 src = content.eval(xy);
    return half4(src.rgb * half(fade), src.a);
}
"""

class Check {
  private val center = Offset(120f, 120f)

  /** 0.7.x took its lengths in pixels. */
  @Composable
  private fun px(value: Float) = with(LocalDensity.current) { value.toDp() }

  private val lens @Composable get() = DpSize(px(160f), px(100f))

  /** Passes when [actual] draws what one of the [expected] modifiers draws. */
  private fun same(actual: @Composable () -> Unit, vararg expected: @Composable () -> Modifier) {
    for (density in listOf(1f, 2f, 3f)) {
      val picture = render(density = density, content = actual)
      val differences = expected.map { modifier ->
        val wanted = render(density = density) { Box(modifier()) { Checkers() } }
        maxDifference(picture, wanted, 0 until SIDE, 0 until SIDE)
      }
      assertTrue(differences.min() <= 2f, "density $density: differences $differences")
    }
  }

  @Test
  fun plain() = same({ PlainGlass(center) { Checkers() } }, {
    Modifier.liquidGlass(
      center, lens, px(50f), refractionHeight = 0.3f, refractionAmount = 0.2f, rimWidth = 0.dp,
      specular = LiquidGlassDefaults.NoSpecular,
    )
  })

  /** Without the highlight the shader draws no rim, but Android 12L and earlier still draw one of rimWidth. */
  @Test
  fun plainHasNoRimOnOldAndroid() {
    val plain = source.substringAfter("fun PlainGlass").substringBefore("@Composable\nfun ")
    assertTrue(Regex("rimWidth\\s*=\\s*[^,\n]*(?<![0-9.])0(\\.0+)?f?\\b(?!\\.[0-9])") in plain, "the rim is not 0")
  }

  // The README maps edge to edge * 20 pixels, and 12 to the rim that 0.7.x really drew with a shader.
  @Composable
  private fun tinted(rim: Float) = Modifier.liquidGlass(
    center, lens, px(30f), 0.3f, 0.2f, 0f, 1f, 1f, Color(0x3300FF00), rimWidth = px(rim),
  )

  @Test
  fun tinted() = same({ TintedGlass(center) { Checkers() } }, { tinted(10f) }, { tinted(12f) })

  @Composable
  private fun glowing(rim: Float) =
    Modifier.liquidGlass(center, lens, px(50f), rimWidth = px(rim), specular = LiquidGlassSpecular(0.5f, 6f))

  @Test
  fun glowing() = same({ GlowingGlass(center) { Checkers() } }, { glowing(8f) }, { glowing(12f) })

  @Test
  fun faded() {
    val fade = MirageShader.imageFilter("reference", ::ReferenceFade, REFERENCE, REFERENCE)
    same({ FadedDuotone(0.3f) { Checkers() } }, {
      Modifier.mirage {
        filter(CloudyTextures.Duotone)
        filter(fade) { fade(0.3f) }
      }
    })
  }

  @Test
  fun hasNoDeprecatedCalls() = assertTrue(deprecations.isEmpty(), deprecations)
}
