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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
  val contentBlur: Float,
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

  private class Result(val key: GlesBackdropKey, val image: ImageBitmap, val shown: Shown)

  private var result: Result? = null
  private var job: Job? = null

  /** Blits that failed since the last one that worked. */
  private var failures = 0

  /** The last request given up on, until another one works. A later one gets its own attempt. */
  private var abandoned: GlesBackdropKey? = null

  /**
   * Draws the blit-filtered backdrop for this frame: the last result, or the [recordRaw] placeholder
   * region when there is none for this size. Unless the cache matches [key] exactly, an async
   * capture + blit runs (single-slot gate, latest key wins).
   *
   * Both [recordRaw] and [recordInput] draw bitmaps, not a live layer of the sky. On screen a live layer
   * would let `captureToImage`/`PixelCopy` cycle the RenderNode graph (issue #112). As the input it comes
   * out empty once another glass captured it. The result is cached under [key], so nothing may run before
   * the bitmap shows what [key] says: it would stick until the next content change. [hasInput] tells that.
   *
   * @param blit the GLES filter transform, uniforms already recorded. It returns its input itself when
   *   the render failed; that is never cached, and retried a few times before giving up on [key].
   * @param key what this draw wants rendered.
   * @param hasInput whether [recordInput] draws the backdrop of [key]. Without it nothing new is rendered, and
   *   the caller draws again once it has one.
   * @param picture what [recordInput] draws.
   * @param placeholder what [recordRaw] shows.
   * @param recordRaw records the offset backdrop region for the on-screen placeholder (acyclic).
   * @param recordInput records the offset backdrop region for the offscreen blit input.
   * @param captureInput rasterizes the recorded blit input.
   * @param invalidate schedules a redraw when a capture completes.
   */
  fun ContentDrawScope.draw(
    context: GraphicsContext,
    scope: CoroutineScope,
    blit: suspend (ImageBitmap) -> ImageBitmap,
    key: GlesBackdropKey,
    hasInput: Boolean,
    picture: Picture?,
    placeholder: Shown,
    recordRaw: DrawScope.() -> Unit,
    recordInput: DrawScope.() -> Unit,
    captureInput: suspend (GraphicsLayer) -> ImageBitmap,
    invalidate: () -> Unit,
  ): Shown {
    val size = key.size
    val current = result?.takeIf { it.key.size == size }
    // Showing the previous result until the next one lands keeps an animated uniform, a moving node or a
    // scrolling backdrop, which changes every frame, from showing the unfiltered backdrop on every step.
    if (current != null) drawImage(current.image, dstSize = size) else recordRaw()
    val shown = current?.shown ?: placeholder
    if (!hasInput) return shown
    if (current?.key == key || abandoned == key || job?.isActive == true) return shown
    // A capture of another sky shows what the screen does, and starts nothing.
    if (DrawingReplay.isOn(drawContext.canvas)) return shown

    val layer = context.createGraphicsLayer()
    layer.record(size = size) { recordInput() }

    // toImageBitmap() runs on the node's (main) scope; blit is suspend and pins its GL round-trip to
    // GlEnv's single GL-thread dispatcher itself, so this launch needs no withContext to leave the main
    // thread — the GL work never runs here.
    job = scope.launch {
      val output = try {
        val input = captureInput(layer)
        blit(input).takeIf { it !== input }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        null // Counts as a failed blit.
      } finally {
        context.releaseGraphicsLayer(layer)
      }
      if (output != null) {
        // The version only counts refreshes. What they changed is in the picture.
        result =
          Result(key, output, Shown(picture, key.copy(contentVersion = 0L), independentForm = true))
        failures = 0
        abandoned = null
      } else {
        if (failures < MAX_RETRIES) {
          failures++
        } else {
          abandoned = key
          // Nothing will replace it, so it would show content that is long gone.
          if (result?.key?.contentVersion != key.contentVersion) result = null
        }
        // A GL timeout is usually a busy moment, so leave it some time. This also spaces out the
        // attempts of a shader that never works while its request changes every frame.
        delay(RETRY_DELAY_MS * failures)
      }
      invalidate()
    }
    return shown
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
