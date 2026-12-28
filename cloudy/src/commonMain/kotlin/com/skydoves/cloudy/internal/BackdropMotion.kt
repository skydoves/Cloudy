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

import androidx.compose.runtime.SnapshotMutationPolicy
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotMutableState
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.node.DelegatableNode
import kotlin.concurrent.Volatile

/** Marks the [Sky.contentVersion][com.skydoves.cloudy.Sky.contentVersion] of every sky for [StateChanges]. */
internal object ContentVersionPolicy : SnapshotMutationPolicy<Long> {
  override fun equivalent(a: Long, b: Long): Boolean = a == b
}

/**
 * Tells whether any snapshot state changed since the last [take]. Whatever moves in Compose goes through
 * such a state. [ignored] is the one that the caller writes itself. [initially] is what the first [take]
 * returns if nothing changes until then.
 */
internal class StateChanges(private val ignored: Any, initially: Boolean = false) {
  // Apply observers run on the thread that applied the snapshot.
  @Volatile
  private var byApp = initially

  @Volatile
  private var byOtherSkies = false

  /**
   * Whether the last [take] found nothing but refreshes of other skies. A glass on one of them can show
   * something else now, but nothing started to move.
   */
  var onlyOtherSkies = false
    private set

  private val observer = Snapshot.registerApplyObserver { states, _ ->
    for (state in states) {
      if (state === ignored) continue
      if ((state as? SnapshotMutableState<*>)?.policy === ContentVersionPolicy) {
        byOtherSkies = true
      } else {
        byApp = true
      }
    }
  }

  fun take(): Boolean {
    // Cleared only when set, or a change that arrives in between would be lost.
    val app = byApp
    if (app) byApp = false
    val others = byOtherSkies
    if (others) byOtherSkies = false
    onlyOtherSkies = others && !app
    return app || others
  }

  fun dispose() = observer.dispose()
}

/**
 * Runs [block] right before the window of this node draws a frame with something new in it, early enough
 * for an invalidation to join that frame. Never causes a frame. Returns what ends it.
 */
internal expect fun DelegatableNode.beforeEachFrame(block: () -> Unit): () -> Unit

/**
 * Called before a frame is drawn. Runs [block] on the main thread right after it, before anything else that
 * waits there and could change what the frame has drawn.
 */
internal expect fun afterThisFrame(block: () -> Unit)

/**
 * Tells whether a layer draws something else than before, without rendering it. Compose does not tell a
 * layer when one inside it changed.
 */
internal expect class DrawingComparison() {
  /** Whether [layer] draws something else than in the last call. */
  fun hasChanged(layer: GraphicsLayer): Boolean

  /** Whether the last layer draws something that can change without [hasChanged] seeing any of it. */
  val isBlind: Boolean
}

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
