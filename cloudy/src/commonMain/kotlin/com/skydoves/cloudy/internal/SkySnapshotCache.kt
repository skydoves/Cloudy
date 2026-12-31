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
import androidx.compose.ui.geometry.Rect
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
import com.skydoves.cloudy.Sky
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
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
  private val requestCapture: () -> Unit,
) {

  /** A capture of the whole sky. [skySize] is the full-resolution size [bitmap] stands for. */
  internal class Snapshot(
    val bitmap: ImageBitmap,
    val skySize: IntSize,
    val version: Long,
    val picture: Picture?,
  ) {

    /** Whether it still shows [layer] at [version]. A resize alone does not raise the version. */
    fun isCurrent(layer: GraphicsLayer, version: Long): Boolean =
      this.version == version && skySize == layer.size

    /**
     * Whether it has pixels for all of an overlay of [size] at [offset] that lies inside [layer]. A
     * capture of a sky that has grown since then does not.
     */
    fun covers(layer: GraphicsLayer, offset: Offset, size: Size): Boolean =
      minOf(offset.x + size.width, layer.size.width.toFloat()) <= skySize.width &&
        minOf(offset.y + size.height, layer.size.height.toFloat()) <= skySize.height
  }

  private class Slot {
    var snapshot: Snapshot? = null
    var scaledLayer: GraphicsLayer? = null
    var liveLayer: GraphicsLayer? = null
    var liveVersion: Long = -1L
    var liveSource: GraphicsLayer? = null
    var liveSkySize: IntSize = IntSize.Zero
    var job: Job? = null

    /** Whether an overlay asked for this scale since [captureRequested] last captured it. */
    var requested = false
  }

  private val slots = mutableMapOf<Int, Slot>()
  private var scope: CoroutineScope? = null
  private var graphicsContext: GraphicsContext? = null

  /** See [capturesReplayDrawings]. */
  var replaysDrawings: () -> Boolean = { false }
    private set

  private val layeredOverlays = mutableSetOf<GraphicsLayer>()

  private var returning: MutableSet<GraphicsLayer>? = null

  private val holderKey = Any()
  private var previousHolders: List<Any> = emptyList()
  private var retry: Job? = null

  fun addReturn(layer: GraphicsLayer) {
    previousHolders = emptyList()
    val layers = returning ?: mutableSetOf<GraphicsLayer>().also { returning = it }
    layers += layer
  }

  fun removeReturn(layer: GraphicsLayer, holders: Set<Sky>) {
    returning?.remove(layer)
    if (returning.isNullOrEmpty()) previousHolders = holders.map { it.snapshots.holderKey }
  }

  // A restored glass may find a later sibling's old layer. Give that sibling its first
  // draw before linking, as on initial composition. Unrelated glasses cannot consume it.
  // Without such a sibling there is nothing to wait for, and the glass would be empty for a moment.
  fun awaitingSource(holders: Set<Sky>): Boolean {
    val isAwaited = holders.any {
      it.snapshots.holderKey in previousHolders && it.snapshots.overlays.any(Overlay::isToDraw)
    }
    if (!isAwaited) return false
    if (retry?.isActive != true) {
      val previous = previousHolders
      retry = scope?.launch {
        awaitEndOfDrawing()
        if (previousHolders === previous) previousHolders = emptyList()
        invalidateOverlays()
      }
    }
    return true
  }

  fun setReturnAlpha(alpha: Float) {
    returning?.forEach { it.alpha = alpha }
  }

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
   * Runs [capture] with a way to rasterize [layer] without the layered overlays, or each blur would sample
   * its own last frame.
   *
   * It makes them invisible. Alpha is a render node property, so it takes effect without re-recording the
   * layers in between. Where the screen could show that, see [capturesReplayDrawings], it leaves them out of
   * a [DrawingReplay].
   */
  inline fun <T> withoutLayeredOverlays(
    layer: GraphicsLayer,
    capture: (rasterize: suspend (GraphicsLayer) -> ImageBitmap) -> T,
  ): T {
    if (hasLayeredOverlays && replaysDrawings() && (comparedReplay ?: canReplay(layer))) {
      return capture { DrawingReplay.rasterize(it, this) }
    }
    val returns = (picture?.source as? Sky)?.circle?.returns
    returns?.forEach { it.snapshots.setReturnAlpha(0f) }
    for (overlay in layeredOverlays) overlay.alpha = 0f
    isRasterizing = true
    try {
      return capture { it.toImageBitmap() }
    } finally {
      isRasterizing = false
      for (overlay in layeredOverlays) overlay.alpha = 1f
      returns?.forEach { it.snapshots.setReturnAlpha(1f) }
    }
  }

  /** What the comparison right before a capture already found out, see [canReplay]. */
  var comparedReplay: Boolean? = null

  private var replayCheck: ReplayCheck? = null

  fun canReplay(layer: GraphicsLayer): Boolean =
    DrawingReplay.canRasterize(layer, this, replayCheck ?: ReplayCheck().also { replayCheck = it })

  /** An overlay of the sky, as far as captures go. */
  interface Overlay {
    /** The scale it asks for in its next draw, or `null` when it cannot tell or needs no capture. */
    val nextScale: Int?

    /** Whether it shows captures, which do not follow the sky on their own. */
    val samplesCaptures: Boolean

    /**
     * Whether it last drew before the sky was recorded as [version], such as an overlay in the backdrop of a sky
     * that draws earlier. Only once per version: one that its parent does not draw would be asked forever.
     */
    fun isBehind(version: Long): Boolean

    /** Draws once more, see [isBehind]. */
    fun catchUp(version: Long)

    /** Called when the layer of the sky is about to go, or to belong to another sky. */
    fun onSourceStopped()

    /** Whether it does not show the sky yet, or not any more. */
    val isToDraw: Boolean

    /** Whether it shows a capture only because of a [SkyCircle]. */
    val closesCircle: Boolean

    /** Draws once more if it does not have to close the circle any more. */
    fun checkCircle()
  }

  private val overlays = mutableListOf<Overlay>()

  /** Registers [overlay], see [captureRequested]. */
  fun addOverlay(overlay: Overlay) {
    if (overlays.none { it === overlay }) overlays += overlay
  }

  fun sourceStopped() = overlays.forEach { it.onSourceStopped() }

  val hasOverlayInCircle: Boolean get() = overlays.any { it.closesCircle }

  fun checkCircle() = overlays.forEach { if (it.closesCircle) it.checkCircle() }

  fun removeOverlay(overlay: Overlay) {
    overlays.removeAll { it === overlay }
  }

  /** Reuse the same pixels when a frozen blur changes radius across a downsampling threshold. */
  fun scaleOfCapture(version: Long): Int? =
    slots.entries.firstOrNull { it.value.snapshot?.version == version }?.key

  /** Whether an overlay missed the recording of the sky as [version]. */
  fun hasOverlayBehind(version: Long): Boolean = overlays.any { it.isBehind(version) }

  /** Redraws the overlays that missed it. */
  fun catchUp(version: Long) {
    for (overlay in overlays) if (overlay.isBehind(version)) overlay.catchUp(version)
  }

  /** Whether any overlay shows captures. */
  val samplesCaptures: Boolean
    get() = hasLayeredOverlays || overlays.any { it.samplesCaptures }

  /** What the sky shows since it was last recorded, see [Picture]. */
  var picture: Picture? = null

  /** The last capture failure, cleared by the next success. */
  var error: Exception? = null
    private set

  /** Whether an overlay sampled the live sky since [attach]. */
  internal val sampledLive: Boolean get() = slots.values.any { it.liveSource != null }

  /** Binds the cache to the sky recorder, which outlives every capture of its layer. */
  fun attach(
    scope: CoroutineScope,
    graphicsContext: GraphicsContext,
    replaysDrawings: () -> Boolean = { false },
  ) {
    if (this.scope === scope) return
    clear()
    picture = null
    this.replaysDrawings = replaysDrawings
    this.scope = scope
    this.graphicsContext = graphicsContext
  }

  fun detach(scope: CoroutineScope) {
    if (this.scope !== scope) return
    clear()
    picture = null
    retry?.cancel()
    retry = null
    this.scope = null
    graphicsContext = null
    replaysDrawings = { false }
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
    val current = slot.snapshot?.isCurrent(layer, version) == true
    if (!current && slot.job?.isActive != true && error == null) {
      requestCapture()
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
   * Captures [layer] again at [version]. All scales with changed pixels share one new picture.
   */
  fun DrawScope.captureAgain(layer: GraphicsLayer, version: Long, describe: () -> Picture) {
    var next: Picture? = null
    for ((scale, slot) in slots) {
      val before = slot.snapshot ?: continue
      slot.snapshot = null
      val now = capture(slot, layer, version, scale)
      if (now != null &&
        !now.bitmap.hasPixelsOf(before.bitmap)
      ) {
        val result = next ?: describe().also { next = it }
        slot.snapshot = Snapshot(now.bitmap, now.skySize, version, result)
      } else {
        slot.snapshot = before
      }
    }
    if (next != null) picture = next
  }

  private fun DrawScope.capture(
    slot: Slot,
    layer: GraphicsLayer,
    version: Long,
    scale: Int,
  ): Snapshot? {
    val current = slot.snapshot
    if (current?.isCurrent(layer, version) == true || slot.job?.isActive == true) return current
    val scope = scope ?: return current
    val skySize = layer.size
    if (skySize.width <= 0 || skySize.height <= 0) return current

    val source = if (scale > 1) downscale(slot, layer, skySize, scale) ?: return current else layer
    // Not the one at the end of a capture that suspends.
    val picture = picture
    var suspended = false
    // UNDISPATCHED runs the capture inline, so on a non-suspending platform it completes before launch
    // returns; on a suspending one the same coroutine finishes the job later.
    // Restoring the overlays right after launch is safe for a suspending capture too: it submits its
    // frame before it suspends and only waits for the result.
    val job = withoutLayeredOverlays(source) { rasterize ->
      scope.launch(start = CoroutineStart.UNDISPATCHED) {
        try {
          slot.snapshot = Snapshot(rasterize(source), skySize, version, picture)
          error = null
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          error = e
        }
        if (suspended) {
          slot.job = null
          invalidateOverlays()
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
    // It holds a bitmap of the size of the sky.
    replayCheck = null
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

internal fun skyRegion(
  bitmap: IntSize,
  sky: IntSize,
  offset: Offset,
  size: Size,
  extendEdges: Boolean = false,
): SkyRegion {
  val upscaleX = sky.width.toFloat() / bitmap.width
  val upscaleY = sky.height.toFloat() / bitmap.height
  fun Int.limit(min: Int, max: Int) = if (extendEdges) this else coerceIn(min, max)
  val left = floor(offset.x / upscaleX).toInt().limit(0, bitmap.width - 1)
  val top = floor(offset.y / upscaleY).toInt().limit(0, bitmap.height - 1)
  val right = ceil((offset.x + size.width) / upscaleX).toInt().limit(left + 1, bitmap.width)
  val bottom = ceil((offset.y + size.height) / upscaleY).toInt().limit(top + 1, bitmap.height)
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

internal fun visibleSky(offset: Offset, sky: IntSize, size: Size) =
  Rect(-offset.x, -offset.y, sky.width - offset.x, sky.height - offset.y)
    .intersect(Rect(Offset.Zero, size))
