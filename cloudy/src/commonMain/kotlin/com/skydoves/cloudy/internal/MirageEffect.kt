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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.ShaderUniforms

/**
 * The mirage effect: take each applicable filter's resolved [Stage.Program.program], chain the
 * filters through [MirageFilterChain] as content-bound render effects, then composite the overlays via
 * a [ShaderBrush][androidx.compose.ui.graphics.ShaderBrush] under each overlay's blend mode.
 *
 * This is the draw machinery moved verbatim from the former MirageNode / MirageBackdropNode (now EffectNode): identical
 * for both stage-0 sources (self content vs. backdrop region), which is why the source is passed in as
 * `recordSource` and the effect itself is source-agnostic.
 *
 * ## API < 33 / unsupported platform
 * A stage that cannot draw in place ([Stage.Program.rendersInPlace], e.g. a lens shader on Android below
 * API 33) is skipped individually: the content still flows through the remaining stages. When none is
 * left, [MirageFilterChain] draws the raw `recordSource` (pass-through).
 */
@OptIn(ExperimentalMirage::class)
internal data class MirageEffect(override val cover: Color) :
  Effect,
  EffectFactory {

  /** Holds no caches, so the nodes can share it. */
  override fun create(): Effect = this

  override fun captureScale(node: EffectNode): Int? =
    if (backdropNeedsAcyclicSnapshot()) 1 else null

  override fun ContentDrawScope.draw(node: EffectNode, recordSource: DrawScope.() -> Unit) {
    val width = size.width
    val height = size.height
    val density = node.density()
    val time = node.resolveTime()

    val filters = node.stages.filterIsInstance<Stage.ProgramFilter>()
    val overlays = node.stages.filterIsInstance<Stage.Overlay>()

    // Filters: record the running content (stage 0 = recordSource) into a per-stage layer, bind that
    // stage's program, apply it as the layer's content-bound render effect, then draw the layer —
    // feeding the next stage. The layer chaining lives in [MirageFilterChain].
    //
    // A Blit stage (the async GLES path) is backdrop-only: it has no self-lit capture path (no
    // contentVersion key), so on a content node only its color matrix can draw it. On the backdrop path it
    // is routed to the async GLES runner before this draw is reached, so it never arrives here.
    val applicable = filters.filter { it.rendersInPlace }

    with(node.chain) {
      draw(
        context = node.graphicsContext(),
        applicable = applicable,
        bind = { stage ->
          val cached = stage.programInPlace
          if (cached != null) {
            bindUniforms(cached, stage.uniforms, stage.uniformsBlock, width, height, density, time)
            cached.backend.filterApplication()
          } else {
            FilterApplication.ColorFilter(colorMatrixFilter(stage))
          }
        },
        recordSource = recordSource,
      )
    }

    // Overlays: the (already filtered) content was drawn above; here just composite each generator over
    // it via a ShaderBrush under the stage's blend mode.
    for (stage in overlays) {
      val cached = stage.program ?: continue
      bindUniforms(cached, stage.uniforms, stage.uniformsBlock, width, height, density, time)
      drawRect(brush = cached.backend.asShaderBrush(), blendMode = stage.blendMode)
    }
  }
}

/** The color matrix of [stage] with this draw's uniforms. */
private fun colorMatrixFilter(stage: Stage.ProgramFilter): ColorFilter {
  resetToDefaults(stage.uniforms, UniformSchema(stage.uniforms.schemaEntries))
  stage.uniformsBlock?.invoke(stage.uniforms)

  // The uniforms came from this shader's own factory, see [MiragePipelineBuilder].
  @Suppress("UNCHECKED_CAST")
  val matrix = checkNotNull(stage.shader.colorMatrix) as ShaderUniforms.() -> ColorMatrix
  return ColorFilter.colorMatrix(stage.uniforms.matrix())
}
