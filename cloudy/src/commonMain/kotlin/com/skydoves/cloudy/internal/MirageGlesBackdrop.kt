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
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What a result was rendered from.
 *
 * @property contentVersion the backdrop's discrete-change counter.
 * @property size the node size the result covers.
 * @property offset the node's place in the backdrop.
 * @property density what a density-dependent shader was given.
 * @property program the shader program that ran.
 * @property uniforms the values it ran with, see [uniformValues].
 */
internal data class GlesBackdropKey(
  val contentVersion: Long,
  val size: IntSize,
  val offset: Offset,
  val density: Float,
  val program: MirageBackendProgram,
  val uniforms: List<Any?>,
)

/**
 * Runs a single [FilterApplication.Blit] filter over a backdrop region asynchronously. The Blit path
 * (the Android GLES band) cannot be a synchronous `RenderEffect`, and `GraphicsLayer.toImageBitmap()`
 * is `suspend`, so the transform happens off the draw pass: record the region, capture it, run the
 * blit, cache the result, redraw. It mirrors the legacy backdrop-blur shape but is dialect-agnostic —
 * every type here is common Compose; the platform GL work lives entirely inside the [Blit] closure.
 *
 * ## Scope: backdrop only, single stage
 * Keyed on everything that shapes the result, see [GlesBackdropKey]. A self-lit node has no discrete content
 * version to put in it, so it stays a no-op. One stage renders (the common backdrop-material case); extra Blit stages are ignored.
 *
 * Held by the backdrop node, released on detach ([release]).
 */
internal class MirageGlesBackdrop {

  /** [input] is what [image] was made from, see [samePixels]. */
  private class Result(val key: GlesBackdropKey, val image: ImageBitmap, val input: ImageBitmap?)

  private var result: Result? = null
  private var job: Job? = null

  /** Whether a draw wanted something else than the running [job] makes, and still has to get it. */
  private var outrun = false
  private var jobKey: GlesBackdropKey? = null

  /** Blits that failed since the last one that worked. */
  private var failures = 0

  /** The last request given up on, until another one works. A later one gets its own attempt. */
  private var abandoned: GlesBackdropKey? = null

  /**
   * Draws the blit-filtered backdrop for this frame: the last result, or the [recordRaw] placeholder
   * region when there is none for this size. Unless the cache matches [key] exactly, an async
   * capture + blit runs (single-slot gate, latest key wins).
   *
   * Two sources by design: [recordRaw] is drawn on-screen, so it must be acyclic (a snapshot bitmap, not
   * a live `drawLayer` of the sky) or `captureToImage`/`PixelCopy` cycles the RenderNode graph (issue
   * #112). [recordInput] is recorded into an offscreen layer that is captured to a bitmap and released
   * within this call — never reachable from the on-screen tree, so it stays a live `drawLayer` to keep
   * the blit input the freshest possible backdrop pixels (a version-keyed cache must not blit a stale or
   * not-yet-ready snapshot, which would stick until the next content change).
   *
   * @param blit the GLES filter transform, uniforms already recorded. It returns its input itself when
   *   the render failed; that is never cached, and retried a few times before giving up on [key].
   * @param key what this draw wants rendered.
   * @param recordRaw records the offset backdrop region for the on-screen placeholder (acyclic).
   * @param recordInput records the offset backdrop region for the offscreen blit input (may be live).
   * @param captureInput rasterizes the recorded blit input.
   * @param invalidate schedules a redraw when a capture completes.
   */
  fun ContentDrawScope.draw(
    context: GraphicsContext,
    scope: CoroutineScope,
    blit: suspend (ImageBitmap) -> ImageBitmap,
    key: GlesBackdropKey,
    recordRaw: DrawScope.() -> Unit,
    recordInput: DrawScope.() -> Unit,
    captureInput: suspend (GraphicsLayer) -> ImageBitmap,
    invalidate: () -> Unit,
  ) {
    val size = key.size
    val current = result?.takeIf { it.key.size == size }
    // Showing the previous result until the next one lands keeps an animated uniform, a moving node or a
    // scrolling backdrop, which changes every frame, from showing the unfiltered backdrop on every step.
    if (current != null) drawImage(current.image, dstSize = size) else recordRaw()
    if (job?.isActive == true) {
      if (jobKey != key) outrun = true
      return
    }
    if (current?.key == key || abandoned == key) return

    val layer = context.createGraphicsLayer()
    layer.record(size = size) { recordInput() }

    // toImageBitmap() runs on the node's (main) scope; blit is suspend and pins its GL round-trip to
    // GlEnv's single GL-thread dispatcher itself, so this launch needs no withContext to leave the main
    // thread — the GL work never runs here.
    jobKey = key
    outrun = false
    job = scope.launch {
      val source: ImageBitmap?
      val output = try {
        val input = captureInput(layer)
        val shown = result?.takeIf { it.key.copy(contentVersion = key.contentVersion) == key }
        source = withContext(Dispatchers.Default) { input.readable() }
        if (shown != null && withContext(Dispatchers.Default) { samePixels(source, shown.input) }) {
          // Redrawing for a result that shows nothing new could lead to the next capture.
          result = Result(key, shown.image, shown.input)
          if (outrun) invalidate()
          return@launch
        }
        blit(input).takeIf { it !== input }
      } finally {
        context.releaseGraphicsLayer(layer)
      }
      var hopeless = false
      if (output != null) {
        result = Result(key, output, source)
        failures = 0
        abandoned = null
      } else {
        if (failures < MAX_RETRIES) {
          failures++
        } else {
          // Only the content changed since this was given up on, and there is nothing left to take away.
          hopeless = result == null && abandoned?.copy(contentVersion = key.contentVersion) == key
          abandoned = key
          // Nothing will replace it, so it would show content that is long gone.
          if (result?.key?.contentVersion != key.contentVersion) result = null
        }
        // A GL timeout is usually a busy moment, so leave it some time. This also spaces out the
        // attempts of a shader that never works while its request changes every frame.
        delay(RETRY_DELAY_MS * failures)
      }
      // A redraw could lead to the next capture, and so to the next failure.
      if (!hopeless || outrun) invalidate()
    }
  }

  fun release() {
    job?.cancel()
    job = null
    result = null
    failures = 0
    abandoned = null
  }

  private companion object {
    const val MAX_RETRIES = 3
    const val RETRY_DELAY_MS = 100L
  }
}
