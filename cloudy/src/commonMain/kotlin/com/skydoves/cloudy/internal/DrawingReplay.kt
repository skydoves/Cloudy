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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.node.DelegatableNode

/**
 * A capture that runs the drawing of a sky again, on a canvas of its own, and leaves the overlays of that
 * sky out there. The layers on the screen stay as they are.
 *
 * The run reaches layers that the recording of the sky did not: those below another layer. One that waits
 * for a redraw is then recorded for the screen, before the capture is done, and no longer waits. So every
 * overlay recorded that way is marked for a redraw again, see [recorded]. All of this happens on the main
 * thread.
 */
internal object DrawingReplay {

  private var canvas: Canvas? = null
  private var owner: SkySnapshotCache? = null
  private var redraws: MutableList<() -> Unit>? = null

  /** Whether a replay runs, on whatever canvas. */
  val isRunning: Boolean get() = owner != null

  /** Whether what is drawn into [canvas] is only drawn for the capture. */
  fun isOn(canvas: Canvas): Boolean = this.canvas === canvas

  /** Whether the replay leaves out the overlays of [cache]. */
  fun leavesOut(cache: SkySnapshotCache): Boolean = owner === cache

  /** Reports that an overlay was recorded for the screen in the meantime. [redraw] invalidates it. */
  fun recorded(redraw: () -> Unit) {
    val redraws = redraws ?: return
    if (redraws.none { it === redraw }) redraws += redraw
  }

  /** Rasterizes [layer] without the overlays of [cache]. */
  fun rasterize(layer: GraphicsLayer, cache: SkySnapshotCache): ImageBitmap {
    // A sky inside another one can capture while that one does.
    val outerCanvas = canvas
    val outerOwner = owner
    val outerRedraws = redraws
    val recorded = mutableListOf<() -> Unit>()
    canvas = null
    owner = cache
    redraws = recorded
    try {
      return layer.replayToImageBitmap { canvas = it }
    } finally {
      canvas = outerCanvas
      owner = outerOwner
      redraws = outerRedraws
      for (redraw in recorded) {
        redraw()
        recorded(redraw)
      }
    }
  }
}

/**
 * Whether a capture of the window of this node uses a [DrawingReplay]. On Android 10 and 11 the render thread
 * can draw a frame of its own with the values that a capture sees, so an overlay hidden for the capture
 * is missing on the screen for a moment.
 *
 * False when the window holds an Android View, or something that may be one. The canvas of a replay is not
 * hardware accelerated, and a `TextureView` draws nothing there. The answer can change with every frame.
 */
internal expect fun DelegatableNode.capturesReplayDrawings(): Boolean

/**
 * Rasterizes this layer by running its drawing again, and that of every layer in it. [onCanvas] gets the
 * canvas before that. Only where [capturesReplayDrawings].
 */
internal expect fun GraphicsLayer.replayToImageBitmap(onCanvas: (Canvas) -> Unit): ImageBitmap
