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

import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.skydoves.cloudy.CloudyState

/**
 * The effect that an [EffectNode] applies to its stage-0 pixels. [EffectNode] owns the pipeline, clock,
 * layer pool, positioning, and post-processing; an [Effect] owns *the draw* — how the resolved source
 * pixels become the final look. [MirageEffect] runs the shader filter/overlay pipeline; BlurStrategy
 * runs the platform blur (GPU render effect, or the CPU legacy / scrim fallback below API 31).
 *
 * It is handed the [EffectNode] directly rather than through a narrower seam because the draw needs the
 * node's `stages` / `chain` / resolved time, and Compose's `invalidateDraw()` /
 * `requireGraphicsContext()` are extension functions on the node — not reachable through an interface.
 */
internal interface Effect {

  /**
   * Draws the effect. [recordSource] records the stage-0 input (the node's own content for a content
   * source, or the offset backdrop region when the node has a sky); the [Effect] runs the
   * pipeline against it.
   *
   * Returns what it put on the screen, or `null` when that was [recordSource] itself. The skies around the node
   * follow this and nothing else, so it has to be what was drawn, not what is wanted.
   */
  fun ContentDrawScope.draw(node: EffectNode, recordSource: DrawScope.() -> Unit): Shown?

  /**
   * The scale of the sky capture that the next [draw] asks for, or `null` when it asks for none. Lets the
   * recorder capture before the content is on screen, see [SkySnapshotCache.captureRequested].
   */
  fun captureScale(node: EffectNode): Int? = null

  /** Whether [draw] shows captures of the sky, also while it needs no new one. */
  fun samplesCaptures(node: EffectNode): Boolean = captureScale(node) != null

  /** What the content of the node shows at the moment. Only asked for when [holdsContent]. */
  fun contentShown(node: EffectNode): Shown? = null

  /** Whether the content of the node only shows as a blur of its own picture, see [PictureHolder]. */
  fun holdsContent(node: EffectNode): Boolean = false

  /** Whether the content itself is not drawn at the moment, because a blur stands in for it. */
  val hidesContent: Boolean get() = false

  /** An overlay inside the content shows another picture. Only reported when [holdsContent]. */
  fun onPictureInside(node: EffectNode) {}

  /** Releases effect-owned caches (blur layer/effect, legacy bitmap machines). Called on detach and structural update. */
  fun detach(node: EffectNode) {}

  /**
   * Scrim-tier pre-check: when true, the node draws [drawScrim] then its own content behind, instead of
   * running [draw]. Only the API < 31 scrim fallback returns true.
   */
  fun shouldDrawContentBehind(node: EffectNode): Boolean = false

  /**
   * Draws the scrim over the [recordSource] region. Only called when [shouldDrawContentBehind] is true. Returns
   * the same as [draw].
   */
  fun ContentDrawScope.drawScrim(node: EffectNode, recordSource: DrawScope.() -> Unit): Shown? =
    null

  /** The content below the node drew. Only reported below a [contentProbe]. */
  fun onContentDrawn() {}

  /** The [CloudyState] this effect is in after the last draw, relayed by the node (deduped). Null = no state to report. */
  fun currentState(node: EffectNode): CloudyState? = null

  /** The app gets [state], so a bitmap in it is the app's to keep: the effect must not recycle it. */
  fun onStateReported(state: CloudyState) {}
}

/**
 * Creates the [Effect] of one [EffectNode]. Equality decides when the node replaces its effect: equal
 * factories keep the effect with its caches, so whatever configures an effect belongs in its factory,
 * and whatever may change per frame does not.
 */
internal interface EffectFactory {
  fun create(): Effect
}
