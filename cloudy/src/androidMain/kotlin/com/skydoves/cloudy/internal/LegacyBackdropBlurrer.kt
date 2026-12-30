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
import android.graphics.BitmapShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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

  private class Blurred(
    /** The version in it only counts recordings: one that shows the same outdates nothing. */
    var key: Key,
    val bitmap: PlatformBitmap,
    val region: SkyRegion,
    val picture: Picture?,
  ) {
    /** Whether the app has [bitmap], which it may keep. */
    var isReported = false

    fun release() {
      if (!isReported) bitmap.dispose()
    }
  }

  private var blurred: Blurred? = null
  private var failedKey: Key? = null
  private var blurJob: Job? = null

  var lastState: CloudyState = CloudyState.Idle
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
  ): Shown {
    if (size.width < 1f || size.height < 1f) return Shown.Nothing
    val offset = node.sampleOffset()
    val visible = visibleSky(offset, layer.size, size)
    if (visible.isEmpty) {
      if (!DrawingReplay.isOn(drawContext.canvas)) dispose()
      return Shown.Nothing
    }
    // A capture of another sky shows what the screen does, and starts nothing.
    if (!needsCapture || DrawingReplay.isOn(drawContext.canvas)) {
      return drawBlurred(visible)
    }

    val snapshot =
      with(sky.snapshots) { obtain(layer, sky.observeRecordedVersion(), CAPTURE_SCALE) }
    if (snapshot == null || !node.shownContent.accept(sky, snapshot)) {
      // No usable capture yet (API < 28 captures asynchronously, and a capture at this scale can be gone while
      // the last blur ran): the last blur stays until it lands.
      val error = sky.snapshots.error
      if (error != null) Log.e(TAG, "Failed to capture layer as bitmap", error)
      lastState = if (error != null) CloudyState.Error(error) else CloudyState.Loading
      return drawBlurred(visible)
    }

    val params = Params(radius, progressive, offset, size)
    val key = Key(snapshot.version, params)
    val current = blurred
    if (key == current?.key) {
      // Back to the input on screen after another one failed.
      failedKey = null
      if (lastState !is CloudyState.Success) {
        lastState = CloudyState.Success.Captured(current.bitmap)
      }
    } else if (current != null && key.params == current.key.params && current.picture != null &&
      snapshot.picture == current.picture
    ) {
      current.key = key
      if (lastState !is CloudyState.Success) {
        lastState = CloudyState.Success.Captured(current.bitmap)
      }
    } else if (key != failedKey) {
      val region = skyRegion(
        IntSize(snapshot.bitmap.width, snapshot.bitmap.height),
        snapshot.skySize,
        offset,
        size,
        extendEdges = true,
      )
      if (blurred == null) {
        adopt(key, region, snapshot.picture, runCatching { blur(snapshot, region, params) })
      } else {
        lastState = CloudyState.Loading
        blurJob = node.coroutineScope.launch(Dispatchers.Main, CoroutineStart.UNDISPATCHED) {
          val result = runCatching { blurOnWorker { blur(snapshot, region, params) } }
          adopt(key, region, snapshot.picture, result)
          blurJob = null
          node.invalidate()
        }
      }
    }
    return drawBlurred(visible)
  }

  private fun adopt(key: Key, region: SkyRegion, picture: Picture?, result: Result<Bitmap>) {
    result.onSuccess { bitmap ->
      blurred?.release()
      val next = PlatformBitmap(bitmap)
      blurred = Blurred(key, next, region, picture)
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
    if (delayForTests > 0) Thread.sleep(delayForTests)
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
    return try {
      val reduction = cpuBlurReduction(params.radius)
      Bitmap.createBitmap(
        (region.srcSize.width + reduction - 1) / reduction,
        (region.srcSize.height + reduction - 1) / reduction,
        Bitmap.Config.ARGB_8888,
      ).recycleOnFailure { output ->
        val input = source.extendIfNeeded(region)
        val success = try {
          trace("Cloudy.backgroundBlur") {
            RenderScriptToolkit.backgroundBlur(
              srcBitmap = input,
              dstBitmap = output,
              cropX = if (input === source) region.srcOffset.x else 0,
              cropY = if (input === source) region.srcOffset.y else 0,
              radius = cpuBlurRadius(params.radius, CAPTURE_SCALE),
              cropWidth = region.srcSize.width,
              cropHeight = region.srcSize.height,
              reduce = reduction,
            )
          }
        } finally {
          if (input !== source) input.recycle()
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
      }
    } finally {
      if (source !== captured) source.recycle()
    }
  }

  /** Draws the last blur. Before the first one, the backdrop behind the node shows as it is. */
  private fun ContentDrawScope.drawBlurred(visible: Rect): Shown {
    val current = blurred ?: return Shown.Nothing
    val image = current.bitmap.bitmap.asImageBitmap()
    val reduction = cpuBlurReduction(current.key.params.radius)
    val region = current.region.srcSize
    clipRect(visible.left, visible.top, visible.right, visible.bottom) {
      placeRegion(current.region) {
        // The last row and column may stand for pixels past the region. Fitting the image into the region
        // instead would shift the backdrop.
        clipRect(right = region.width.toFloat(), bottom = region.height.toFloat()) {
          drawImage(image, dstSize = IntSize(image.width * reduction, image.height * reduction))
        }
      }
    }
    return Shown(current.picture, current.key.params)
  }

  /** The app got [bitmap]. */
  fun onReported(bitmap: PlatformBitmap) {
    blurred?.let { if (it.bitmap === bitmap) it.isReported = true }
  }

  fun dispose() {
    blurJob?.cancel()
    blurJob = null
    blurred?.release()
    blurred = null
    failedKey = null
    lastState = CloudyState.Idle
  }

  internal companion object {
    /** Makes a blur as slow as on a slow device, in milliseconds. */
    @Volatile
    var delayForTests = 0L
  }
}

private fun Bitmap.extendIfNeeded(region: SkyRegion): Bitmap {
  val (x, y) = region.srcOffset
  val (w, h) = region.srcSize
  if (x >= 0 && y >= 0 && x + w <= width && y + h <= height) return this
  return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).recycleOnFailure { extended ->
    val paint = android.graphics.Paint().apply {
      shader = BitmapShader(this@extendIfNeeded, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }
    android.graphics.Canvas(extended).apply {
      translate(-x.toFloat(), -y.toFloat())
      drawPaint(paint)
    }
  }
}

// Cancellation can discard a completed bitmap on the way back to the caller.
internal suspend fun blurOnWorker(blur: () -> Bitmap): Bitmap {
  var pending: Bitmap? = null
  try {
    return withContext(Dispatchers.Default) { blur().also { pending = it } }
  } catch (failure: Throwable) {
    pending?.recycle()
    throw failure
  }
}

internal inline fun Bitmap.recycleOnFailure(fill: (Bitmap) -> Unit): Bitmap {
  try {
    fill(this)
    return this
  } catch (failure: Throwable) {
    recycle()
    throw failure
  }
}
