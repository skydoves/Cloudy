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

import androidx.compose.animation.core.Easing
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntSize
import com.skydoves.cloudy.CloudyProgressive

/**
 * Gradient segments per fade. Gradients are linear between stops, so this is what an easing is sampled at.
 *
 * [CloudyProgressive.Edges] puts two gradients of two fades each into one shader. Skia rounds the intervals
 * of a gradient up to a power of two: 2 * 15 and the clear center fit into 32, one more segment per fade
 * takes 64, and the shader then needs more uniforms than some GPUs have. It fails to compile there and the
 * blur covers the center too.
 */
private const val FADE_SEGMENTS = 15

/**
 * The opacity mask of the blur for an overlay that covers [bounds], or `null` for a uniform blur.
 * Fading the blur out reveals the sharp backdrop, which is already on screen beneath the overlay.
 */
internal fun CloudyProgressive.fadeMask(bounds: Rect): Brush? = when (this) {
  CloudyProgressive.None -> null

  is CloudyProgressive.TopToBottom -> verticalMask(fadeStops(start, end, easing), bounds)

  // Its fade runs upwards from `start`, but gradient stops have to ascend.
  is CloudyProgressive.BottomToTop -> verticalMask(
    fadeStops(start, end, easing).asReversed(),
    bounds,
  )

  is CloudyProgressive.Edges -> {
    val stops = edgeStops(fadeDistance, easing)
    // SrcOver adds up opacities as 1 - (1 - a)(1 - b), so the clear center of one axis takes nothing
    // away from the blurred edges of the other and the corners stay smooth.
    Brush.composite(
      dstBrush = verticalMask(stops, bounds),
      srcBrush = Brush.horizontalGradient(
        *stops.toColorStops(),
        startX = bounds.left,
        endX = bounds.right,
      ),
      blendMode = BlendMode.SrcOver,
    )
  }
}

/** [fadeMask] for an overlay of [overlaySize], in the pixels of its [region], which may be only a part of it. */
internal fun CloudyProgressive.fadeMask(region: SkyRegion, overlaySize: Size): Brush? {
  val left = -region.topLeft.x / region.upscaleX
  val top = -region.topLeft.y / region.upscaleY
  return fadeMask(
    Rect(
      left = left,
      top = top,
      right = left + overlaySize.width / region.upscaleX,
      bottom = top + overlaySize.height / region.upscaleY,
    ),
  )
}

/** Positions and opacities of a blur that is full at [from] and gone at [to]. */
private fun fadeStops(from: Float, to: Float, easing: Easing): List<Pair<Float, Float>> =
  List(FADE_SEGMENTS + 1) { i ->
    val fraction = i.toFloat() / FADE_SEGMENTS
    // Easings may overshoot.
    from + (to - from) * fraction to (1f - easing.transform(fraction)).coerceIn(0f, 1f)
  }

private fun edgeStops(fadeDistance: Float, easing: Easing): List<Pair<Float, Float>> {
  if (fadeDistance == 0f) return listOf(0f to 0f, 1f to 0f)
  val start = fadeStops(0f, fadeDistance, easing)
  return start + start.asReversed().map { (position, opacity) -> 1f - position to opacity }
}

private fun verticalMask(stops: List<Pair<Float, Float>>, bounds: Rect): Brush =
  Brush.verticalGradient(*stops.toColorStops(), startY = bounds.top, endY = bounds.bottom)

private fun List<Pair<Float, Float>>.toColorStops(): Array<Pair<Float, Color>> =
  Array(size) { i -> this[i].first to Color.Black.copy(alpha = this[i].second) }

/**
 * Draws content through a [fadeMask]. The mask has to apply after the blur, which is a render effect of
 * its own layer, hence this second one.
 */
internal class FadeLayer {

  private var layer: GraphicsLayer? = null

  fun DrawScope.drawFaded(
    context: GraphicsContext,
    mask: Brush,
    size: IntSize,
    content: DrawScope.() -> Unit,
  ) {
    val masked = layer ?: context.createGraphicsLayer().also {
      it.compositingStrategy = CompositingStrategy.Offscreen
      layer = it
    }
    masked.record(size) {
      content()
      drawRect(brush = mask, blendMode = BlendMode.DstIn)
    }
    drawLayer(masked)
  }

  fun release(context: GraphicsContext) {
    layer?.let(context::releaseGraphicsLayer)
    layer = null
  }
}
