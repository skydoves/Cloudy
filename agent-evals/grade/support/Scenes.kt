package app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

private val palette = listOf(
  Color(0xFFE94F37), Color(0xFFF6F7EB), Color(0xFF393E41), Color(0xFF3F88C5), Color(0xFF44BBA4),
)

/** A checkerboard in which every neighbor has another color. It is opaque unless [alpha] is below 1. */
@Composable
fun Checkers(modifier: Modifier = Modifier, alpha: Float = 1f) = Canvas(modifier.fillMaxSize()) {
  val cell = 10
  for (y in 0 until SIDE / cell) {
    for (x in 0 until SIDE / cell) {
      drawRect(
        palette[(x + 2 * y) % palette.size],
        Offset((x * cell).toFloat(), (y * cell).toFloat()),
        Size(cell.toFloat(), cell.toFloat()),
        alpha,
      )
    }
  }
}
