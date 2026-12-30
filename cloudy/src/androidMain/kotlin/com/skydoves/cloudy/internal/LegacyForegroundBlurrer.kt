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
import androidx.compose.runtime.snapshots.Snapshot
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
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
}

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

/** The [Picture.number] of content that is shown without a blur. */
private const val AS_IT_IS = -1L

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
  private class Blurred(
    val bitmap: PlatformBitmap,
    val captureSize: IntSize,
    val reduction: Int,
    val shown: Shown,
  ) {
    /** Whether the app has [bitmap], which it may keep. */
    var isReported = false

    fun release() {
      if (!isReported) bitmap.dispose()
    }
  }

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
  private var contentMayHaveChanged: Boolean = false
  private var emptyCaptureRetries: Int = 0

  // True while a draw of the content belongs to a capture instead of announcing a change.
  private var capturingContent: Boolean = false

  /** The recording of the last capture, and what it showed at that moment. */
  private var captured: GraphicsLayer? = null
  private val comparison = DrawingComparison()

  /** The size of the content in [captured]. */
  private var recordedSize = IntSize.Zero

  /** What the last capture shows, and whether the next one shows a change of the content itself. */
  private var taken: Picture? = null
  private var number = 0L
  private var ownChange = true

  /** Whether the content itself is not on the screen. */
  val hidesContent: Boolean
    get() = lastSeenRadius > 0 && blurred?.bitmap?.bitmap?.isRecycled == false

  /** What [node] shows: the last blur, or the content as it is. That one is no picture, only what is in it. */
  fun shown(node: EffectNode): Shown = blurred?.shown.takeIf { hidesContent }
    ?: Shown(Picture(node.pictureKey, AS_IT_IS, node.insiders.pictures(node.pictureKey)))

  /** An overlay inside the content shows something else. */
  fun onPictureInside(node: EffectNode) {
    node.reportShown(shown(node))
    compareSoon()
  }

  /** Whether [comparison] knows what [captured] showed. */
  private var hasBaseline = false

  private var changes: StateChanges? = null
  private var look: Job? = null
  private var stopWatching: (() -> Unit)? = null

  /** Changes of the app reach a layer inside the content without a draw of the content itself. */
  private fun watch(node: EffectNode) {
    if (stopWatching != null || !node.isAttached) return
    val changes = StateChanges(Unit).also { changes = it }
    val stop = node.beforeEachFrame { if (changes.take()) compareSoon() }
    stopWatching = {
      stop()
      changes.dispose()
    }
  }

  /** Compares the content with the last capture, once this frame is drawn. */
  private fun compareSoon() {
    val node = node ?: return
    if (!node.isAttached || look?.isActive == true) return
    look = node.coroutineScope.launch(Dispatchers.Main) {
      val layer = captured ?: return@launch
      // A capture that is still to come looks for itself.
      if (!hasBaseline) return@launch
      if (comparison.hasChanged(layer)) ownChange = true
      val key = node.pictureKey
      if (!ownChange && taken?.inside == node.insiders.pictures(key)) return@launch
      contentMayHaveChanged = true
      // A real change resets the retry budget: the next transparent capture is a fresh layout race.
      emptyCaptureRetries = 0
      if (lastSeenRadius > 0) requestCapture(node)
    }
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

    val nodeWidth = size.width.roundToInt().coerceAtLeast(1)
    val nodeHeight = size.height.roundToInt().coerceAtLeast(1)
    val nodeSize = IntSize(nodeWidth, nodeHeight)
    // Content can draw the same in another size, so [comparison] finds no change. Its blur would be stretched.
    if (recordedSize != IntSize.Zero && recordedSize != nodeSize) {
      ownChange = true
      contentMayHaveChanged = true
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
    val captureScale = 1f / contentCaptureScale(radius)
    val capturedRadius = radius
    val captureWidth = max(1, (nodeWidth * captureScale).roundToInt())
    val captureHeight = max(1, (nodeHeight * captureScale).roundToInt())

    val graphicsContext = node.graphicsContext()
    val graphicsLayer = graphicsContext.createGraphicsLayer()
    try {
      withContentCapture {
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
      }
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
    } catch (cause: Throwable) {
      graphicsContext.releaseGraphicsLayer(graphicsLayer)
      isProcessing = false
      throw cause
    }

    // The comparison needs the recording even after the blur job ends.
    captured?.let(graphicsContext::releaseGraphicsLayer)
    captured = graphicsLayer
    recordedSize = nodeSize
    hasBaseline = false
    blurJob = node.coroutineScope.launch(
      Dispatchers.Main,
      start = kotlinx.coroutines.CoroutineStart.ATOMIC,
    ) {
      var pending: Bitmap? = null
      try {
        ensureActive()
        val capturedBitmap = captureSmallLayer(graphicsLayer)
        val picture: Picture?
        val captureSize: IntSize
        val reduction: Int
        val result = try {
          captureAgainAfterWrite(node)
          picture = taken
          captureSize = IntSize(capturedBitmap.width, capturedBitmap.height)
          reduction = cpuBlurReduction(capturedRadius)
          withContext(Dispatchers.Default) {
            val output = Bitmap.createBitmap(
              (captureSize.width + reduction - 1) / reduction,
              (captureSize.height + reduction - 1) / reduction,
              Bitmap.Config.ARGB_8888,
            )
            pending = output
            val success = blur(capturedBitmap, output, capturedRadius)
            check(success) { "Native blur processing failed" }
            output.toPlatformBitmap()
          }
        } finally {
          capturedBitmap.recycle()
        }

        if (node.isAttached) {
          val isEmpty = isTransparentBitmap(result.bitmap)
          // Content can be transparent, such as one whose last element left.
          if (isEmpty && emptyCaptureRetries < MAX_EMPTY_CAPTURE_RETRIES) {
            contentMayHaveChanged = true
            emptyCaptureRetries++
          } else {
            emptyCaptureRetries = 0
            settledRadius = capturedRadius
            blurred?.release()
            // The size and the radius of a blur follow later than the app sets them.
            blurred =
              Blurred(result, captureSize, reduction, Shown(picture, captureSize to capturedRadius))
            pending = null
            lastState = CloudyState.Success.Captured(result)
            node.invalidate()
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        if (blurJob === coroutineContext.job) fail(node, capturedRadius, e)
      } catch (e: LinkageError) {
        // The native RenderScript-toolkit lib is missing/unloadable: degrade to Error instead of
        // crashing (a LinkageError is not an Exception, so it would otherwise escape this coroutine).
        if (blurJob === coroutineContext.job) fail(node, capturedRadius, e)
      } finally {
        pending?.recycle()
        // A node that moved may run its next blur already, whose flags these are then.
        if (blurJob === coroutineContext.job) {
          isProcessing = false
          blurJob = null
          val queuedRerun = hasQueuedRequest &&
            (queuedRadius != settledRadius || queuedContentDirty || contentMayHaveChanged)
          val retryEmpty = emptyCaptureRetries in 1..MAX_EMPTY_CAPTURE_RETRIES
          hasQueuedRequest = false
          if ((queuedRerun || retryEmpty) && node.isAttached) {
            node.invalidate()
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
    if (!capturingContent) compareSoon()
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
    // Marks the layers inside that wait for a redraw because of a write until now, and forgets those writes.
    Snapshot.sendApplyNotifications()
    changes?.take()
    changedInCapture = comparison.hasChanged(layer)
    hasBaseline = true
    if (changedInCapture || ownChange) number++
    ownChange = false
    val node = node ?: return
    taken = Picture(node.pictureKey, number, node.insiders.pictures(node.pictureKey))
  }

  private var changedInCapture = false

  /**
   * Captures again when another thread wrote a state while the last capture was made: [comparison] may know that
   * write already, and the capture not. Only after a capture that showed something new, or content that writes a
   * state each time it is drawn would never come to rest.
   */
  private fun captureAgainAfterWrite(node: EffectNode) {
    Snapshot.sendApplyNotifications()
    if (changes?.take() != true || !changedInCapture) return
    ownChange = true
    contentMayHaveChanged = true
    requestCapture(node)
  }

  private suspend fun captureSmallLayer(layer: GraphicsLayer): Bitmap {
    // API 28 drops the display lists it rasterized and records them again when it needs them, which
    // draws unchanged content. Rasterizing never suspends there; below it does, and a change of the
    // content meanwhile is real.
    val image = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      compareBeforeCapture(layer)
      withContentCapture { layer.toImageBitmap() }
    } else {
      compareBeforeCapture(layer)
      layer.toImageBitmap()
    }
    var bmp = image.asAndroidBitmap()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      bmp.config == Bitmap.Config.HARDWARE
    ) {
      val hardware = bmp
      bmp = try {
        hardware.copy(Bitmap.Config.ARGB_8888, false)
          ?: throw RuntimeException("Failed to copy HARDWARE bitmap to ARGB_8888")
      } finally {
        hardware.recycle()
      }
    }
    return bmp
  }

  /**
   * Looks at every pixel: a few samples miss small content, which would then never be blurred. Recycles [bitmap]
   * when it is cancelled, because nobody else has it yet.
   */
  internal suspend fun isTransparentBitmap(bitmap: Bitmap): Boolean = try {
    withContext(Dispatchers.Default) {
      val row = IntArray(bitmap.width)
      (0 until bitmap.height).all { y ->
        bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
        row.all { it ushr 24 == 0 }
      }
    }
  } catch (e: CancellationException) {
    bitmap.recycle()
    throw e
  }

  /** The app got [bitmap]. */
  fun onReported(bitmap: PlatformBitmap) {
    blurred?.let { if (it.bitmap === bitmap) it.isReported = true }
  }

  fun dispose() {
    stopWatching?.invoke()
    stopWatching = null
    look?.cancel()
    look = null
    captured?.let { node?.graphicsContext()?.releaseGraphicsLayer(it) }
    captured = null
    recordedSize = IntSize.Zero
    hasBaseline = false
    changedInCapture = false
    taken = null
    ownChange = true
    debounceJob?.cancel()
    debounceJob = null
    blurJob?.cancel()
    blurJob = null
    blurred?.release()
    blurred = null
    lastState = CloudyState.Idle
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
    val owner = findNearestAncestor(SkyTreeKey) as? EffectNode
    // Comparing or replaying the content draws it again without a change.
    val canvas = drawContext.canvas
    if (!canvas.isComparing && !DrawingReplay.isOn(canvas)) owner?.effect?.onContentDrawn()
    drawContent()
  }
}
