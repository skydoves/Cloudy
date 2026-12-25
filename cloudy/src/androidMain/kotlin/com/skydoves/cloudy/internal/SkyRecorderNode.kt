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

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.requireView
import androidx.compose.ui.node.traverseAncestors
import com.skydoves.cloudy.Sky

internal object SkyRecorderKey

/** The node behind `Modifier.sky`, findable from the overlays below it. */
internal interface SkyRecorderNode : TraversableNode {
  val recordedSky: Sky

  /** The canvas this recorder last drew its own content into. */
  val contentCanvas: Canvas?

  override val traverseKey: Any get() = SkyRecorderKey
}

/**
 * Whether [node], drawing into [canvas], may reference the live sky layer instead of its pixels: only
 * when the sky layer cannot reach the overlay's own layers, so the reference closes no #112 cycle.
 *
 * - An overlay outside every sky is never part of a capture.
 * - An overlay inside its own sky is reachable only through a layer in between, which the capture embeds
 *   by reference. Compose hands a node its parent's canvas unless there is such a layer, so sharing the
 *   recorder's canvas proves the capture ran this overlay's draw inline, where it draws nothing.
 * - Inside another sky the cycle can close across the two, so that always samples pixels.
 *
 * A hardware layer belongs to one window's renderer, so an overlay in a popup or dialog also samples
 * pixels.
 */
internal fun Sky.canSampleLive(node: EffectNode, canvas: Canvas): Boolean {
  val recorder = recorder as? SkyRecorderNode ?: return false
  if (!recorder.node.isAttached || recorder.requireView() !== node.requireView()) return false
  var inOwnSky = false
  var inOtherSky = false
  node.traverseAncestors(SkyRecorderKey) {
    if ((it as SkyRecorderNode).recordedSky === this) inOwnSky = true else inOtherSky = true
    !inOtherSky
  }
  return !inOtherSky && (!inOwnSky || canvas === recorder.contentCanvas)
}
