@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.LiquidGlassDefaults
import com.skydoves.cloudy.LiquidGlassSpecular
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.MirageShaders
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.liquidGlass
import com.skydoves.cloudy.mirage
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
  private val lens = Size(160f, 100f)

  /** Passes when [actual] draws what one of the [expected] modifiers draws. */
  private fun same(actual: @Composable () -> Unit, vararg expected: @Composable () -> Modifier) {
    val picture = render(content = actual)
    val differences = expected.map { modifier ->
      maxDifference(picture, render { Box(modifier()) { Checkers() } }, 0 until SIDE, 0 until SIDE)
    }
    assertTrue(differences.min() <= 2f, "differences $differences")
  }

  @Test
  fun plain() = same({ PlainGlass(center) { Checkers() } }, {
    Modifier.liquidGlass(
      center, lens, refractionHeight = 0.3f, refractionAmount = 0.2f, rimWidth = 0f,
      specular = LiquidGlassDefaults.NoSpecular,
    )
  })

  // The README maps edge to rimWidth = edge * 20, and 12 to the rim that 0.7.x really drew with a shader.
  @Composable
  private fun tinted(rim: Float) = Modifier.liquidGlass(
    center, lens, 30f, 0.3f, 0.2f, 0f, 1f, 1f, Color(0x3300FF00), rimWidth = rim,
  )

  @Test
  fun tinted() = same({ TintedGlass(center) { Checkers() } }, { tinted(10f) }, { tinted(12f) })

  @Composable
  private fun glowing(rim: Float) =
    Modifier.liquidGlass(center, lens, rimWidth = rim, specular = LiquidGlassSpecular(0.5f, 6f))

  @Test
  fun glowing() = same({ GlowingGlass(center) { Checkers() } }, { glowing(8f) }, { glowing(12f) })

  @Test
  fun faded() {
    val fade = MirageShader.imageFilter("reference", ::ReferenceFade, REFERENCE, REFERENCE)
    same({ FadedDuotone(0.3f) { Checkers() } }, {
      Modifier.mirage {
        filter(MirageShaders.Duotone)
        filter(fade) { fade(0.3f) }
      }
    })
  }

  @Test
  fun hasNoDeprecatedCalls() = assertTrue(deprecations.isEmpty(), deprecations)
}
