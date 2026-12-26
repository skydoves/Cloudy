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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import com.skydoves.cloudy.LiquidGlassParams

/** Puts the content in a layer that is drawn through the glass shader. */
internal data class LiquidGlassLayerElement(private val params: LiquidGlassParams) :
  ModifierNodeElement<LiquidGlassLayerNode>() {

  override fun create(): LiquidGlassLayerNode = LiquidGlassLayerNode(params)

  override fun update(node: LiquidGlassLayerNode) {
    node.params = params
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "liquidGlass"
    properties["params"] = params
  }
}

internal class LiquidGlassLayerNode(params: LiquidGlassParams) :
  Modifier.Node(),
  LayoutModifierNode,
  CompositionLocalConsumerModifierNode {

  /** Snapshot state read by the layer block alone, so a moving lens needs no layout pass. */
  var params by mutableStateOf(params)

  override val shouldAutoInvalidate: Boolean get() = false

  private val layerBlock: GraphicsLayerScope.() -> Unit = {
    if (size.width > 0 && size.height > 0) {
      renderEffect = liquidGlassRenderEffect(
        params = this@LiquidGlassLayerNode.params,
        size = size,
        density = this,
        inspecting = currentValueOf(LocalInspectionMode),
      )
      clip = renderEffect != null && contentRenderEffectNeedsClip
    }
  }

  override fun MeasureScope.measure(
    measurable: Measurable,
    constraints: Constraints,
  ): MeasureResult {
    val placeable = measurable.measure(constraints)
    return layout(placeable.width, placeable.height) {
      placeable.placeWithLayer(0, 0, layerBlock = layerBlock)
    }
  }
}

/** The glass over a layer of [size], or null where the shader cannot run. */
internal expect fun liquidGlassRenderEffect(
  params: LiquidGlassParams,
  size: Size,
  density: Density,
  inspecting: Boolean,
): RenderEffect?
