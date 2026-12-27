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

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.tracing.trace
import com.skydoves.cloudy.CloudyProgressive
import com.skydoves.cloudy.CloudyState
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.PlatformBitmap
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.dispose
import com.skydoves.cloudy.internals.render.RenderScriptToolkit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

private const val TAG = "LegacyBackdropBlur"

/** The native blur always worked at 1/4 resolution, so the sky is captured at that size directly. */
internal const val CAPTURE_SCALE = 4

/**
 * The API < 31 CPU blurrer for the backdrop (non-null sky) path. Blurs the overlay's region of the
 * sky's shared 1/4 scale capture ([SkySnapshotCache]) and lets the GPU scale the result up, so neither
 * the readback nor the native passes ever touch full-resolution pixels.
 *
 * The first blur runs inside the draw, because an overlay that appears unblurred and pops in later is
 * the visible defect; every later one runs on [Dispatchers.Default] while the previous result stays on
 * screen. At most one blur is in flight, and its completion redraws the node, which picks up whatever
 * is newest by then.
 *
 * It draws only the blurred bitmap; clip/tint/highlight are applied by the node's [PostProcess].
 */
internal class LegacyBackdropBlurrer {

  private data class Params(
    val radius: Int,
    val progressive: CloudyProgressive,
    val offset: Offset,
    val size: Size,
  )

  /** Everything a result depends on: a change in any of it makes the result stale. */
  private data class Key(val version: Long, val params: Params)

  /** [source] holds the software pixels of the capture that [bitmap] was made from. */
  private class Blurred(
    val key: Key,
    val bitmap: PlatformBitmap,
    val region: SkyRegion,
    val source: Bitmap,
    val ownsSource: Boolean,
  )

  private var blurred: Blurred? = null
  private var failedKey: Key? = null
  private var blurJob: Job? = null

  /** What [blurJob] works on, and whether a draw since then wanted something else. */
  private var jobKey: Key? = null
  private var outrun = false

  var lastState: CloudyState = CloudyState.Nothing
    private set

  /** Whether [draw] asks for a capture. While a blur runs it shows the last result instead. */
  val needsCapture: Boolean get() = blurJob?.isActive != true

  /** Draws the newest blurred backdrop and refreshes it if [sky] or a parameter moved on. */
  fun ContentDrawScope.draw(
    node: EffectNode,
    sky: Sky,
    layer: GraphicsLayer,
    radius: Int,
    progressive: CloudyProgressive,
  ) {
    if (size.width < 1f || size.height < 1f) return
    if (!needsCapture) {
      if (jobKey !=
        Key(sky.contentVersion, Params(radius, progressive, node.sampleOffset(), size))
      ) {
        outrun = true
      }
      drawBlurred()
      return
    }

    val snapshot = with(sky.snapshots) { obtain(layer, sky.contentVersion, CAPTURE_SCALE) }
    if (snapshot == null || !node.shownContent.accept(sky, snapshot)) {
      // No usable capture yet (API < 28 captures asynchronously): draw nothing until it lands.
      val error = sky.snapshots.error
      if (error != null) Log.e(TAG, "Failed to capture layer as bitmap", error)
      lastState = if (error != null) CloudyState.Error(error) else CloudyState.Loading
      return
    }

    val params = Params(radius, progressive, node.sampleOffset(), size)
    val key = Key(snapshot.version, params)
    val current = blurred
    if (key == current?.key) {
      // Back to the input on screen after another one failed.
      failedKey = null
      if (lastState !is CloudyState.Success) {
        lastState = CloudyState.Success.Captured(current.bitmap)
      }
    } else if (key != failedKey) {
      val region = snapshot.regionFor(params.offset, params.size)
      if (blurred == null) {
        val result = runCatching {
          val source = snapshot.softwarePixels()
          source to blur(source, region, params)
        }
        adopt(key, region, snapshot, result)
      } else {
        // A change nobody signaled may turn out to be none. Reporting it would let a callback that writes
        // state cause the next capture.
        if (params != current?.key?.params || sky.signaledVersion > current.key.version) {
          lastState = CloudyState.Loading
        }
        jobKey = key
        outrun = false
        blurJob = node.coroutineScope.launch(Dispatchers.Main, CoroutineStart.UNDISPATCHED) {
          val result = runCatching {
            withContext(Dispatchers.Default) {
              val source = snapshot.softwarePixels()
              val same = params == current?.key?.params && source.sameAs(current.source)
              source to if (same) current.bitmap.bitmap else blur(source, region, params)
            }
          }
          val redraw = adopt(key, region, snapshot, result)
          blurJob = null
          if (redraw || outrun) node.invalidate()
        }
      }
    }
    drawBlurred()
  }

  private fun SkySnapshotCache.Snapshot.softwarePixels(): Bitmap =
    checkNotNull(bitmap.readable()) { "HARDWARE bitmap copy failed" }.asAndroidBitmap()

  /** Returns whether there is anything new to draw or to report. */
  private fun adopt(
    key: Key,
    region: SkyRegion,
    snapshot: SkySnapshotCache.Snapshot,
    result: Result<Pair<Bitmap, Bitmap>>,
  ): Boolean {
    var redraw = true
    result.onSuccess { (source, bitmap) ->
      val previous = blurred
      // The capture itself is shared with other overlays; only this call's software copy is ours to free.
      val owned = source !== snapshot.bitmap.asAndroidBitmap()
      val same = previous?.bitmap?.bitmap === bitmap
      if (!same) previous?.bitmap?.dispose()
      if (previous?.ownsSource == true) previous.source.recycle()
      val next = if (same) previous.bitmap else PlatformBitmap(bitmap)
      blurred = Blurred(key, next, region, source, owned)
      failedKey = null
      redraw = !same || lastState !is CloudyState.Success
      if (redraw) lastState = CloudyState.Success.Captured(next)
    }.onFailure { e ->
      // LinkageError means the native toolkit is missing or unloadable: report it, don't crash.
      if (e is CancellationException || (e !is Exception && e !is LinkageError)) throw e
      Log.e(TAG, "Background blur failed", e)
      // Remember the failed input so an unrecoverable failure is not retried on every frame.
      failedKey = key
      // Another failure has nothing new to show or report, and a redraw could lead to the next one.
      redraw = lastState !is CloudyState.Error
      if (redraw) lastState = CloudyState.Error(e)
    }
    return redraw
  }

  private fun blur(source: Bitmap, region: SkyRegion, params: Params): Bitmap {
    val reduction = cpuBlurReduction(params.radius)
    val output = Bitmap.createBitmap(
      (region.srcSize.width + reduction - 1) / reduction,
      (region.srcSize.height + reduction - 1) / reduction,
      Bitmap.Config.ARGB_8888,
    )
    val success = trace("Cloudy.backgroundBlur") {
      RenderScriptToolkit.backgroundBlur(
        srcBitmap = source,
        dstBitmap = output,
        cropX = region.srcOffset.x,
        cropY = region.srcOffset.y,
        radius = cpuBlurRadius(params.radius, CAPTURE_SCALE),
        cropWidth = region.srcSize.width,
        cropHeight = region.srcSize.height,
        reduce = reduction,
      )
    }
    check(success) { "Native blur processing failed" }
    params.progressive.fadeMask(region, params.size)?.let { mask ->
      // The mask is in pixels of the region, which may be larger than those of the output.
      val size = Size(output.width.toFloat(), output.height.toFloat()) * reduction.toFloat()
      val paint = Paint().apply { blendMode = BlendMode.DstIn }
      mask.applyTo(size, paint, 1f)
      Canvas(output.asImageBitmap()).apply {
        scale(1f / reduction, 1f / reduction)
        drawRect(size.toRect(), paint)
      }
    }
    return output
  }

  private fun ContentDrawScope.drawBlurred() {
    val current = blurred ?: return
    val image = current.bitmap.bitmap.asImageBitmap()
    val reduction = cpuBlurReduction(current.key.params.radius)
    val region = current.region.srcSize
    placeRegion(current.region) {
      // The last row and column may stand for pixels past the region. Fitting the image into the region
      // instead would shift the backdrop.
      clipRect(right = region.width.toFloat(), bottom = region.height.toFloat()) {
        drawImage(image, dstSize = IntSize(image.width * reduction, image.height * reduction))
      }
    }
  }

  fun dispose() {
    blurJob?.cancel()
    blurJob = null
    blurred?.bitmap?.dispose()
    blurred = null
    failedKey = null
    lastState = CloudyState.Nothing
  }
}
