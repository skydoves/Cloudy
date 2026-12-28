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

import kotlin.time.TimeSource

/** Temporary, for a measurement in CI. */
internal object CaptureProbe {
  /** 0: as before, 1: the fix, 2: a replay whatever the window holds. */
  var mode = 1
  var captures = 0
  var replayed = 0
  var asBefore = 0

  fun chose(replay: Boolean): Boolean = replay.also { if (it) replayed++ else asBefore++ }

  var nanos = 0L

  inline fun <T> timed(block: () -> T): T {
    val start = TimeSource.Monotonic.markNow()
    return block().also {
      captures++
      nanos += start.elapsedNow().inWholeNanoseconds
    }
  }
}
