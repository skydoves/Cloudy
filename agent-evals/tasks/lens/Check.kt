package app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.liquidGlass
import kotlin.test.Test
import kotlin.test.assertTrue

class Check {
  @Composable
  private fun Expected(lens: Offset) = Box(
    Modifier.liquidGlass(
      lens, DpSize(160.dp, 100.dp), 40.dp, refractionHeight = 0.4f, refractionAmount = 0.3f, dispersion = 0.2f,
      rimWidth = 6.dp,
    ),
  ) { Checkers() }

  @Test
  fun drawsTheRequestedLens() {
    val lens = Offset(120f, 80f)
    val difference = maxDifference(
      render { PhotoScreen(lens, photo = { Checkers() }, caption = {}) },
      render { Expected(lens) },
      0 until SIDE,
      0 until 178,
    )
    assertTrue(difference <= 2f, "difference $difference")
  }

  @Composable
  private fun Caption() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
    Box(Modifier.fillMaxWidth().height(60.dp)) { Checkers() }
  }

  @Test
  fun keepsTheCaptionSharp() {
    val difference = maxDifference(
      render { PhotoScreen(Offset(120f, 190f), photo = { Checkers() }, caption = { Checkers() }) },
      render { Caption() },
      0 until SIDE,
      182 until SIDE,
    )
    assertTrue(difference <= 2f, "difference $difference")
  }

  @Test
  fun hasNoDeprecatedCalls() = assertTrue(deprecations.isEmpty(), deprecations)
}
