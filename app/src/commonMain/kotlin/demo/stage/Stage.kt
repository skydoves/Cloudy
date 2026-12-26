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
package demo.stage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * The shared clock and camera of the show. [seconds] and [tilt] change every frame, so read them
 * only while drawing.
 */
@Stable
class Stage {
  var seconds by mutableFloatStateOf(0f)
    private set

  /** Camera offset, about -1..1 per axis. Eases toward the pointer and sways while idle. */
  var tilt by mutableStateOf(Offset.Zero)
    private set

  internal var aim = Offset.Zero

  internal fun advance(delta: Float) {
    seconds += delta
    val sway = Offset(sin(seconds * 0.45f) * 0.32f, sin(seconds * 0.31f + 1f) * 0.18f)
    val ease = 1f - exp(-delta * 3.2f)
    tilt += (aim + sway - tilt) * ease
  }
}

@Composable
fun rememberStage(): Stage {
  val stage = remember { Stage() }
  FrameLoop(stage::advance)
  return stage
}

/** Calls [onFrame] once per frame with the elapsed seconds, capped so a stall cannot jump the show. */
@Composable
fun FrameLoop(onFrame: (Float) -> Unit) {
  LaunchedEffect(onFrame) {
    var previous = withFrameNanos { it }
    while (true) {
      withFrameNanos { now ->
        val delta = ((now - previous) / 1e9f).coerceIn(0f, MAX_FRAME_SECONDS)
        previous = now
        onFrame(delta)
      }
    }
  }
}

/** Waits on the frame clock, so a scripted run plays the same on a slow machine. */
suspend fun pause(seconds: Float) {
  val start = withFrameNanos { it }
  while (withFrameNanos { it } - start < seconds * 1e9f) Unit
}

/** The dice of the show. Tests replace them with seeded ones. */
internal var chance: Random = Random.Default

/** Aims the camera at the pointer without consuming any event. */
fun Modifier.aimsCamera(stage: Stage): Modifier = pointerInput(stage) {
  awaitPointerEventScope {
    while (true) {
      val position = awaitPointerEvent(PointerEventPass.Initial).changes.first().position
      stage.aim = Offset(
        x = (position.x / size.width.coerceAtLeast(1) - 0.5f) * 1.7f,
        y = (position.y / size.height.coerceAtLeast(1) - 0.5f) * 1.7f,
      )
    }
  }
}

private const val MAX_FRAME_SECONDS = 0.05f
