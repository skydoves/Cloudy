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
import android.os.Build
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
import kotlin.math.sqrt

private const val TAG = "LegacyBackdropBlur"

/** The native blur always worked at 1/4 resolution, so the sky is captured at that size directly. */
internal const val CAPTURE_SCALE = 4

/** The largest radius one native pass accepts. */
private const val MAX_NATIVE_RADIUS = 25f

/**
 * How far the capture is reduced once more before a blur of [radius] screen pixels. A blur this wide
 * hides the coarser pixels, costs less on them, and stays below [MAX_NATIVE_RADIUS] for longer.
 */
internal fun backdropReduction(radius: Int): Int = when {
  radius >= 128 -> 4
  radius >= 40 -> 2
  else -> 1
}

/**
 * The native radius that blurs like a `RenderEffect` of [radius] screen pixels on Android 31 and above.
 * Both are Gaussians, but HWUI's sigma is `0.57735 * radius + 0.5` and the native one `0.4 * radius + 0.6`.
 */
internal fun backdropNativeRadius(radius: Int): Float {
  val reduction = backdropReduction(radius)
  val sigma = (0.57735f * radius + 0.5f) / (CAPTURE_SCALE * reduction)
  // Averaging the capture and scaling it back up already blur by about half a reduced pixel.
  val remaining = if (reduction == 1) sigma else sqrt(sigma * sigma - 0.25f)
  return ((remaining - 0.6f) / 0.4f).coerceIn(1f, MAX_NATIVE_RADIUS)
}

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

  private class Blurred(val key: Key, val bitmap: PlatformBitmap, val region: SkyRegion)

  private var blurred: Blurred? = null
  private var failedKey: Key? = null
  private var blurJob: Job? = null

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
        adopt(key, region, runCatching { blur(snapshot, region, params) })
      } else {
        lastState = CloudyState.Loading
        blurJob = node.coroutineScope.launch(Dispatchers.Main, CoroutineStart.UNDISPATCHED) {
          val result = runCatching {
            withContext(Dispatchers.Default) { blur(snapshot, region, params) }
          }
          adopt(key, region, result)
          blurJob = null
          node.invalidate()
        }
      }
    }
    drawBlurred()
  }

  private fun adopt(key: Key, region: SkyRegion, result: Result<Bitmap>) {
    result.onSuccess { bitmap ->
      blurred?.bitmap?.dispose()
      val next = PlatformBitmap(bitmap)
      blurred = Blurred(key, next, region)
      failedKey = null
      lastState = CloudyState.Success.Captured(next)
    }.onFailure { e ->
      // LinkageError means the native toolkit is missing or unloadable: report it, don't crash.
      if (e is CancellationException || (e !is Exception && e !is LinkageError)) throw e
      Log.e(TAG, "Background blur failed", e)
      // Remember the failed input so an unrecoverable failure is not retried on every frame.
      failedKey = key
      lastState = CloudyState.Error(e)
    }
  }

  private fun blur(
    snapshot: SkySnapshotCache.Snapshot,
    region: SkyRegion,
    params: Params,
  ): Bitmap {
    val captured = snapshot.bitmap.asAndroidBitmap()
    val source =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        captured.config == Bitmap.Config.HARDWARE
      ) {
        checkNotNull(captured.copy(Bitmap.Config.ARGB_8888, false)) {
          "HARDWARE bitmap copy failed"
        }
      } else {
        captured
      }
    val reduction = backdropReduction(params.radius)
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
        radius = backdropNativeRadius(params.radius),
        cropWidth = region.srcSize.width,
        cropHeight = region.srcSize.height,
        reduce = reduction,
      )
    }
    // The capture itself is shared with other overlays; only this call's software copy is ours to free.
    if (source !== captured) source.recycle()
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
    val reduction = backdropReduction(current.key.params.radius)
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
