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
@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy.internal

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import com.skydoves.cloudy.BlurFallback
import com.skydoves.cloudy.CloudyState
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.overlayColor
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect

/** One object, because errors with different exceptions differ, and each draw would report a new state. */
private val NoBackdrop = CloudyState.Error(RuntimeException("Background layer not available"))

/**
 * Android blur strategy for both the content-source foreground and the backdrop. Resolves a [BlurTier]
 * each draw:
 *
 *  - [BlurTier.Gpu] (API 31+): a single reusable [GraphicsLayer] + a [RenderEffect] cached on the
 *    radius — the former `drawWithRenderEffect` (bg) and `CloudyRenderEffectStrategy` (fg), unified.
 *  - [BlurTier.Cpu] (API < 31 + [BlurFallback.CpuBlur]): delegates to the extracted legacy CPU blurrers,
 *    which self-capture and run asynchronously; the spine's layer pool is bypassed.
 *  - [BlurTier.Scrim] (API < 31 + [BlurFallback.ColorOverlay], backdrop only): a scrim, via
 *    [shouldDrawContentBehind] + [drawScrim].
 *
 * A backdrop with radius 0 is drawn as is on every tier, with neither a CPU blur nor a scrim.
 *
 * Radius/progressive are read from the node's [Stage.PlatformFilter] at draw time so a radius change
 * re-keys the cached effect on the cheap update path. [tint] is for the Scrim path
 * only (the Gpu/Cpu tint is the node's [PostProcess]); [fallback] is always [BlurFallback.CpuBlur] for the
 * foreground (fg has no Scrim tier — it always has a CPU path below API 31).
 */
internal class BlurStrategy(private val fallback: BlurFallback, private val tint: Color) :
  Effect {

  // Gpu cache (draw-time radius key).
  private var blurLayer: GraphicsLayer? = null
  private var cachedBlurEffect: ComposeRenderEffect? = null
  private var cachedBlurRadius: Float = -1f

  private val legacyForeground = LegacyForegroundBlurrer()
  private val legacyBackdrop = LegacyBackdropBlurrer()
  private val backdropClear = BackdropClearBlurrer()

  private var lastState: CloudyState = CloudyState.Idle

  private fun stageOf(node: EffectNode): Stage.PlatformFilter? =
    node.stages.firstOrNull { it is Stage.PlatformFilter } as? Stage.PlatformFilter

  override fun captureScale(node: EffectNode): Int? {
    val stage = stageOf(node) ?: return null
    val sky = node.sky ?: return null
    val radius = node.radiusPx(stage)
    if (radius <= 0) return captureScaleFor(0)
    return when (BlurTier.resolve(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, fallback)) {
      // Samples the live layer unless another sky's capture can reach it or it is in another window, see
      // [canSampleLive].
      BlurTier.Gpu -> if (sky.isForeignTo(node) || sky.isInOtherWindowThan(node)) {
        captureScaleFor(radius)
      } else {
        null
      }

      BlurTier.Cpu -> if (legacyBackdrop.needsCapture) CAPTURE_SCALE else null

      BlurTier.Scrim -> captureScaleFor(0)
    }
  }

  // A running CPU blur asks for no capture, but has to hear of a change to run again after it.
  override fun samplesCaptures(node: EffectNode): Boolean =
    captureScale(node) != null || (node.sky != null && !legacyBackdrop.needsCapture)

  override fun ContentDrawScope.draw(node: EffectNode, recordSource: DrawScope.() -> Unit): Shown? {
    val stage = stageOf(node) ?: return Shown.Nothing
    val sky = node.sky
    if (sky != null && node.radiusPx(stage) <= 0) {
      // No blur to stand in for, so every tier draws the plain backdrop. Drop the CPU result: it would
      // flash back as stale content when the radius grows again.
      legacyBackdrop.dispose()
      return drawBackdropClear(node, sky, stage)
    }
    return when (BlurTier.resolve(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, fallback)) {
      BlurTier.Gpu -> drawGpu(node, stage, recordSource)
      BlurTier.Cpu -> drawCpu(node, stage, recordSource)
      BlurTier.Scrim -> Shown.Nothing // handled by the node via shouldDrawContentBehind + drawScrim
    }
  }

  private fun ContentDrawScope.drawGpu(
    node: EffectNode,
    stage: Stage.PlatformFilter,
    recordSource: DrawScope.() -> Unit,
  ): Shown? {
    // A BACKDROP samples the sky's captured layer. Drawing `drawLayer(sky.backgroundLayer)` (directly,
    // or under a blur RenderEffect) forms a cyclic RenderNode graph — this node's draw sits inside the
    // sky layer it references back — that crashes captureToImage/PixelCopy with an unbounded
    // prepareTreeImpl recursion (issues/112). So the backdrop always samples a rasterized SNAPSHOT of
    // the sky region (drawImage, no drawLayer back-edge), the acyclic structure the API < 31 CPU path
    // uses. This covers radius 0 too: the inline `drawLayer(sky.backgroundLayer)` (passthrough / tint /
    // scrim over-draw) is the same back-edge and also crashes. The foreground content-source path samples
    // its OWN content (no sky layer, no cycle), so it keeps the direct inline / render-effect path below.
    val sky = node.sky
    if (sky != null) return drawBackdropClear(node, sky, stage)

    if (node.radiusPx(stage) <= 0) {
      recordSource()
      lastState = CloudyState.Success.Applied
      return null
    }

    // createBlurEffect takes a radius in pixels (HWUI converts to sigma internally).
    val blurRadius = node.radiusPx(stage).toFloat()
    val context = node.graphicsContext()
    val layer = blurLayer ?: context.createGraphicsLayer().also { blurLayer = it }

    val blurEffect = if (cachedBlurEffect == null || cachedBlurRadius != blurRadius) {
      RenderEffect
        .createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP)
        .asComposeRenderEffect()
        .also {
          cachedBlurEffect = it
          cachedBlurRadius = blurRadius
        }
    } else {
      cachedBlurEffect
    }

    layer.record { recordSource() }
    if (layer.renderEffect != blurEffect) {
      layer.renderEffect = blurEffect
    }
    drawLayer(layer)

    lastState = CloudyState.Success.Applied
    return null
  }

  private fun ContentDrawScope.drawBackdropClear(
    node: EffectNode,
    sky: Sky,
    stage: Stage.PlatformFilter,
  ): Shown {
    val layer = sky.backgroundLayer
    if (layer == null) {
      lastState = NoBackdrop
      return Shown.Nothing
    }
    val shown =
      with(backdropClear) { draw(node, sky, layer, node.radiusPx(stage), stage.progressive) }
    lastState = backdropClear.lastState
    return shown
  }

  private fun ContentDrawScope.drawCpu(
    node: EffectNode,
    stage: Stage.PlatformFilter,
    recordSource: DrawScope.() -> Unit,
  ): Shown? {
    val sky = node.sky
    if (sky == null && node.isInspecting()) {
      recordSource()
      return null
    }
    var shown: Shown? = Shown.Nothing
    lastState = if (sky == null) {
      // Foreground content-source CPU blur: the blurrer self-captures the node's own content.
      with(legacyForeground) { draw(node, node.radiusPx(stage), recordSource) }
      shown = null
      legacyForeground.lastState
    } else {
      val layer = sky.backgroundLayer
      if (layer == null) {
        // Should not happen: the node returns before draw() when the backdrop layer is null. Kept as
        // a defensive echo of the old node's Error state.
        NoBackdrop
      } else {
        shown =
          with(legacyBackdrop) { draw(node, sky, layer, node.radiusPx(stage), stage.progressive) }
        legacyBackdrop.lastState
      }
    }
    return shown
  }

  override fun onContentDrawn() = legacyForeground.onContentDrawn()

  private fun isCpu() =
    BlurTier.resolve(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, fallback) == BlurTier.Cpu

  override fun contentShown(node: EffectNode): Shown = legacyForeground.shown(node)

  override fun holdsContent(node: EffectNode): Boolean = isCpu() && !node.isInspecting()

  override val hidesContent: Boolean get() = legacyForeground.hidesContent

  override fun onPictureInside(node: EffectNode) = legacyForeground.onPictureInside(node)

  override fun shouldDrawContentBehind(node: EffectNode): Boolean =
    BlurTier.resolve(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, fallback) ==
      BlurTier.Scrim && (stageOf(node)?.let(node::radiusPx) ?: 0) > 0

  override fun ContentDrawScope.drawScrim(
    node: EffectNode,
    recordSource: DrawScope.() -> Unit,
  ): Shown? {
    // The Scrim tier is backdrop-only.
    val scrim = checkNotNull(fallback.overlayColor(tint))
    // Draw the sampled backdrop region as a rasterized SNAPSHOT (drawImage), not `drawLayer(sky
    // .backgroundLayer)`: the direct layer reference would form the cyclic RenderNode graph that
    // crashes captureToImage (issues/112). The bitmap draw is acyclic (same as the Gpu path). Fall
    // back to the direct recordSource only when the backdrop layer is unexpectedly missing.
    val sky = node.sky
    val layer = sky?.backgroundLayer
    val shown = if (sky != null && layer != null) {
      with(backdropClear) {
        // radius 0 = passthrough draw of the snapshot region; the scrim is layered on top below.
        draw(
          node,
          sky,
          layer,
          radius = 0,
          progressive = com.skydoves.cloudy.CloudyProgressive.None,
        )
      }
    } else {
      recordSource()
      null
    }
    drawRect(color = scrim, blendMode = BlendMode.SrcOver)
    lastState = CloudyState.Success.ColorOverlay
    return shown
  }

  override fun currentState(node: EffectNode): CloudyState {
    // The node returns before draw() when a backdrop's captured layer is not ready; echo the old
    // node's cold-start Error state there, matching the former CloudyBackgroundModifierNode.
    val sky = node.sky
    if (sky != null && sky.backgroundLayer == null) return NoBackdrop
    return lastState
  }

  override fun onStateReported(state: CloudyState) {
    val bitmap = (state as? CloudyState.Success.Captured)?.bitmap ?: return
    legacyForeground.onReported(bitmap)
    legacyBackdrop.onReported(bitmap)
  }

  override fun detach(node: EffectNode) {
    blurLayer?.let { node.graphicsContext().releaseGraphicsLayer(it) }
    blurLayer = null
    cachedBlurEffect = null
    cachedBlurRadius = -1f
    legacyForeground.dispose()
    legacyBackdrop.dispose()
    backdropClear.dispose(node)
    // It may hold a bitmap that was just released.
    lastState = CloudyState.Idle
  }
}

/** A new [tint] needs a new strategy too: the scrim is drawn with it. */
internal data class BlurStrategyFactory(
  private val fallback: BlurFallback,
  private val tint: Color = Color.Transparent,
) : EffectFactory {
  override fun create(): Effect = BlurStrategy(fallback, tint)
}
