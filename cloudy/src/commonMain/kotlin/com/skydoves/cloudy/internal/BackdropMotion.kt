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
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.node.DelegatableNode
import kotlin.concurrent.Volatile

/**
 * Tells whether the app changed any snapshot state since the last [take]. Whatever moves in Compose goes
 * through such a state. [ignored] is the state Cloudy writes itself.
 */
internal class StateChanges(private val ignored: Any, private val keepsStates: Boolean = false) {
  private val kept = mutableSetOf<Any>()

  /** The states that changed since the last call, or null if there were too many to keep. */
  fun takeStates(): Set<Any>? = synchronizedOn(this) {
    val taken = kept.toSet()
    kept.clear()
    if (taken.size < MAX_KEPT) taken else null
  }

  private companion object {
    const val MAX_KEPT = 64
  }

  // Apply observers run on the thread that applied the snapshot.
  @Volatile
  private var changed = false

  private val observer = Snapshot.registerApplyObserver { states, _ ->
    if (keepsStates) synchronizedOn(this) { if (kept.size < MAX_KEPT) kept.addAll(states) }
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
 * for an invalidation to join that frame. Never causes a frame. Returns what ends it.
 */
internal expect fun DelegatableNode.beforeEachFrame(block: () -> Unit): () -> Unit

/**
 * Whether a popup or a dialog has a surface that keeps its picture while the content below it changes, and
 * nothing tells of that change. True on iOS. Android has [beforeEachFrame], and the others draw a popup on
 * the canvas of its window. Desktop does not when `compose.layers.type` is `WINDOW` or `COMPONENT`, which
 * [com.skydoves.cloudy.Sky.invalidate] names as an exception.
 */
internal expect fun popupsKeepTheirPicture(): Boolean

/**
 * Tells whether a layer draws something else than before, without rendering it. Compose does not tell a
 * layer when one inside it changed. With [ofPictures], a glass counts with the picture that it shows.
 */
internal expect class DrawingComparison(ofPictures: Boolean = false) {
  /** Whether [layer] draws something else than in the last call. */
  fun hasChanged(layer: GraphicsLayer): Boolean

  /** Whether the last layer draws something that can change without [hasChanged] seeing any of it. */
  val isBlind: Boolean

  /** Whether a [DrawingReplay] shows the last layer as the screen does. */
  val canReplay: Boolean
}

/** Temporary: switches for the rules of the prototype. */
internal object Rules {
  var skipsUnplaced = true
}

/**
 * Makes the window of this node draw once more. An invalidation of a layer that is already waiting for its
 * redraw does not, and one made while drawing leaves a layer in that state.
 */
internal expect fun DelegatableNode.requestFrame()

/** Whether what is drawn here is only compared by a [DrawingComparison]. */
internal expect val Canvas.isComparing: Boolean

/** Whether a glass drawn here counts with the picture that it shows. */
internal expect val Canvas.comparesPictures: Boolean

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

/** Prototype. */
internal expect inline fun <T> synchronizedOn(lock: Any, block: () -> T): T
