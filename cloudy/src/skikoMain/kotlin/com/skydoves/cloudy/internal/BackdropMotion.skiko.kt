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

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.node.DelegatableNode

/** Compose offers no such signal here. Only an overlay below another layer needs it, see [SkySnapshotCache]. */
internal actual fun DelegatableNode.beforeEachFrame(block: () -> Unit): () -> Unit = {}

/** An invalidation always schedules a frame here. */
internal actual fun DelegatableNode.requestFrame() = Unit

/** Unused, see [beforeEachFrame]. */
internal actual class DrawingComparison actual constructor(ofPictures: Boolean) {
  actual fun hasChanged(layer: GraphicsLayer): Boolean = false

  actual val isBlind: Boolean get() = false

  actual val canReplay: Boolean get() = false
}

internal actual val Canvas.isComparing: Boolean get() = false

internal actual val Canvas.comparesPictures: Boolean get() = false

internal actual fun Canvas.compare(value: Any?) = Unit

internal actual fun Canvas.withoutComparing(block: () -> Unit) = block()

internal actual inline fun <T> synchronizedOn(lock: Any, block: () -> T): T = block()
