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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.node.DelegatableNode
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Compose offers no such signal here. It does tell of changed states, on whatever thread applied them, and the
 * frame that shows the change starts with the frame clock.
 */
internal actual fun DelegatableNode.beforeEachFrame(
  mayCauseFrames: () -> Boolean,
  block: () -> Unit,
): () -> Unit {
  val news = Channel<Unit>(Channel.CONFLATED)
  val observer = Snapshot.registerApplyObserver { _, _ -> news.trySend(Unit) }
  val job = node.coroutineScope.launch {
    for (change in news) if (mayCauseFrames()) withFrameNanos { block() }
  }
  return {
    observer.dispose()
    job.cancel()
  }
}

/** An invalidation always schedules a frame here. */
internal actual fun DelegatableNode.requestFrame() = Unit

internal actual fun ImageBitmap.hasPixelsOf(other: ImageBitmap): Boolean =
  width == other.width && height == other.height &&
    asSkiaBitmap().readPixels().contentEquals(other.asSkiaBitmap().readPixels())

internal actual suspend fun awaitEndOfDrawing() = withFrameNanos { }

/** Unused, see [beforeEachFrame]. */
internal actual class DrawingComparison {
  actual fun hasChanged(layer: GraphicsLayer): Boolean = false

  actual val isBlind: Boolean get() = false

  actual val canReplay: Boolean get() = false
}

internal actual val Canvas.isComparing: Boolean get() = false

internal actual fun Canvas.compare(value: Any?) = Unit

internal actual fun Canvas.withoutComparing(block: () -> Unit) = block()
