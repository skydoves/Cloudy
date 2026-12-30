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
package demo.component

import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.mirage
import demo.shader.Loupe

/** A brass loupe to drag around the whole screen. It magnifies whatever [sky] shows under it. */
@Composable
fun LoupeGlass(sky: Sky, modifier: Modifier = Modifier) {
  // A share of the free space, not a distance, or the loupe would be off the screen once the phone turns.
  var place by remember { mutableStateOf(Offset(0.9f, 0.75f)) }
  BoxWithConstraints(modifier.fillMaxSize()) {
    val loupe = with(LocalDensity.current) { Diameter.roundToPx() }
    val freeWidth = (constraints.maxWidth - loupe).coerceAtLeast(1).toFloat()
    val freeHeight = (constraints.maxHeight - loupe).coerceAtLeast(1).toFloat()
    Box(
      Modifier
        .offset { Offset(place.x * freeWidth, place.y * freeHeight).round() }
        .size(Diameter)
        .clip(CircleShape)
        .pointerInput(freeWidth, freeHeight) {
          detectDragGestures { change, amount ->
            change.consume()
            place = Offset(
              (place.x + amount.x / freeWidth).coerceIn(0f, 1f),
              (place.y + amount.y / freeHeight).coerceIn(0f, 1f),
            )
          }
        }
        .mirage(sky = sky) { filter(Loupe) }
        .border(5.dp, Brass, CircleShape),
    )
  }
}

private val Diameter = 124.dp

private val Brass = Brush.linearGradient(
  listOf(Color(0xFFFFE3A1), Color(0xFF8A5A1E), Color(0xFFF2C46D), Color(0xFF6B4316)),
)
