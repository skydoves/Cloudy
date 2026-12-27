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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The rasterized captures of one sky, shared by every backdrop overlay that samples it.
 *
 * ## Why pixels, not `drawLayer(sky.backgroundLayer)`
 * An overlay is a DESCENDANT of the sky recorder, so the sky layer's display list reaches the overlay's
 * own layers. An overlay that draws the live sky layer closes a cyclic `RenderNode` graph. On-screen
 * HWUI walks it damage-scoped and survives, but `captureToImage` / PixelCopy forces a full-tree
 * `prepareTreeImpl`, which has no cycle guard and overflows the RenderThread stack
 * (https://github.com/skydoves/Cloudy/issues/112). A bitmap has no back-edge.
 *
 * ## Why shared
 * Each `toImageBitmap()` on Android builds a throwaway HardwareRenderer plus ImageReader and blocks on
 * one RenderThread frame. That fixed cost dominates once the capture is downscaled, so capturing per
 * overlay made the frame cost grow with the overlay count. One capture per (scale, content version)
 * serves them all.
 *
 * ## Synchronous when the platform allows it
 * Android API 28+ rasterizes a `Picture` and never suspends, so the capture lands in the draw that asked
 * for it and the blur does not trail a fast scroll. Below that the capture suspends: [obtain] keeps
 * returning the previous capture and [invalidateOverlays] runs when the new one lands.
 */
internal class SkySnapshotCache(
  private val invalidateOverlays: () -> Unit,
  private val requestRefresh: () -> Unit,
) {

  /** A capture of the whole sky. [skySize] is the full-resolution size [bitmap] stands for. */
  internal class Snapshot(val bitmap: ImageBitmap, val skySize: IntSize, val version: Long)

  private class Slot {
    var snapshot: Snapshot? = null
    var scaledLayer: GraphicsLayer? = null
    var liveLayer: GraphicsLayer? = null
    var liveVersion: Long = -1L
    var liveSource: GraphicsLayer? = null
    var liveSkySize: IntSize = IntSize.Zero
    var job: Job? = null
    var jobVersion = -1L

    /** Whether the sky changed while [job] was running, so that its capture is outdated already. */
    var outrun = false

    /** Whether an overlay asked for this scale since [captureRequested] last captured it. */
    var requested = false
  }

  private val slots = mutableMapOf<Int, Slot>()
  private var scope: CoroutineScope? = null
  private var graphicsContext: GraphicsContext? = null

  private val layeredOverlays = mutableSetOf<GraphicsLayer>()

  val hasLayeredOverlays: Boolean get() = layeredOverlays.isNotEmpty()

  /**
   * `true` while [withoutLayeredOverlays] runs. API 28 rasterizes a layer by running its draw block
   * again, where alpha hides nothing: the overlay itself has to skip that run.
   */
  var isRasterizing: Boolean = false
    private set

  /** Keeps [overlay], everything one overlay draws, out of this sky's captures. */
  fun addLayeredOverlay(overlay: GraphicsLayer) {
    layeredOverlays += overlay
  }

  fun removeLayeredOverlay(overlay: GraphicsLayer) {
    layeredOverlays -= overlay
  }

  /**
   * Runs [capture] with the layered overlays invisible, or each blur would sample its own last frame.
   * Alpha is a render node property, so it takes effect without re-recording the layers in between.
   */
  inline fun <T> withoutLayeredOverlays(capture: () -> T): T {
    for (overlay in layeredOverlays) overlay.alpha = 0f
    isRasterizing = true
    try {
      return capture()
    } finally {
      isRasterizing = false
      for (overlay in layeredOverlays) overlay.alpha = 1f
    }
  }

  /** An overlay of the sky, as far as captures go. */
  interface Overlay {
    /** The scale it asks for in its next draw, or `null` when it cannot tell or needs no capture. */
    val nextScale: Int?

    /** Whether it shows captures, which do not follow the sky on their own. */
    val samplesCaptures: Boolean
  }

  private val overlays = mutableListOf<Overlay>()

  /** Registers [overlay], see [captureRequested]. */
  fun addOverlay(overlay: Overlay) {
    if (overlays.none { it === overlay }) overlays += overlay
  }

  fun removeOverlay(overlay: Overlay) {
    overlays.removeAll { it === overlay }
  }

  /** Whether any overlay shows captures. */
  val samplesCaptures: Boolean
    get() = hasLayeredOverlays || overlays.any { it.samplesCaptures }

  /** The last capture failure, cleared by the next success. */
  var error: Exception? = null
    private set

  /** Whether an overlay sampled the live sky since [attach]. */
  internal val sampledLive: Boolean get() = slots.values.any { it.liveSource != null }

  /** Binds the cache to the sky recorder, which outlives every capture of its layer. */
  fun attach(scope: CoroutineScope, graphicsContext: GraphicsContext) {
    if (this.scope === scope) return
    clear()
    this.scope = scope
    this.graphicsContext = graphicsContext
  }

  fun detach(scope: CoroutineScope) {
    if (this.scope !== scope) return
    clear()
    this.scope = null
    graphicsContext = null
  }

  /**
   * Returns the capture of [layer] at 1/[scale] for [version], capturing it if needed. May return an
   * older capture while a suspending one is in flight, or `null` when none has landed yet.
   *
   * With a layered overlay around, it only asks the recorder to capture: the overlay draws while the
   * layer above it is being recorded, and API 28 would run that same recording again to rasterize it.
   */
  fun DrawScope.obtain(layer: GraphicsLayer, version: Long, scale: Int): Snapshot? {
    val slot = slots.getOrPut(scale) { Slot() }
    if (!hasLayeredOverlays) return capture(slot, layer, version, scale)
    slot.requested = true
    // A failing capture must not keep the frames coming.
    if (slot.snapshot?.version != version && slot.job?.isActive != true && error == null) {
      requestRefresh()
    }
    return slot.snapshot
  }

  /**
   * Called by the recorder once its layer is complete, and before it draws its content on screen.
   *
   * The order matters on Android. Rasterizing drops the display lists of layers that no window has shown
   * yet, so a capture made after the content was drawn leaves those layers blank on screen. A capture made
   * here is safe: drawing the content next records them again.
   */
  fun DrawScope.captureRequested(layer: GraphicsLayer, version: Long) {
    for (overlay in overlays) {
      val scale = overlay.nextScale ?: continue
      slots.getOrPut(scale) { Slot() }.requested = true
    }
    for ((scale, slot) in slots) {
      if (!slot.requested) continue
      slot.requested = false
      capture(slot, layer, version, scale)
    }
  }

  /**
   * Whether the overlays show [layer] as it is now, between two frames. Draws nothing and leaves the
   * captures alone.
   */
  suspend fun isUpToDate(layer: GraphicsLayer, version: Long): Boolean {
    // The finest one shows the smallest change. An older one is on its way out already.
    val (scale, slot) = slots.entries.filter { it.value.snapshot?.version == version }
      .minByOrNull { it.key } ?: return error != null
    val shown = slot.snapshot ?: return true
    val source = if (scale > 1) slot.scaledLayer ?: return true else layer
    val same = try {
      // The scaled layer refers to [layer], so it shows the current content without a new recording.
      val fresh = coroutineScope {
        // As in [capture], the overlays only have to be hidden until the capture first suspends.
        withoutLayeredOverlays {
          async(start = CoroutineStart.UNDISPATCHED) { source.toImageBitmap() }
        }.await()
      }
      withContext(Dispatchers.Default) { samePixels(fresh.readable(), shown.bitmap.readable()) }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      // The next capture reports it, if it fails as well.
      return true
    }
    // A capture made in the meantime is newer than this comparison.
    return same || slot.snapshot !== shown
  }

  private fun DrawScope.capture(
    slot: Slot,
    layer: GraphicsLayer,
    version: Long,
    scale: Int,
  ): Snapshot? {
    val current = slot.snapshot
    if (current?.version == version) return current
    if (slot.job?.isActive == true) {
      if (slot.jobVersion != version) slot.outrun = true
      return current
    }
    val scope = scope ?: return current
    val skySize = layer.size
    if (skySize.width <= 0 || skySize.height <= 0) return current

    val source = if (scale > 1) downscale(slot, layer, skySize, scale) ?: return current else layer
    slot.jobVersion = version
    slot.outrun = false
    var suspended = false
    var same = false
    // UNDISPATCHED runs the capture inline, so on a non-suspending platform it completes before launch
    // returns; on a suspending one the same coroutine finishes the job later.
    // Restoring the overlays right after launch is safe for a suspending capture too: it submits its
    // frame before it suspends and only waits for the result.
    val job = withoutLayeredOverlays {
      scope.launch(start = CoroutineStart.UNDISPATCHED) {
        try {
          val fresh = Snapshot(source.toImageBitmap(), skySize, version)
          // Without this, a redraw for a capture that shows nothing new would lead to the next capture.
          same = suspended && current != null && current.skySize == skySize &&
            samePixels(fresh.bitmap.readable(), current.bitmap.readable())
          slot.snapshot = fresh
          error = null
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          error = e
        }
        if (suspended) {
          slot.job = null
          if (!same || slot.outrun) invalidateOverlays()
        }
      }
    }
    slot.job = job
    suspended = true
    if (slot.job?.isActive != true) releaseOutdated(version)
    return slot.snapshot
  }

  /**
   * Blits the sky into a reusable smaller layer. `toImageBitmap()` takes no scale, and the recorder must
   * keep recording at full size because the captures at other scales read the same layer. The result
   * is only consumed by `toImageBitmap()`, never by the on-screen tree, so it cannot join a cycle.
   */
  private fun DrawScope.downscale(
    slot: Slot,
    layer: GraphicsLayer,
    skySize: IntSize,
    scale: Int,
  ): GraphicsLayer? {
    val context = graphicsContext ?: return null
    val scaled = slot.scaledLayer ?: context.createGraphicsLayer().also { slot.scaledLayer = it }
    recordScaled(scaled, layer, skySize, scale)
    return scaled
  }

  private fun DrawScope.recordScaled(
    into: GraphicsLayer,
    layer: GraphicsLayer,
    skySize: IntSize,
    scale: Int,
  ) {
    // Round up and stretch to fit: truncating would leave the last pixels of the sky uncaptured.
    val target = IntSize((skySize.width + scale - 1) / scale, (skySize.height + scale - 1) / scale)
    into.record(target) {
      scale(
        target.width.toFloat() / skySize.width,
        target.height.toFloat() / skySize.height,
        pivot = Offset.Zero,
      ) {
        drawLayer(layer)
      }
    }
  }

  /**
   * Returns a 1/[scale] GPU texture of [layer], shared by all overlays. It references the sky's render
   * node instead of its pixels, so no capture runs and the UI thread never waits for the GPU. Only for
   * overlays the sky layer cannot reach, see the cycle above.
   */
  fun DrawScope.obtainLive(layer: GraphicsLayer, version: Long, scale: Int): GraphicsLayer? {
    val context = graphicsContext ?: return null
    val skySize = layer.size
    if (skySize.width <= 0 || skySize.height <= 0) return null
    val slot = slots.getOrPut(scale) { Slot() }
    val live = slot.liveLayer ?: context.createGraphicsLayer().also {
      // Rendered once into its own texture, however many overlays sample it.
      it.compositingStrategy = CompositingStrategy.Offscreen
      slot.liveLayer = it
    }
    if (slot.liveVersion != version || slot.liveSource !== layer || slot.liveSkySize != skySize) {
      recordScaled(live, layer, skySize, scale)
      slot.liveVersion = version
      slot.liveSource = layer
      slot.liveSkySize = skySize
    }
    return live
  }

  /** Frees captures of older content at scales no overlay asks for anymore. */
  private fun releaseOutdated(version: Long) {
    for (slot in slots.values) {
      val outdated = slot.snapshot?.let { it.version < version } ?: false
      if (outdated && slot.job?.isActive != true) slot.snapshot = null
    }
  }

  fun clear() {
    for (slot in slots.values) {
      slot.job?.cancel()
      slot.scaledLayer?.let { graphicsContext?.releaseGraphicsLayer(it) }
      slot.liveLayer?.let {
        // An overlay's last recording may still hold this layer. Emptying it cuts the reference to the
        // sky, which matters when the recorder moves to an ancestor of that overlay.
        it.record(Density(1f), LayoutDirection.Ltr, IntSize(1, 1)) {}
        graphicsContext?.releaseGraphicsLayer(it)
      }
    }
    slots.clear()
    error = null
  }
}

/**
 * The whole-pixel rect of a [SkySnapshotCache.Snapshot] that covers one overlay, plus the transform
 * that places it back. The rect is rounded outward and [topLeft] carries the sub-pixel remainder, so a
 * downscaled capture stays aligned to the sky instead of stepping by its own coarser pixel.
 */
internal class SkyRegion(
  val srcOffset: IntOffset,
  val srcSize: IntSize,
  /** Overlay-space position of the region's top-left corner. */
  val topLeft: Offset,
  /** Overlay pixels per snapshot pixel. */
  val upscaleX: Float,
  val upscaleY: Float,
)

/**
 * Resolves the region under an overlay of [size] at [offset] in the sky. An overlay that overhangs the
 * sky gets only the part it covers, in place: sliding the region back inside would shift the backdrop.
 */
internal fun SkySnapshotCache.Snapshot.regionFor(offset: Offset, size: Size): SkyRegion =
  skyRegion(IntSize(bitmap.width, bitmap.height), skySize, offset, size)

internal fun skyRegion(bitmap: IntSize, sky: IntSize, offset: Offset, size: Size): SkyRegion {
  val upscaleX = sky.width.toFloat() / bitmap.width
  val upscaleY = sky.height.toFloat() / bitmap.height
  val left = floor(offset.x / upscaleX).toInt().coerceIn(0, bitmap.width - 1)
  val top = floor(offset.y / upscaleY).toInt().coerceIn(0, bitmap.height - 1)
  val right = ceil((offset.x + size.width) / upscaleX).toInt().coerceIn(left + 1, bitmap.width)
  val bottom = ceil((offset.y + size.height) / upscaleY).toInt().coerceIn(top + 1, bitmap.height)
  return SkyRegion(
    srcOffset = IntOffset(left, top),
    srcSize = IntSize(right - left, bottom - top),
    topLeft = Offset(left * upscaleX - offset.x, top * upscaleY - offset.y),
    upscaleX = upscaleX,
    upscaleY = upscaleY,
  )
}

/**
 * How far the capture may be downscaled for a blur of [radius]. The blur destroys detail finer than
 * ~1/radius, so staying at or below radius/4 keeps the resample invisible.
 */
internal fun captureScaleFor(radius: Int): Int = when {
  radius >= 16 -> 4
  radius >= 8 -> 2
  else -> 1
}

/** Draws [block], which paints in snapshot pixels, at the region's place in the overlay. */
internal fun DrawScope.placeRegion(region: SkyRegion, block: DrawScope.() -> Unit) {
  withTransform({
    translate(region.topLeft.x, region.topLeft.y)
    scale(region.upscaleX, region.upscaleY, pivot = Offset.Zero)
  }, block)
}
