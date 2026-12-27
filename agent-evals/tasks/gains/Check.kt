package app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

class Check {
  private val plain = render { Checkers() }

  private fun check(picture: Picture, vararg gains: Float) {
    val error = (0 until SIDE step 3).maxOf { y ->
      (1 until SIDE step 3).maxOf { x ->
        val k = gains[x * 3 / SIDE]
        val c = plain[x, y]
        difference(picture[x, y], Color(c.red * k, c.green * k, c.blue * k))
      }
    }
    assertTrue(error <= 3f, "error $error")
  }

  @Test
  fun dimsEachThird() =
    check(render { Checkers(Modifier.gains({ 0.9f }, { 0.5f }, { 0.2f })) }, 0.9f, 0.5f, 0.2f)

  @Test
  fun followsStateChanges() {
    val middle = mutableStateOf(1f)
    val modifier = Modifier.gains({ 0.3f }, { middle.value }, { 0.8f })
    check(render(between = { middle.value = 0.4f }) { Checkers(modifier) }, 0.3f, 0.4f, 0.8f)
  }

  @Test
  fun keepsAlpha() {
    val picture = render { Checkers(Modifier.gains({ 0.9f }, { 0.5f }, { 0.2f }), alpha = 0.5f) }
    val error = (5 until SIDE step 10).maxOf { abs(picture[it, 5].alpha - 0.5f) }
    assertTrue(error <= 0.02f, "error $error")
  }

  @Test
  fun usesTheDsl() = assertTrue(!hasShaderText())
}
