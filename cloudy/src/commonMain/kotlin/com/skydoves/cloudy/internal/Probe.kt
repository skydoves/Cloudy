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
package com.skydoves.cloudy.internal

/** Temporary, for a measurement in CI. */
internal object Probe {
  var hide = true
  var isHardware: (androidx.compose.ui.graphics.Canvas) -> Boolean = { false }

  /** Stands in for the capture of a layer, and runs after the overlays got their alpha back. */
  var capture: ((androidx.compose.ui.graphics.layer.GraphicsLayer) -> androidx.compose.ui.graphics.ImageBitmap)? = null
  var afterwards: ((Collection<androidx.compose.ui.graphics.layer.GraphicsLayer>) -> Unit)? = null
  var on = false
  var captures = 0

  fun <T> counted(source: T): T = source.also { captures++ }
  private val lines = ArrayDeque<String>()

  fun log(line: () -> String) {
    if (!on) return
    if (lines.size > 160) lines.removeFirst()
    lines.addLast(line())
  }

  fun take(): List<String> = lines.toList().also { lines.clear() }
}
