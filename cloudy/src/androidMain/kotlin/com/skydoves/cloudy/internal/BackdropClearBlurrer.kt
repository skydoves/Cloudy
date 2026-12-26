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

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.requireView
import androidx.compose.ui.unit.IntOffset
import com.skydoves.cloudy.CloudyProgressive
import com.skydoves.cloudy.CloudyState
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.Sky
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect

private const val TAG = "BackdropClearBlur"

/**
 * API 31+ backdrop GPU blur. Samples a live texture of the sky where [canSampleLive] proves that safe,
 * and the sky's shared capture elsewhere (see [SkySnapshotCache] for the cycle that needs pixels). Also draws the un-blurred region for radius 0 and the scrim tier.
 *
 * The blur runs in the capture's own (downscaled) pixels and only the final draw scales up. HWUI
 * applies a layer's `RenderEffect` in layer space and then draws the result through the canvas matrix
 * with linear filtering, so a 1/4 scale layer blurs 1/16 of the pixels with a 1/4 radius.
 */
internal class BackdropClearBlurrer(private val shownContent: ShownContent) {

  private var blurLayer: GraphicsLayer? = null
  private var maskLayer: GraphicsLayer? = null
  private var cachedBlurEffect: ComposeRenderEffect? = null
  private var cachedBlurRadius: Float = -1f

  var lastState: CloudyState = CloudyState.Nothing
    private set

  fun ContentDrawScope.draw(
    node: EffectNode,
    sky: Sky,
    layer: GraphicsLayer,
    radius: Int,
    progressive: CloudyProgressive,
  ) {
    if (size.width < 1f || size.height < 1f) return

    val scale = captureScaleFor(radius)
    val offset = node.sampleOffset()
    val canBlur = radius > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val live = if (canBlur && sky.canSampleLive(node, drawContext.canvas)) {
      with(sky.snapshots) { obtainLive(layer, sky.contentVersion, scale) }
    } else {
      null
    }
    val region: SkyRegion
    val drawRegion: DrawScope.() -> Unit
    if (live != null) {
      region = skyRegion(live.size, layer.size, offset, size)
      drawRegion = {
        translate(-region.srcOffset.x.toFloat(), -region.srcOffset.y.toFloat()) { drawLayer(live) }
      }
    } else {
      val snapshot = with(sky.snapshots) { obtain(layer, sky.contentVersion, scale) }
      if (snapshot == null || !shownContent.accept(sky, snapshot)) {
        // Nothing usable captured yet: draw nothing, the blur appears when the first capture lands.
        val error = sky.snapshots.error
        if (error != null) Log.e(TAG, "Failed to capture backdrop layer", error)
        lastState = if (error != null) CloudyState.Error(error) else CloudyState.Loading
        return
      }
      region = snapshot.regionFor(offset, size)
      drawRegion = {
        drawImage(
          image = snapshot.bitmap,
          srcOffset = region.srcOffset,
          srcSize = region.srcSize,
          dstOffset = IntOffset.Zero,
          dstSize = region.srcSize,
        )
      }
    }

    if (radius <= 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
      placeRegion(region, drawRegion)
    } else {
      val blurred =
        blurLayer ?: node.graphicsContext().createGraphicsLayer().also { blurLayer = it }
      blurred.record(region.srcSize, drawRegion)
      val effect = blurEffect(downscaledBlurRadius(radius.toFloat(), region.upscaleX))
      if (blurred.renderEffect != effect) blurred.renderEffect = effect

      val mask = progressive.fadeMask(region, size.height)
      if (mask == null) {
        placeRegion(region) { drawLayer(blurred) }
      } else {
        // Fading the blur out reveals the sharp content already on screen beneath the overlay, which is
        // what the API < 31 path does too. The mask has to apply after the blur, hence its own layer.
        val masked = maskLayer ?: node.graphicsContext().createGraphicsLayer().also {
          it.compositingStrategy = CompositingStrategy.Offscreen
          maskLayer = it
        }
        masked.record(region.srcSize) {
          drawLayer(blurred)
          drawRect(brush = mask, blendMode = BlendMode.DstIn)
        }
        placeRegion(region) { drawLayer(masked) }
      }
    }
    lastState = CloudyState.Success.Applied
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun blurEffect(radius: Float): ComposeRenderEffect {
    cachedBlurEffect?.let { if (cachedBlurRadius == radius) return it }
    return RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
      .asComposeRenderEffect()
      .also {
        cachedBlurEffect = it
        cachedBlurRadius = radius
      }
  }

  fun dispose(node: EffectNode) {
    blurLayer?.let { node.graphicsContext().releaseGraphicsLayer(it) }
    blurLayer = null
    maskLayer?.let { node.graphicsContext().releaseGraphicsLayer(it) }
    maskLayer = null
    cachedBlurEffect = null
    cachedBlurRadius = -1f
  }
}

private const val BLUR_SIGMA_SCALE = 0.57735f

/**
 * The radius that yields [radius]'s blur when it runs on pixels [scale] times larger. HWUI derives
 * `sigma = 0.57735 * radius + 0.5` (libs/hwui/utils/Blur.cpp); sigma is what scales linearly, so
 * dividing the radius itself would over-blur by the constant term.
 */
internal fun downscaledBlurRadius(radius: Float, scale: Float): Float =
  (((BLUR_SIGMA_SCALE * radius + 0.5f) / scale - 0.5f) / BLUR_SIGMA_SCALE).coerceAtLeast(0f)

/**
 * The opacity mask of the blur in the pixels of [region], or `null` for a uniform blur. The fade spans
 * the whole overlay, of which [region] may cover only the part inside the sky.
 */
internal fun CloudyProgressive.fadeMask(region: SkyRegion, overlayHeight: Float): Brush? {
  val top = -region.topLeft.y / region.upscaleY
  return Brush.verticalGradient(
    colorStops = fadeStops() ?: return null,
    startY = top,
    endY = top + overlayHeight / region.upscaleY,
  )
}

/** Opacity of the blur from the overlay's top to its bottom, or `null` for a uniform blur. */
private fun CloudyProgressive.fadeStops(): Array<Pair<Float, Color>>? = when (this) {
  CloudyProgressive.None -> null

  is CloudyProgressive.TopToBottom -> arrayOf(start to Color.Black, end to Color.Transparent)

  is CloudyProgressive.BottomToTop -> arrayOf(end to Color.Transparent, start to Color.Black)

  is CloudyProgressive.Edges -> arrayOf(
    0f to Color.Transparent,
    fadeDistance to Color.Black,
    1f - fadeDistance to Color.Black,
    1f to Color.Transparent,
  )
}

/**
 * Whether [node], drawing into [canvas], may reference the live sky layer instead of its pixels: only
 * when the sky layer cannot reach the overlay's own layers, so the reference closes no #112 cycle.
 *
 * A layered overlay has to be hidden while the sky is rasterized, which a live reference cannot do, so
 * one of them sends the whole sky through the capture. A hardware layer belongs to one window's
 * renderer, so an overlay in a popup or dialog also samples pixels.
 */
internal fun Sky.canSampleLive(node: EffectNode, canvas: Canvas): Boolean {
  val recorder = recorder ?: return false
  if (snapshots.hasLayeredOverlays || !recorder.node.isAttached) return false
  if (recorder.requireView() !== node.requireView()) return false
  val placement = placementOf(node, canvas)
  return placement == OverlayPlacement.Outside || placement == OverlayPlacement.Inline
}
