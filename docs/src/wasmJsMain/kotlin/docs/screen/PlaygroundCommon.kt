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
package docs.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

@Composable
internal fun GradientBackground() {
  Canvas(modifier = Modifier.fillMaxSize()) {
    // Create a colorful gradient background
    drawRect(
      brush = Brush.linearGradient(
        colors = listOf(
          Color(0xFF6200EE),
          Color(0xFF03DAC6),
          Color(0xFFBB86FC),
          Color(0xFF018786),
        ),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
      ),
    )

    // Add some circles for visual interest
    drawCircle(
      color = Color.White.copy(alpha = 0.3f),
      radius = size.minDimension * 0.3f,
      center = Offset(size.width * 0.2f, size.height * 0.3f),
    )
    drawCircle(
      color = Color.White.copy(alpha = 0.2f),
      radius = size.minDimension * 0.4f,
      center = Offset(size.width * 0.8f, size.height * 0.7f),
    )
    drawCircle(
      color = Color(0xFFBB86FC).copy(alpha = 0.4f),
      radius = size.minDimension * 0.25f,
      center = Offset(size.width * 0.6f, size.height * 0.2f),
    )
  }
}

internal fun Float.format(decimals: Int = 2): String {
  val multiplier = when (decimals) {
    1 -> 10
    2 -> 100
    3 -> 1000
    else -> 100
  }
  val rounded = (this * multiplier).roundToInt() / multiplier.toFloat()
  return rounded.toString()
}
