/*
 * Designed and developed by 2022 skydoves (Jaewoong Eum)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package stage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

private val Orange = Color(0xFFFF5A1F)
private val Paper = Color(0xFFF3EFE4)
private val Blue = Color(0xFF2B3BFF)
private val Lime = Color(0xFFC8F03C)
private val Night = Color(0xFF1A0A3C)
private val Pink = Color(0xFFE0218A)

/** A wall of record covers that slowly scrolls, for examples that need something to look at. */
@Composable
fun Covers(modifier: Modifier = Modifier) {
  val moving = LocalMoving.current
  var scroll by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(moving) {
    if (!moving) return@LaunchedEffect
    var previous = withFrameNanos { it }
    while (true) {
      withFrameNanos { now ->
        scroll += ((now - previous) / 1e9f).coerceAtMost(0.05f) * SPEED
        previous = now
      }
    }
  }
  Canvas(modifier.fillMaxSize().clipToBounds()) {
    drawRect(Night)
    val columns = ceil(size.width / 190.dp.toPx()).toInt().coerceAtLeast(2)
    val side = size.width / columns
    val offset = scroll.dp.toPx()
    val first = (offset / side).toInt()
    for (row in first..first + ceil(size.height / side).toInt()) {
      for (column in 0 until columns) {
        translate(column * side, row * side - offset) { cover(row * 3 + column * 5, side) }
      }
    }
  }
}

private const val SPEED = 14f

private fun DrawScope.cover(index: Int, side: Float) = clipRect(0f, 0f, side + 1f, side + 1f) {
  // One pixel more, so that no gap shows between two covers.
  val whole = Size(side + 1f, side + 1f)
  when (index.mod(7)) {
    0 -> {
      drawRect(Orange, size = whole)
      drawCircle(Night, side * 0.36f, Offset(side / 2f, side / 2f))
      drawCircle(Paper, side * 0.10f, Offset(side / 2f, side / 2f))
    }

    1 -> {
      drawRect(Paper, size = whole)
      for (i in 0..5) drawRect(Pink, Offset(0f, side * i / 6f), Size(side, side / 12f))
    }

    2 -> {
      drawRect(Blue, size = whole)
      drawCircle(Lime, side * 0.7f, Offset(side, side))
      drawCircle(Blue, side * 0.4f, Offset(side, side))
    }

    3 -> {
      drawRect(Lime, size = whole)
      for (x in 0..3) {
        for (y in 0..3) {
          drawCircle(Night, side * 0.075f, Offset(side * (x + 0.5f) / 4f, side * (y + 0.5f) / 4f))
        }
      }
    }

    4 -> {
      drawRect(Pink, size = whole)
      drawArc(Paper, 180f, 180f, true, Offset(side * 0.1f, side * 0.3f), whole * 0.8f)
    }

    5 -> {
      drawRect(Night, size = whole)
      for (i in 0..4) {
        val height = side * listOf(0.3f, 0.7f, 0.5f, 0.85f, 0.4f)[i]
        val left = side * (0.12f + i * 0.16f)
        drawRect(Orange, Offset(left, side - height), Size(side * 0.1f, height))
      }
    }

    else -> {
      drawRect(Paper, size = whole)
      drawRect(Blue, size = Size(side / 2f, side / 2f))
      drawCircle(Orange, side / 4f, Offset(side * 0.75f, side * 0.75f))
    }
  }
}
