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

import android.os.Debug

/** Prototype: switches for what a blurred content costs, and what each part of it takes on the main thread. */
internal object BlurCost {
  /** Captures where the comparison found a change, without a redraw and a second comparison. */
  var onePass = false

  /** Copies the pixels out of the GPU on the thread that blurs them. */
  var copiesAside = false

  /** Leaves time between two comparisons, in proportion to what one takes. */
  var paces = false

  /** Does not wait when a state that the drawing of the content read has changed. */
  var hurriesForReads = false

  /** Leaves time between two captures, in proportion to how long one holds the main thread. */
  var spreads = false

  /** The longest pause between two comparisons, and how many times as long as a capture the pause after it is. */
  var longestPause = 250
  var perCapture = 3

  /** The shortest time from one capture to the next, in milliseconds. */
  var shortestGap = 0

  /** Only to measure: runs the drawing for a comparison without adding up what it draws. */
  var isMute = false

  /** Looks only when the content draws, so a change of a layer inside is missed. */
  var staysOutside = false

  /** How many blurred contents watch for changes. */
  var watching = 0

  /** Captures in half the size. */
  var smaller = false

  fun set(variant: String) {
    val parts = variant.split('+').toSet()
    val all = "all" in parts
    onePass = all || "onepass" in parts
    copiesAside = all || "copy" in parts
    paces = all || "pace" in parts
    hurriesForReads = all || "reads" in parts
    spreads = all || "spread" in parts
    smaller = "small" in parts
    longestPause = if ("pause500" in parts) 500 else 250
    perCapture = if ("spread1" in parts) 1 else 3
    shortestGap = if ("gap500" in parts) 500 else 0
    isMute = "mute" in parts
    staysOutside = "nowatch" in parts
  }

  class Part {
    var cpu = 0L
    var wall = 0L
    var count = 0
  }

  val parts = linkedMapOf<String, Part>()

  inline fun <T> part(name: String, block: () -> T): T {
    val cpu = Debug.threadCpuTimeNanos()
    val wall = System.nanoTime()
    try {
      return block()
    } finally {
      parts.getOrPut(name) { Part() }.let {
        it.cpu += Debug.threadCpuTimeNanos() - cpu
        it.wall += System.nanoTime() - wall
        it.count++
      }
    }
  }
}
