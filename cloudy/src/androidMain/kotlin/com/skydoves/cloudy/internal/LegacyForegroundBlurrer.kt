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
@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy.internal

import android.graphics.Bitmap
import android.os.Build
import android.os.Debug
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import com.skydoves.cloudy.CloudyState
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.PlatformBitmap
import com.skydoves.cloudy.dispose
import com.skydoves.cloudy.internals.render.RenderScriptToolkit
import com.skydoves.cloudy.toPlatformBitmap
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Trailing idle window used to coalesce capture requests (slider drag / scroll). Moved verbatim from
 * the former CloudyLegacyBlurStrategy.
 */
private const val CAPTURE_DEBOUNCE_MILLIS: Long = 120L

/** Upper bound on empty-capture retries before giving up. Moved verbatim. */
private const val MAX_EMPTY_CAPTURE_RETRIES: Int = 5

/**
 * How much smaller than the content it is captured for a blur of [radius] screen pixels: a thin blur
 * would show the lost detail, a wide one hides it.
 */
internal fun contentCaptureScale(radius: Int): Int = when {
  radius <= 6 -> 1
  radius <= 12 -> 2
  else -> 4
} * (if (BlurCost.smaller) 2 else 1)

/**
 * Blurs a capture taken for a radius in screen pixels. The output is the capture's size divided by
 * [cpuBlurReduction], rounded up.
 */
internal typealias BitmapBlur = (capture: Bitmap, output: Bitmap, radius: Int) -> Boolean

private val NativeBlur: BitmapBlur = { capture, output, radius ->
  val nativeRadius = cpuBlurRadius(radius, contentCaptureScale(radius))
  val reduction = cpuBlurReduction(radius)
  if (reduction == 1) {
    RenderScriptToolkit.blur(capture, output, nativeRadius)
  } else {
    RenderScriptToolkit.backgroundBlur(
      srcBitmap = capture,
      dstBitmap = output,
      cropX = 0,
      cropY = 0,
      radius = nativeRadius,
      cropWidth = capture.width,
      cropHeight = capture.height,
      reduce = reduction,
    )
  }
}

/**
 * The API < 31 CPU blurrer for the content-source (null sky) foreground path: records the content at a
 * reduced scale, blurs the pixels on a background thread, and draws the cached result until the radius
 * or the content changes. At most one capture is in flight; requests made meanwhile are coalesced.
 *
 * Capture is self-owned (it records the node's own content at scale via [draw]'s `recordSource`); it
 * does not chain through the spine's GraphicsLayer pool because the blur is asynchronous + bitmap-backed.
 *
 * Drawing the cached result skips the content, so nothing the content reads or redraws reaches the
 * node. The owner has to report such changes through [onContentDrawn], see [contentProbe].
 */
internal class LegacyForegroundBlurrer(private val blur: BitmapBlur = NativeBlur) {

  private var node: EffectNode? = null

  /** A blurred capture of [captureSize], whose pixels each stand for [reduction] captured ones. */
  private class Blurred(val bitmap: PlatformBitmap, val captureSize: IntSize, val reduction: Int)

  private var blurred: Blurred? = null

  // Radius of the last capture that ran to its end, and its failure if it had one. A failed capture
  // counts too, or the redraw that reports the error would start the next attempt.
  private var settledRadius: Int = -1
  private var failure: CloudyState.Error? = null

  private var isProcessing: Boolean = false
  private var queuedRadius: Int = -1
  private var queuedContentDirty: Boolean = false
  private var hasQueuedRequest: Boolean = false
  private var blurJob: Job? = null

  /** Which blur the flags belong to. One can end before [blurJob] is set. */
  private var currentRun: Any? = null
  private var contentMayHaveChanged: Boolean = false
  private var emptyCaptureRetries: Int = 0

  // True while a draw of the content belongs to a capture instead of announcing a change.
  private var capturingContent: Boolean = false

  /** The recording of the last capture, and what it showed at that moment. */
  private var captured: GraphicsLayer? = null
  private val comparison = DrawingComparison(ofPictures = true)

  /** Whether [comparison] knows what [captured] showed. */
  private var hasBaseline = false

  /**
   * Whether the last capture showed something new. Another thread may have written a state while it was
   * made, which then already is in what [comparison] knows, but not in the capture. Compose tells of that
   * write only later, so the next change after such a capture leads to another one.
   */
  private var changedInCapture = false
  private var look: Job? = null
  private var stopWatching: (() -> Unit)? = null

  /** Changes of the app reach a layer inside the content without a draw of the content itself. */
  private fun watch(node: EffectNode) {
    if (stopWatching != null || !node.isAttached) return
    BlurCost.watching++
    val changes = StateChanges(Unit, keepsStates = BlurCost.hurriesForReads)
    val stop = node.beforeEachFrame {
      if (changes.take()) {
        val states = if (BlurCost.hurriesForReads) changes.takeStates() else emptySet()
        compareSoon(hurry = states == null || comparison.readsAnyOf(states))
      }
    }
    stopWatching = {
      BlurCost.watching--
      stop()
      changes.dispose()
    }
  }

  /** The size of the content in the last draw, and at the last recording. */
  private var drawnSize = IntSize.Zero
  private var recordedSize = IntSize.Zero

  /** Whether something changed while a blur ran, and whether that was urgent. */
  private var changedMeanwhile = false
  private var hurriesAfterwards = false

  private var waiting = false
  private var waitsUntil = 0L
  private var lastComparison = 0L
  private var comparisonCost = 0L

  /** Whether the last comparison found something new. Then the content most likely moves. */
  private var moves = false
  private var lastCapture = 0L
  private var captureTime = 0L

  /**
   * How many milliseconds to leave the main thread alone before the next comparison: longer for a large
   * content, and for many of them. Not when the content moves or its drawing read what changed. Then only the
   * time that a capture holds the main thread counts.
   */
  private fun rest(hurry: Boolean): Long {
    val now = System.nanoTime()
    val compared = if (BlurCost.paces && !hurry && !moves) {
      lastComparison + (comparisonCost * PAUSE_PER_COST * BlurCost.watching).coerceAtMost(MAX_PAUSE_NANOS)
    } else {
      now
    }
    val captured = if (BlurCost.spreads) {
      lastCapture + (captureTime * PAUSE_PER_CAPTURE).coerceAtMost(MAX_PAUSE_NANOS)
    } else {
      now
    }
    return ((maxOf(compared, captured) - now) / 1_000_000).coerceAtLeast(0)
  }

  /** Compares the content with the last capture, once this frame is drawn. */
  private fun compareSoon(hurry: Boolean) {
    val node = node ?: return
    if (!node.isAttached) return
    if (BlurCost.onePass && isProcessing) {
      // The blur that runs is outdated already, but the next one has to wait for it.
      changedMeanwhile = true
      hurriesAfterwards = hurriesAfterwards || hurry
      return
    }
    val pause = rest(hurry)
    val until = System.nanoTime() + pause * 1_000_000
    if (look?.isActive == true) {
      if (!waiting || until >= waitsUntil) return
      look?.cancel()
    }
    waitsUntil = until
    waiting = pause > 0
    look = node.coroutineScope.launch(Dispatchers.Main) {
      if (pause > 0) delay(pause)
      waiting = false
      compare(node)
    }
  }

  private fun compare(node: EffectNode) {
    val layer = captured ?: return
    // A capture that is still to come looks for itself.
    if (!hasBaseline) return
    val start = Debug.threadCpuTimeNanos()
    val changed = BlurCost.part("compare") { comparison.hasChanged(layer) }
    val outdated = changed || changedInCapture
    moves = changed
    comparisonCost = Debug.threadCpuTimeNanos() - start
    lastComparison = System.nanoTime()
    changedInCapture = false
    if (!outdated) return
    // A real change resets the retry budget: the next transparent capture is a fresh layout race.
    emptyCaptureRetries = 0
    if (BlurCost.onePass && !isProcessing && lastSeenRadius > 0 && settledRadius == lastSeenRadius &&
      failure == null && drawnSize == recordedSize
    ) {
      changedInCapture = changed
      isProcessing = true
      startBlur(node, layer, lastSeenRadius, isCompared = true)
      return
    }
    contentMayHaveChanged = true
    if (lastSeenRadius > 0) requestCapture(node)
  }

  private var debounceJob: Job? = null
  private var idle: Boolean = true

  // Radius seen on the last draw; a change routes through the same debounce + gate as content changes.
  private var lastSeenRadius: Int = -1

  var lastState: CloudyState = CloudyState.Idle
    private set

  /** Draws the blurred (or interim) content, capturing [recordSource] at scale when it is outdated. */
  fun ContentDrawScope.draw(node: EffectNode, radius: Int, recordSource: DrawScope.() -> Unit) {
    if (DrawingReplay.isOn(drawContext.canvas)) {
      // A capture of the sky around it. It shows what the screen does, and must not start a blur: the
      // redraw after it would be asked for in the middle of a frame, and get lost.
      val shown = blurred?.takeUnless { it.bitmap.bitmap.isRecycled }
      if (radius > 0 && shown != null) drawCachedUpscaled(shown) else drawContent()
      return
    }
    this@LegacyForegroundBlurrer.node = node
    watch(node)
    drawnSize = IntSize(size.width.roundToInt(), size.height.roundToInt())

    // Radius change → route through the same debounce + gate as a content change.
    if (radius != lastSeenRadius) {
      if (lastSeenRadius != -1 && settledRadius != radius) {
        contentMayHaveChanged = true
      }
      lastSeenRadius = radius
      if (node.isAttached) scheduleCapture(node)
    }

    if (radius <= 0) {
      drawContent()
      lastState = CloudyState.Idle
      return
    }

    val validCache = blurred?.takeUnless { it.bitmap.bitmap.isRecycled }

    // Fast path: on a pure cache hit do NOT record a throwaway GraphicsLayer. Upscale and return.
    val failed = failure
    if (settledRadius == radius && !contentMayHaveChanged && !isProcessing &&
      (validCache != null || failed != null)
    ) {
      if (validCache != null) drawCachedUpscaled(validCache) else drawContent()
      lastState = failed ?: CloudyState.Success.Captured(validCache!!.bitmap)
      return
    }

    // A capture is already in flight: draw interim content and return.
    if (isProcessing) {
      if (validCache != null) {
        drawCachedUpscaled(validCache)
      } else {
        drawContent()
      }
      return
    }

    // We are going to capture. Record ONCE, at the SMALL capture size (PATH A: record-at-scale).
    val nodeWidth = size.width.roundToInt().coerceAtLeast(1)
    val nodeHeight = size.height.roundToInt().coerceAtLeast(1)
    val captureScale = 1f / contentCaptureScale(radius)
    val capturedRadius = radius
    val captureWidth = max(1, (nodeWidth * captureScale).roundToInt())
    val captureHeight = max(1, (nodeHeight * captureScale).roundToInt())

    val graphicsContext = node.graphicsContext()
    val graphicsLayer = graphicsContext.createGraphicsLayer()
    recordedSize = drawnSize
    if (BlurCost.onePass) changedMeanwhile = false
    BlurCost.part("record") { withContentCapture {
      graphicsLayer.record(size = IntSize(captureWidth, captureHeight)) {
        // Not captureScale: the rounded size would leave the last row and column partly transparent.
        scale(
          captureWidth / nodeWidth.toFloat(),
          captureHeight / nodeHeight.toFloat(),
          Offset.Zero,
        ) {
          recordSource()
        }
      }
    } }
    captured?.let(graphicsContext::releaseGraphicsLayer)
    captured = graphicsLayer
    hasBaseline = false
    // From here on a change is newer than the recording, even while its blur is still running.
    contentMayHaveChanged = false
    failure = null

    // Show the freshest available content while the (new) blur is being produced.
    if (validCache != null) {
      drawCachedUpscaled(validCache)
    } else {
      // First appearance, no cache yet: draw the live UNBLURRED content (full-res) so the cell is
      // never a blank hole. Must be recordSource() (full-res live canvas), NOT drawLayer(graphicsLayer).
      recordSource()
    }

    isProcessing = true
    hasQueuedRequest = false
    lastState = CloudyState.Loading
    node.invalidate()
    startBlur(node, graphicsLayer, capturedRadius, isCompared = false)
  }

  private fun startBlur(
    node: EffectNode,
    graphicsLayer: GraphicsLayer,
    capturedRadius: Int,
    isCompared: Boolean,
  ) {
    val run = Any()
    currentRun = run
    // start = ATOMIC so the finally that releases the layer + resets isProcessing runs even if the
    // node detaches (cancelling coroutineScope) before this launch dispatches.
    blurJob = node.coroutineScope.launch(
      Dispatchers.Main,
      // What was just compared is captured in the same moment.
      start = if (isCompared) CoroutineStart.UNDISPATCHED else CoroutineStart.ATOMIC,
    ) {
      try {
        // [dispose] released the layer.
        ensureActive()
        val capturedBitmap: Bitmap = try {
          captureSmallLayer(graphicsLayer, isCompared)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          fail(node, capturedRadius, e)
          return@launch
        }

        val captureSize = IntSize(capturedBitmap.width, capturedBitmap.height)
        val reduction = cpuBlurReduction(capturedRadius)
        val result = try {
          withContext(Dispatchers.Default) {
            val capturedBitmap =
              if (BlurCost.copiesAside) toSoftware(capturedBitmap) else capturedBitmap
            val output = Bitmap.createBitmap(
              (captureSize.width + reduction - 1) / reduction,
              (captureSize.height + reduction - 1) / reduction,
              Bitmap.Config.ARGB_8888,
            )
            val success = blur(capturedBitmap, output, capturedRadius)
            if (!success) output.recycle()
            if (BlurCost.copiesAside) capturedBitmap.recycle()
            check(success) { "Native blur processing failed" }
            output.toPlatformBitmap()
          }
        } finally {
          capturedBitmap.recycle()
        }

        if (node.isAttached) {
          val isEmpty = isTransparentBitmap(result.bitmap)
          if (isEmpty) {
            contentMayHaveChanged = true
            emptyCaptureRetries++
          } else {
            emptyCaptureRetries = 0
            settledRadius = capturedRadius
            blurred = Blurred(result, captureSize, reduction)
            lastState = CloudyState.Success.Captured(result)
            node.invalidate()
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        fail(node, capturedRadius, e)
      } catch (e: LinkageError) {
        // The native RenderScript-toolkit lib is missing/unloadable: degrade to Error instead of
        // crashing (a LinkageError is not an Exception, so it would otherwise escape this coroutine).
        fail(node, capturedRadius, e)
      } finally {
        // A node that moved may run its next blur already, whose flags these are then.
        if (currentRun === run) {
          currentRun = null
          isProcessing = false
          blurJob = null
          val queuedRerun = hasQueuedRequest &&
            (queuedRadius != settledRadius || queuedContentDirty || contentMayHaveChanged)
          val retryEmpty = emptyCaptureRetries in 1..MAX_EMPTY_CAPTURE_RETRIES
          hasQueuedRequest = false
          if ((queuedRerun || retryEmpty) && node.isAttached) {
            node.invalidate()
          }
          if (changedMeanwhile) {
            val hurry = hurriesAfterwards
            changedMeanwhile = false
            hurriesAfterwards = false
            compareSoon(hurry)
          }
        }
      }
    }
  }

  private fun fail(node: EffectNode, radius: Int, cause: Throwable) {
    settledRadius = radius
    val error = CloudyState.Error(cause)
    failure = error
    lastState = error
    node.invalidate()
  }

  /** Reports that the content was drawn again. Whether that changed anything is for [comparison] to say. */
  fun onContentDrawn() {
    if (!capturingContent) compareSoon(hurry = BlurCost.hurriesForReads)
  }

  private inline fun <T> withContentCapture(block: () -> T): T {
    capturingContent = true
    try {
      return block()
    } finally {
      capturingContent = false
    }
  }

  private fun scheduleCapture(node: EffectNode) {
    val wasIdle = idle
    idle = false
    if (wasIdle) {
      requestCapture(node)
    }
    debounceJob?.cancel()
    debounceJob = node.coroutineScope.launch(Dispatchers.Main) {
      delay(CAPTURE_DEBOUNCE_MILLIS)
      debounceJob = null
      idle = true
      requestCapture(node)
    }
  }

  private fun requestCapture(node: EffectNode) {
    if (isProcessing) {
      queuedRadius = lastSeenRadius
      queuedContentDirty = contentMayHaveChanged
      hasQueuedRequest = true
    } else if (node.isAttached) {
      node.invalidate()
    }
  }

  private fun ContentDrawScope.drawCachedUpscaled(cached: Blurred) {
    val image = cached.bitmap.bitmap.asImageBitmap()
    val (width, height) = cached.captureSize
    scale(size.width / width, size.height / height, pivot = Offset.Zero) {
      // The last row and column may stand for pixels past the capture. Fitting the image into the
      // content instead would shift it.
      clipRect(right = width.toFloat(), bottom = height.toFloat()) {
        drawImage(
          image = image,
          dstSize = IntSize(image.width * cached.reduction, image.height * cached.reduction),
          filterQuality = FilterQuality.Low,
        )
      }
    }
  }

  /** At the moment of the capture. This also records the layers inside that wait for a redraw. */
  private fun compareBeforeCapture(layer: GraphicsLayer) {
    changedInCapture = BlurCost.part("compare again") { comparison.hasChanged(layer) }
    hasBaseline = true
  }

  private suspend fun captureSmallLayer(layer: GraphicsLayer, isCompared: Boolean): Bitmap {
    // API 28 drops the display lists it rasterized and records them again when it needs them, which
    // draws unchanged content. Rasterizing never suspends there; below it does, and a change of the
    // content meanwhile is real.
    if (!isCompared) compareBeforeCapture(layer)
    val image = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val start = System.nanoTime()
      BlurCost.part("capture") { withContentCapture { layer.toImageBitmap() } }.also {
        lastCapture = System.nanoTime()
        captureTime = lastCapture - start
      }
    } else {
      layer.toImageBitmap()
    }
    val bitmap = image.asAndroidBitmap()
    return if (BlurCost.copiesAside) bitmap else BlurCost.part("copy") { toSoftware(bitmap) }
  }

  /** [bitmap] itself, or a copy that the CPU can read. */
  private fun toSoftware(bitmap: Bitmap): Bitmap {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || bitmap.config != Bitmap.Config.HARDWARE) {
      return bitmap
    }
    val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
      ?: throw RuntimeException("Failed to copy HARDWARE bitmap to ARGB_8888")
    // Recycle the source HARDWARE bitmap only after the copy succeeded (it is never returned).
    bitmap.recycle()
    return copy
  }

  private companion object {
    /** Comparisons that find nothing take at most about a hundredth of the main thread together. */
    const val PAUSE_PER_COST = 100

    /** Captures hold the main thread for at most about a quarter of the time. */
    const val PAUSE_PER_CAPTURE = 3
    const val MAX_PAUSE_NANOS = 250_000_000L
  }

  private fun isTransparentBitmap(bitmap: Bitmap, grid: Int = 4): Boolean {
    if (bitmap.width == 0 || bitmap.height == 0) return true
    if (grid <= 1) return false
    val maxX = bitmap.width - 1
    val maxY = bitmap.height - 1
    var nonZeroAlpha = 0

    for (row in 0 until grid) {
      val y = (row.toFloat() / (grid - 1) * maxY).toInt().coerceIn(0, maxY)
      for (col in 0 until grid) {
        val x = (col.toFloat() / (grid - 1) * maxX).toInt().coerceIn(0, maxX)
        val pixel = bitmap.getPixel(x, y)
        val alpha = (pixel shr 24) and 0xFF
        if (alpha > 0) nonZeroAlpha++
      }
    }
    return nonZeroAlpha == 0
  }

  fun dispose() {
    stopWatching?.invoke()
    stopWatching = null
    look?.cancel()
    look = null
    captured?.let { node?.graphicsContext()?.releaseGraphicsLayer(it) }
    captured = null
    hasBaseline = false
    changedInCapture = false
    changedMeanwhile = false
    hurriesAfterwards = false
    waiting = false
    moves = false
    comparisonCost = 0
    captureTime = 0
    debounceJob?.cancel()
    debounceJob = null
    blurJob?.cancel()
    blurJob = null
    currentRun = null
    blurred?.bitmap?.dispose()
    blurred = null
    settledRadius = -1
    failure = null
    node = null
    isProcessing = false
  }
}

/**
 * Reports to the effect of the [EffectNode] above whenever the content below this modifier has to be
 * drawn again.
 *
 * The content gets a layer of its own because Compose redraws a changed layer even when the draw of its
 * parent skipped it, and because redraws of the surroundings then stay out of it. Content that sits in
 * yet another layer (`alpha`, `clip`, a lazy item, ...) redraws without passing here.
 */
internal fun contentProbe(): Modifier = Modifier.graphicsLayer {}.then(ContentProbeElement)

private object ContentProbeElement : ModifierNodeElement<ContentProbeNode>() {
  override fun create() = ContentProbeNode()

  override fun update(node: ContentProbeNode) = Unit

  override fun InspectorInfo.inspectableProperties() = Unit

  override fun hashCode(): Int = 0

  override fun equals(other: Any?): Boolean = other === this
}

private class ContentProbeNode :
  Modifier.Node(),
  DrawModifierNode {

  override fun ContentDrawScope.draw() {
    val owner = findNearestAncestor(EffectNode.TraverseKey) as? EffectNode
    // Comparing or replaying the content draws it again without a change.
    val canvas = drawContext.canvas
    if (!canvas.isComparing && !DrawingReplay.isOn(canvas)) owner?.effect?.onContentDrawn()
    drawContent()
  }
}
