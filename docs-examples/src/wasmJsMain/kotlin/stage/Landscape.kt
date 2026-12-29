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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import kotlinx.browser.document
import kotlinx.browser.window
import landscape.TimedScene
import landscapes.FarThunderstorm
import landscapes.FogAtDawn
import landscapes.NightBusWindow
import landscapes.NoonAtTheShore
import landscapes.SnowUnderALamp
import landscapes.WheatAtSunset
import org.w3c.dom.events.Event
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun Landscape(props: Props) {
  val moving = LocalMoving.current && props.flag("expanded", false)
  val time = remember { LandscapeTime() }
  var elapsed by remember { mutableDoubleStateOf(0.0) }
  LaunchedEffect(moving) {
    if (!moving) return@LaunchedEffect
    withFrameNanos { time.resume(nowNanos(), isHidden()) }
    val visibility: (Event) -> Unit = { time.visibilityChanged(nowNanos(), isHidden()) }
    document.addEventListener("visibilitychange", visibility)
    try {
      while (true) withFrameNanos { elapsed = time.advance(nowNanos()) }
    } finally {
      document.removeEventListener("visibilitychange", visibility)
    }
  }
  val scene = remember {
    object : TimedScene {
      override val preciseSeconds get() = elapsed
      override val seconds get() = elapsed.toFloat()
      override val finger get() = Offset(
        0.58f + 0.10f * sin(elapsed * 0.35).toFloat(),
        0.42f - 0.10f * cos(elapsed * 0.27).toFloat(),
      )
    }
  }
  when (props.text("landscape")) {
    "FarThunderstorm" -> FarThunderstorm(scene)
    "FogAtDawn" -> FogAtDawn(scene)
    "NightBusWindow" -> NightBusWindow(scene)
    "NoonAtTheShore" -> NoonAtTheShore(scene)
    "SnowUnderALamp" -> SnowUnderALamp(scene)
    "WheatAtSunset" -> WheatAtSunset(scene)
  }
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun isHidden(): Boolean = js("document.hidden")

private fun nowNanos(): Long = (window.performance.now() * 1_000_000).toLong()
