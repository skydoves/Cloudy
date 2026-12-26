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

import com.skydoves.cloudy.Sky

/**
 * The newest sky content one overlay has drawn, across the capture scales it samples.
 *
 * Each scale has its own capture, and below API 28 a new one lands frames after it was asked for. An
 * overlay that returns to a scale would first get what that scale captured long ago.
 */
internal class ShownContent {
  private var sky: Sky? = null
  private var version = Long.MIN_VALUE

  /** Whether [snapshot] of [sky] is at least as new as everything accepted before it. */
  fun accept(sky: Sky, snapshot: SkySnapshotCache.Snapshot): Boolean {
    if (this.sky !== sky) {
      this.sky = sky
      version = Long.MIN_VALUE
    }
    if (snapshot.version < version) return false
    version = snapshot.version
    return true
  }
}
