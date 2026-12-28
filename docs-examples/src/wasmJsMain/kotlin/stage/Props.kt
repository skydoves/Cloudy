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

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color

/**
 * The values of an example that the reader can change. Each call names a value, its default and what it
 * can be. The site reads the calls from the source, makes the controls, and shows the current value in
 * the place of the call. So a call must have literal arguments.
 */
class Props {
  private val values = mutableStateMapOf<String, String>()

  internal operator fun set(key: String, value: String) {
    values[key] = value
  }

  internal fun text(key: String): String? = values[key]

  fun number(key: String, default: Float, range: ClosedFloatingPointRange<Float>): Float =
    (values[key]?.toFloatOrNull() ?: default).coerceIn(range)

  fun flag(key: String, default: Boolean): Boolean = values[key]?.toBooleanStrictOrNull() ?: default

  /** An opaque color. [default] and the values from the page look like `0xFF1B1B3A`. */
  fun color(key: String, default: Long): Color =
    Color(values[key]?.removePrefix("0x")?.toLongOrNull(16) ?: default)

  /** A choice between [options], from the code that the reader sees to the value. The first is the default. */
  fun <T> choice(key: String, vararg options: Pair<String, T>): T =
    (options.find { it.first == values[key] } ?: options.first()).second
}
