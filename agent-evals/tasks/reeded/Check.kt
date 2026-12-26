@file:OptIn(ExperimentalMirage::class)

package app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.mirage
import kotlin.test.Test
import kotlin.test.assertTrue

private class ExpectedUniforms : ShaderUniforms() {
  val reed by uniform(1f)
  val bend by uniform(0f)
}

private const val EXPECTED = """
half4 main(float2 xy) {
  float u = 2.0 * fract(xy.x / reed) - 1.0;
  float x = clamp(xy.x + bend * u * u * u, 0.5, mirageResolution.x - 0.5);
  half3 sum = half3(0.0);
  for (int i = 0; i < 5; i++) {
    float y = clamp(xy.y + float(i) * 2.0 - 4.0, 0.5, mirageResolution.y - 0.5);
    sum += content.eval(float2(x, y)).rgb;
  }
  sum /= 5.0;
  if (abs(u) > 0.9) { sum *= 0.7; }
  return half4(sum, 1.0);
}
"""

private val Expected = MirageShader.imageFilter("expectedReeds", ::ExpectedUniforms, agsl = EXPECTED, sksl = EXPECTED)

class Check {
  private fun Modifier.expected(reed: Float, bend: Float) = mirage {
    filter(Expected) {
      reed(reed)
      bend(bend)
    }
  }

  private fun check(actual: Picture, reed: Float, bend: Float) {
    val expected = render { Checkers(Modifier.expected(reed, bend)) }
    val difference = maxDifference(actual, expected, 0 until SIDE, 0 until SIDE)
    assertTrue(difference <= 3f, "difference $difference")
    // Guards the check itself: the effect has to be visible.
    assertTrue(maxDifference(render { Checkers() }, expected, 0 until SIDE, 0 until SIDE) > 30f)
  }

  @Test
  fun matchesTheFormula() = check(render { Checkers(Modifier.reeded({ 33f }, { 9f })) }, 33f, 9f)

  @Test
  fun followsStateChanges() {
    val bend = mutableStateOf(2f)
    val modifier = Modifier.reeded({ 47f }, { bend.value })
    check(render(between = { bend.value = 14f }) { Checkers(modifier) }, 47f, 14f)
  }

  @Test
  fun usesTheDsl() = assertTrue("half4 main" !in source && "half4 kernel" !in source)
}
