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
@file:OptIn(ExperimentalMirage::class, ExperimentalAtomicApi::class)

package com.skydoves.cloudy.internal

import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import com.skydoves.cloudy.CloudyState
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageClock
import com.skydoves.cloudy.ScopeUniforms
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.SourceBinding
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * Element that reconciles an [EffectNode]. Equatable on the stage-0 [sky] (the backdrop's [Sky], or
 * null for a content source), [clock], [enabled], the pipeline's ordered stage structure, the
 * per-program-stage uniform defaults and uniforms-block identities, the [postProcess] (by value), and
 * the [effectFactory].
 *
 * ## effectFactory
 * An [Effect] holds caches, so the element carries a factory and the node owns the effect it made. A
 * recomposition builds a new factory, but an equal one keeps the element equal; a real config change
 * makes it unequal *and* replaces the node's effect via [EffectNode.update]'s structural path.
 *
 * ## uniforms-block identity
 * Program stages' uniforms blocks are compared by reference (`===`, except for a [SourceBinding]), like Compose's own
 * `clickable`/`graphicsLayer` treat their lambda parameters, so a recomposition that re-creates them
 * (e.g. to feed a freshly measured lens center) is *not* equal and [update] runs to adopt them.
 * [update] takes a cheap path when only the blocks changed. Blur's [Stage.PlatformFilter] has no
 * uniforms block, so it contributes nothing to this loop.
 *
 * ## uniform defaults
 * [sameStructure] ignores the defaults a stage's shader declares, so they are compared here, by value.
 * A look change then reaches [update], which keeps the program and draws with the new defaults.
 */
@OptIn(ExperimentalMirage::class)
internal class EffectElement(
  private val effectFactory: EffectFactory,
  private val sky: Sky?,
  private val clock: MirageClock,
  private val enabled: Boolean,
  private val stages: List<Stage>,
  private val postProcess: PostProcess,
  private val onStateChanged: ((CloudyState) -> Unit)?,
) : ModifierNodeElement<EffectNode>() {

  // Only explicit snapshots opt into constructing another user object on modifier reuse.
  private val declaration = Any()
  private val claimed = AtomicBoolean(false)

  private fun Stage.Program.uniformsForReuse(): ShaderUniforms {
    // The class-free DSL owns its handles. Copying declarations never evaluates a user source.
    val original = uniforms
    if (original is ScopeUniforms) return original.copy()
    if (!shader.usesSnapshot) return uniforms
    return shader.uniformsFactory().also { it.restoreDeclaration(uniforms) }
  }

  private fun stagesForNode(): List<Stage> {
    if (stages.none { it is Stage.Program } || claimed.compareAndSet(false, true)) return stages
    return stages.map { stage ->
      when (stage) {
        is Stage.PlatformFilter -> stage

        is Stage.ProgramFilter -> Stage.ProgramFilter(
          stage.shader,
          stage.uniformsForReuse(),
          stage.uniformsBlock,
          stage.shape,
        )

        is Stage.Overlay -> Stage.Overlay(
          stage.shader,
          stage.uniformsForReuse(),
          stage.uniformsBlock,
          stage.blendMode,
          stage.shape,
        )
      }
    }
  }

  override fun create(): EffectNode = EffectNode(
    effectFactory,
    sky,
    clock,
    enabled,
    stagesForNode(),
    postProcess,
    onStateChanged,
  ).also {
    it.stageDeclaration = declaration
  }

  override fun update(node: EffectNode) {
    val owned = if (node.stageDeclaration === declaration) node.stages else stagesForNode()
    node.update(effectFactory, sky, clock, enabled, owned, postProcess, onStateChanged)
    node.stageDeclaration = declaration
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "cloudy"
    if (sky != null) properties["sky"] = sky
    properties["clock"] = clock
    properties["enabled"] = enabled
    properties["stages"] = stages.map { it::class.simpleName }
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is EffectElement) return false
    if (sky != other.sky) return false
    if (clock != other.clock || enabled != other.enabled) return false
    if (effectFactory != other.effectFactory) return false
    if (postProcess != other.postProcess) return false
    // Compose REUSEs (never calls update()) when the element is equal, so a fresh onStateChanged
    // lambda each recomposition would leave the node invoking the stale callback. Compare it by
    // reference so a new lambda forces an update() that adopts it; a stable/remembered callback stays
    // equal and takes no update.
    if (onStateChanged !== other.onStateChanged) return false
    if (!sameStructure(stages, other.stages)) return false
    for (i in stages.indices) {
      val stage = stages[i]
      val otherStage = other.stages[i]
      if (stage is Stage.Program && otherStage is Stage.Program) {
        if (stage.shader.usesSnapshot != otherStage.shader.usesSnapshot) return false
        if (!sameBlock(stage.uniformsBlock, otherStage.uniformsBlock)) return false
        if (!sameDefaults(stage.uniforms, otherStage.uniforms)) return false
      }
      // Blur radius/progressive, a color matrix and a content blur are draw-time keys (excluded from
      // sameStructure so an update stays on the cheap path), but a change must still make the element unequal so update() runs at all and
      // the node adopts the new stages — mirroring the old cloudy element's data-class radius equality.
      if (drawKeyOf(stage) != drawKeyOf(otherStage)) return false
    }
    return true
  }

  override fun hashCode(): Int {
    var result = sky?.hashCode() ?: 0
    result = 31 * result + clock.hashCode()
    result = 31 * result + enabled.hashCode()
    result = 31 * result + effectFactory.hashCode()
    result = 31 * result + postProcess.hashCode()
    result = 31 * result + (onStateChanged?.hashCode() ?: 0)
    for (stage in stages) {
      result = 31 * result + stage::class.hashCode()
      if (stage is Stage.Program) {
        result = 31 * result + stage.shader.hashCode()
        result = 31 * result + (stage.uniformsBlock?.hashCode() ?: 0)
      }
      if (stage is Stage.Overlay) result = 31 * result + stage.blendMode.hashCode()
      result = 31 * result + (drawKeyOf(stage)?.hashCode() ?: 0)
    }
    return result
  }
}

/** Blocks are compared by reference, but a shader that brings its own values makes a new binding each time. */
private fun sameBlock(a: Any?, b: Any?): Boolean = a === b || (a is SourceBinding && a == b)

/** What a stage reads only when it draws, besides its uniforms: a change of it needs no new structure. */
private fun drawKeyOf(stage: Stage): Any? = when (stage) {
  is Stage.PlatformFilter -> stage.radius to stage.progressive
  is Stage.ProgramFilter -> stage.shader.colorMatrix to stage.shader.contentBlur
  else -> null
}
