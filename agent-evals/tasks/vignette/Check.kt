package app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertTrue

class Check {
  private val plain = render { Checkers() }

  private fun error(picture: Picture, strength: Float): Float =
    (0 until SIDE step 3).maxOf { y ->
      (0 until SIDE step 3).maxOf { x ->
        val d = hypot((x + 0.5f) / SIDE - 0.5f, (y + 0.5f) / SIDE - 0.5f)
        val t = ((d - 0.3f) / 0.45f).coerceIn(0f, 1f)
        val k = 1f - strength * t * t * (3f - 2f * t)
        val c = plain[x, y]
        difference(picture[x, y], Color(c.red * k, c.green * k, c.blue * k))
      }
    }

  @Test
  fun matchesTheFormula() {
    val error = error(render { Checkers(Modifier.vignette { 0.8f }) }, 0.8f)
    assertTrue(error <= 3f, "error $error")
  }

  @Test
  fun followsStateChanges() {
    val strength = mutableStateOf(0.1f)
    val modifier = Modifier.vignette { strength.value }
    val error = error(render(between = { strength.value = 0.9f }) { Checkers(modifier) }, 0.9f)
    assertTrue(error <= 3f, "error $error")
  }

  @Test
  fun keepsAlpha() {
    val picture = render { Checkers(Modifier.vignette { 0.8f }, alpha = 0.5f) }
    val error = (5 until SIDE step 10).maxOf { abs(picture[it, 5].alpha - 0.5f) }
    assertTrue(error <= 0.02f, "error $error")
  }

  @Test
  fun usesTheDsl() = assertTrue(!hasShaderText())
}
