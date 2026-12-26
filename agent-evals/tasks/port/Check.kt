@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.mirage
import kotlin.test.Test
import kotlin.test.assertTrue

class ReferenceUniforms : ShaderUniforms() {
  val center by uniform(Offset.Zero)
  val amount by uniform(1f)
}

private const val REFERENCE = """
float ring(float2 p, float r) {
    return abs(length(p) - r);
}

half4 main(float2 xy) {
    half4 left = content.eval(xy - float2(6.0, 0.0));
    half4 here = content.eval(xy);
    half4 right = content.eval(xy + float2(6.0, 0.0));
    half4 color = half4(left.r, here.g, right.b, here.a);
    half4 before = color;
    if (ring(xy - center, 50.0) < 8.0) {
        color.rgb = half3(1.0) - color.rgb;
    }
    return mix(before, color, amount);
}
"""

class Check {
  private val reference = MirageShader.imageFilter("reference", ::ReferenceUniforms, REFERENCE, REFERENCE)

  private fun reference(at: Offset, amount: Float) = render {
    Checkers(Modifier.mirage { filter(reference) { center(at); amount(amount) } })
  }

  // Alpha is 0 next to the left and right edge, where a tap leaves the content, so compare the inside.
  private fun error(a: Picture, b: Picture) = maxDifference(a, b, 8 until SIDE - 8, 0 until SIDE)

  @Test
  fun matchesTheOriginal() {
    val at = Offset(110f, 130f)
    val error = error(render { Checkers(Modifier.glitch({ at }, { 1f })) }, reference(at, 1f))
    assertTrue(error <= 2f, "error $error")
  }

  @Test
  fun blendsWithTheColorBeforeTheRing() {
    val at = Offset(110f, 130f)
    val error = error(render { Checkers(Modifier.glitch({ at }, { 0.25f })) }, reference(at, 0.25f))
    assertTrue(error <= 2f, "error $error")
  }

  @Test
  fun followsStateChanges() {
    val at = mutableStateOf(Offset(40f, 40f))
    val modifier = Modifier.glitch({ at.value }, { 1f })
    val moved = render(between = { at.value = Offset(150f, 120f) }) { Checkers(modifier) }
    val error = error(moved, reference(Offset(150f, 120f), 1f))
    assertTrue(error <= 2f, "error $error")
  }

  @Test
  fun usesTheDsl() = assertTrue("half4 main" !in source)
}
