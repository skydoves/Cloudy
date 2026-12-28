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
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.node.traverseDescendants
import com.skydoves.cloudy.Sky

internal object SkyRecorderKey

/** The node behind `Modifier.sky`, findable from the overlays below it. */
internal interface SkyRecorderNode : TraversableNode {
  val recordedSky: Sky

  /** The canvas this recorder last drew its own content into. */
  val contentCanvas: Canvas?

  /** Called before the frame in which the content shows a result that took longer than its frame. */
  fun onLateResult()

  override val traverseKey: Any get() = SkyRecorderKey
}

private fun EffectNode.recordersAround(): List<SkyRecorderNode> = buildList {
  traverseAncestors(SkyRecorderKey) { add(it as SkyRecorderNode) }
}

/**
 * Reports a late result of this node to the skies around it. Nothing else shows them that their content
 * changed.
 *
 * A sky whose refresh causes the next late result of this node is left out, or a still screen would never
 * stop drawing. All glasses of such a sky keep the older picture of this node, until the sky is refreshed for
 * another reason.
 */
internal fun EffectNode.tellSkiesAboutLateResult() {
  val sources = buildSet {
    val own = sky
    if (own != null) {
      add(own)
    } else {
      // The result shows the content, with the glasses in it.
      traverseDescendants(EffectNode.TraverseKey) {
        (it as EffectNode).sky?.let(::add)
        TraversableNode.Companion.TraverseDescendantsAction.ContinueTraversal
      }
    }
  }
  for (recorder in recordersAround()) {
    if (!recorder.recordedSky.refreshReaches(sources)) recorder.onLateResult()
  }
}

/** Whether a refresh of this sky leads to one of [skies], through the glasses that it redraws. */
private fun Sky.refreshReaches(skies: Set<Sky>): Boolean {
  val seen = mutableSetOf(this)
  val open = ArrayDeque(seen)
  while (open.isNotEmpty()) {
    val sky = open.removeFirst()
    if (sky in skies) return true
    for (glass in sky.overlayNodes) {
      for (recorder in glass.recordersAround()) {
        if (seen.add(recorder.recordedSky)) open += recorder.recordedSky
      }
    }
  }
  return false
}

/** Where an overlay sits relative to the sky it samples, as seen by its current draw. */
internal enum class OverlayPlacement {
  /** Inside no sky: never part of a capture. */
  Outside,

  /** Inside its own sky with no layer in between: the capture runs its draw, which draws nothing. */
  Inline,

  /**
   * Inside its own sky below another layer (`clip`, `graphicsLayer`, a lazy item, ...). The capture
   * embeds that layer by reference, so whatever the overlay draws there is part of the capture.
   */
  Layered,

  /** Inside some other sky, whose capture can reach this overlay. */
  Foreign,
}

/** Whether [node] sits inside a sky other than this one. */
internal fun Sky.isForeignTo(node: EffectNode): Boolean {
  var foreign = false
  node.traverseAncestors(SkyRecorderKey) {
    if ((it as SkyRecorderNode).recordedSky !== this) foreign = true
    !foreign
  }
  return foreign
}

/** Whether the content of this node holds a glass whose sky is recording right now. */
internal fun EffectNode.holdsGlassOfRecordingSky(): Boolean {
  var holds = false
  traverseDescendants(EffectNode.TraverseKey) {
    if ((it as EffectNode).sky?.isCapturing == true) holds = true
    if (holds) {
      TraversableNode.Companion.TraverseDescendantsAction.CancelTraversal
    } else {
      TraversableNode.Companion.TraverseDescendantsAction.ContinueTraversal
    }
  }
  return holds
}

/**
 * Compose hands a node its parent's canvas unless a layer sits in between, so sharing the recorder's
 * [canvas] tells [OverlayPlacement.Inline] from [OverlayPlacement.Layered].
 */
internal fun Sky.placementOf(node: EffectNode, canvas: Canvas): OverlayPlacement {
  val recorder = recorder as? SkyRecorderNode ?: return OverlayPlacement.Foreign
  var inOwnSky = false
  var inOtherSky = false
  node.traverseAncestors(SkyRecorderKey) {
    if ((it as SkyRecorderNode).recordedSky === this) inOwnSky = true else inOtherSky = true
    true
  }
  return when {
    inOwnSky && canvas !== recorder.contentCanvas -> OverlayPlacement.Layered
    inOtherSky -> OverlayPlacement.Foreign
    inOwnSky -> OverlayPlacement.Inline
    else -> OverlayPlacement.Outside
  }
}
