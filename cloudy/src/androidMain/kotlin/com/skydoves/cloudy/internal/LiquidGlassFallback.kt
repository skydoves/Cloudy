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

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalInspectionMode
import com.skydoves.cloudy.LiquidGlassParams
import kotlin.math.abs

private val RimColor = Color.White.copy(alpha = 0.1f)

/**
 * `Modifier.liquidGlass` below API 33: magnifies the content in the lens and approximates the colors,
 * the tint and the rim. Refraction needs RuntimeShader.
 */
internal data class LiquidGlassFallbackElement(private val params: LiquidGlassParams) :
  ModifierNodeElement<LiquidGlassFallbackNode>() {

  override fun create(): LiquidGlassFallbackNode = LiquidGlassFallbackNode(params)

  override fun update(node: LiquidGlassFallbackNode) = node.update(params)

  override fun InspectorInfo.inspectableProperties() {
    name = "liquidGlass"
    properties["params"] = params
  }
}

internal class LiquidGlassFallbackNode(private var params: LiquidGlassParams) :
  Modifier.Node(),
  DrawModifierNode,
  CompositionLocalConsumerModifierNode {

  private var contentLayer: GraphicsLayer? = null
  private var lensPath: Path? = null
  private var lensPathBounds: Rect? = null
  private var lensPathCorner: Float = -1f

  fun update(params: LiquidGlassParams) {
    this.params = params
    // No layer when callers opt out of magnification.
    if (params.zoom == 1f) releaseContentLayer()
  }

  override fun onDetach() = releaseContentLayer()

  private fun releaseContentLayer() {
    val layer = contentLayer ?: return
    contentLayer = null
    requireGraphicsContext().releaseGraphicsLayer(layer)
  }

  /** The outline of the lens, rebuilt only when a value or the density moved it. */
  private fun lensPath(bounds: Rect, corner: Float): Path {
    lensPath?.let { if (bounds == lensPathBounds && corner == lensPathCorner) return it }
    return Path().also {
      it.addRoundRect(RoundRect(bounds, CornerRadius(corner)))
      lensPath = it
      lensPathBounds = bounds
      lensPathCorner = corner
    }
  }

  override fun ContentDrawScope.draw() {
    if (currentValueOf(LocalInspectionMode)) {
      drawContent()
      return
    }

    val lensCenter = params.lensCenter
    val lensSize = params.lensSize.toSize()
    val lensTopLeft =
      Offset(lensCenter.x - lensSize.width / 2f, lensCenter.y - lensSize.height / 2f)
    val corner = params.cornerRadius.toPx().coerceAtMost(lensSize.minDimension / 2f)
    val path = lensPath(Rect(lensTopLeft, lensSize), corner)

    if (params.zoom == 1f) {
      drawContent()
    } else {
      val layer = contentLayer
        ?: requireGraphicsContext().createGraphicsLayer().also { contentLayer = it }
      // Record once, replay disjoint regions: drawing a scaled copy over the original would
      // double-composite translucent content and leave unscaled pixels visible through it.
      layer.record { this@draw.drawContent() }
      clipPath(path, clipOp = ClipOp.Difference) {
        drawLayer(layer)
      }
      // The lens ends at the node, so what the content draws outside of it stays as it is.
      clipRect(clipOp = ClipOp.Difference) {
        clipPath(path) { drawLayer(layer) }
      }
      clipRect {
        clipPath(path) {
          scale(scale = params.zoom, pivot = lensCenter) {
            drawLayer(layer)
          }
        }
      }
    }

    clipRect { drawColorsAndRim(path, lensTopLeft, lensSize) }
  }

  private fun DrawScope.drawColorsAndRim(path: Path, lensTopLeft: Offset, lensSize: Size) {
    // Approximation only: without a shader we can't re-render content through a color filter, so
    // simulate it with an overlay. Absolute deviation from 1.0 handles over/under in both cases.
    val saturationDelta = abs(1f - params.saturation).coerceIn(0f, 1f)
    val contrastDelta = abs(1f - params.contrast).coerceIn(0f, 1f)
    val overlayAlpha = 0.3f * (saturationDelta + contrastDelta)
    if (overlayAlpha > 0f) {
      clipPath(path) {
        drawRect(Color.Gray.copy(alpha = overlayAlpha.coerceIn(0f, 0.5f)), lensTopLeft, lensSize)
      }
    }

    if (params.tint.alpha > 0f) {
      clipPath(path) {
        drawRect(params.tint, lensTopLeft, lensSize)
      }
    }

    val rimWidth = params.rimWidth.toPx()
    if (rimWidth > 0f) {
      drawPath(path, RimColor, style = Stroke(width = rimWidth))
    }
  }
}
