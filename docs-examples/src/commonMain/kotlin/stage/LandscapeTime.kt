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

internal class LandscapeTime {
  private var elapsedNanos = 0L
  private var lastSample = 0L
  private var hidden = false

  fun resume(now: Long, hidden: Boolean = false) {
    lastSample = now
    this.hidden = hidden
  }

  fun visibilityChanged(now: Long, hidden: Boolean) {
    advance(now)
    this.hidden = hidden
  }

  fun advance(now: Long): Double {
    if (!hidden) elapsedNanos += now - lastSample
    lastSample = now
    return elapsedNanos / 1_000_000_000.0
  }
}

internal fun phase(seconds: Double, rate: Double, period: Double = 289.0): Float =
  ((seconds * rate) % period).toFloat()

internal fun grainOffset(seconds: Double, rate: Int): Float =
  (kotlin.math.floor(seconds * rate) % 289 * 7).toFloat()
