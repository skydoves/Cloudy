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

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.node.DelegatableNode
import kotlin.concurrent.Volatile

/**
 * Tells whether the app changed any snapshot state since the last [take]. Whatever moves in Compose goes
 * through such a state, also where the layer it moves hides it from the recorder. [ignored] is the state
 * Cloudy writes itself, which would otherwise answer each refresh with another one.
 */
internal class StateChanges(private val ignored: Any) {
  // Apply observers run on the thread that applied the snapshot.
  @Volatile
  private var changed = false

  private val observer = Snapshot.registerApplyObserver { states, _ ->
    if (!changed && states.any { it !== ignored }) changed = true
  }

  fun take(): Boolean = changed.also { changed = false }

  fun dispose() = observer.dispose()
}

/**
 * Runs [block] right before the window of this node draws a frame with something new in it, early enough
 * for an invalidation to join that frame. Never causes a frame. Returns what ends it.
 */
internal expect fun DelegatableNode.beforeEachFrame(block: () -> Unit): () -> Unit

/**
 * Whether a refresh of the captures is followed by one more frame. A refresh before every frame would
 * then keep a still screen drawing for as long as any state changes, so only a comparison of the pixels
 * may cause one.
 */
internal expect val refreshCausesFrame: Boolean

/** This image, or a copy of it when its pixels are out of reach for [samePixels]. `null` when copying fails. */
internal expect fun ImageBitmap.readable(): ImageBitmap?

/** Compares two [readable] images. An image that could not be read equals nothing. */
internal expect fun samePixels(a: ImageBitmap?, b: ImageBitmap?): Boolean
