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

import androidx.compose.runtime.State
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.node.DelegatableNode
import kotlin.concurrent.Volatile

/**
 * Tells whether the app changed any snapshot state since the last [take]. Whatever moves in Compose goes
 * through such a state. [ignored] is the state Cloudy writes itself.
 */
internal class StateChanges(private val ignored: Any) {
  // Apply observers run on the thread that applied the snapshot.
  @Volatile
  private var changed = false

  private val observer = Snapshot.registerApplyObserver { states, _ ->
    if (!changed && states.any { it !== ignored }) changed = true
  }

  fun take(): Boolean {
    // Cleared only when set, or a change that arrives in between would be lost.
    if (!changed) return false
    changed = false
    return true
  }

  fun dispose() = observer.dispose()
}

/**
 * Runs [block] right before the window of this node draws a frame with something new in it, early enough
 * for an invalidation to join that frame. Returns what ends it.
 *
 * Android tells of a frame without causing one. Elsewhere only waiting for a frame tells of it, and that makes the
 * window draw after every change of a state, even one that nothing shows. So it only waits while [mayCauseFrames].
 */
internal expect fun DelegatableNode.beforeEachFrame(
  mayCauseFrames: () -> Boolean = { false },
  block: () -> Unit,
): () -> Unit

/**
 * Whether a popup or a dialog has a surface that keeps its picture while the content below it changes, and
 * nothing tells of that change. True on iOS. Android has [beforeEachFrame], and the others draw a popup on
 * the canvas of its window. Desktop does not when `compose.layers.type` is `WINDOW` or `COMPONENT`, which
 * [com.skydoves.cloudy.Sky.invalidate] names as an exception.
 */
internal expect fun popupsKeepTheirPicture(): Boolean

/**
 * Tells whether a layer draws something else than before, without rendering it. Compose does not tell a
 * layer when one inside it changed.
 */
internal expect class DrawingComparison() {
  /** Whether [layer] draws something else than in the last call. */
  fun hasChanged(layer: GraphicsLayer): Boolean

  /** Whether the last layer draws something that can change without [hasChanged] seeing any of it. */
  val isBlind: Boolean

  /** Whether a [DrawingReplay] shows the last layer as the screen does. */
  val canReplay: Boolean
}

/**
 * Makes the window of this node draw once more. An invalidation of a layer that is already waiting for its
 * redraw does not, and one made while drawing leaves a layer in that state.
 */
internal expect fun DelegatableNode.requestFrame()

/**
 * Waits until an invalidation counts again, in a coroutine that was launched while drawing. Where the dispatcher
 * of a scene runs it at once, that is the start of the next frame, which this then causes.
 */
internal expect suspend fun awaitEndOfDrawing()

/** Whether both have the same size and pixels. Only for skies in a [SkyCircle], which reads them back. */
internal expect fun ImageBitmap.hasPixelsOf(other: ImageBitmap): Boolean

/** Whether what is drawn here is only compared by a [DrawingComparison]. */
internal expect val Canvas.isComparing: Boolean

/** Makes [value] part of what a [DrawingComparison] compares. */
internal expect fun Canvas.compare(value: Any?)

/** Runs [block] without comparing the states it reads. */
internal expect fun Canvas.withoutComparing(block: () -> Unit)

/** The values of these snapshot states. Reading them also subscribes the caller to them. */
internal fun Collection<Any>.stateValues(): List<Any?> = map { state ->
  when (state) {
    is State<*> -> state.value
    is List<*> -> state.toList()
    is Set<*> -> state.toSet()
    is Map<*, *> -> state.toMap()
    else -> null
  }
}
