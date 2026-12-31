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

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.unit.Dp
import com.skydoves.cloudy.CloudyProgressive
import com.skydoves.cloudy.ColorFilterScope
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.FilterShader
import com.skydoves.cloudy.GeneratorShader
import com.skydoves.cloudy.ImageFilterScope
import com.skydoves.cloudy.MirageFilter
import com.skydoves.cloudy.MirageScope
import com.skydoves.cloudy.MirageScopeImplementation
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.OverlayScope
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.SourceBinding
import com.skydoves.cloudy.UniformTexture
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.Shape
import com.skydoves.cloudy.edsl.emitMain
import com.skydoves.cloudy.recordBody

/** The shading language the current platform runs (Android = AGSL, every skiko target = SKSL). */
internal expect fun currentDialect(): Dialect

/**
 * Whether the mirage backdrop must sample the sky through a rasterized snapshot instead of a live
 * `drawLayer(sky.backgroundLayer)`. True only on Android, where recording the live layer into a filter
 * layer closes a cyclic `RenderNode` graph that `captureToImage`/`PixelCopy` overflows the RenderThread
 * on (issue #112). Skia (every skiko target) walks the layer graph without that cycle overflow, so it
 * samples the live layer directly — which also renders synchronously in the same draw pass (the snapshot
 * capture is async). See [SkySnapshotCache].
 */
internal expect fun backdropNeedsAcyclicSnapshot(): Boolean

/** mirageTime wraps here so a long session never grows the argument enough to decay float32 sin(). */
internal const val TIME_WRAP_SECONDS = 3600f

/**
 * One declared stage of a pipeline. Sealed so the draw loop branches exhaustively over the application
 * shapes: a [Program] stage ([ProgramFilter]/[Overlay]) carried by [MirageEffect], or a platform-blur
 * stage ([PlatformFilter]) carried by BlurStrategy.
 */
internal sealed class Stage {

  /** The members the two shader-running stages share. */
  sealed interface Program {
    val shader: MirageShader<*>

    /** The single uniforms instance the node mints once and reuses every draw (no per-draw allocation). */
    val uniforms: ShaderUniforms

    /** The caller's per-draw uniform block, re-run each draw against [uniforms]. */
    val uniformsBlock: (ShaderUniforms.() -> Unit)?

    /** What the body of a shader without a class recorded, apart from its numbers. `null` for the others. */
    val shape: Shape?

    /**
     * The program this stage draws with, or null when the platform cannot build it. Resolved on first
     * use and kept, because resolving lowers the shader source again. The answer cannot change later:
     * the shader is fixed and the backend depends only on the device.
     */
    val program: CachedProgram?

    /**
     * [program] when it can draw in place on a self-lit content node, else null: an unsupported band
     * has no program, and a [FilterApplication.Blit] one is async and backdrop-only.
     */
    val programInPlace: CachedProgram?

    /** Whether the stage draws in place on a self-lit content node, with its program or without. */
    val rendersInPlace: Boolean get() = programInPlace != null
  }

  /** A content-transforming shader filter — applied as a content-bound render effect. */
  class ProgramFilter(
    override val shader: FilterShader<*>,
    override val uniforms: ShaderUniforms,
    override val uniformsBlock: (ShaderUniforms.() -> Unit)?,
    override val shape: Shape? = null,
  ) : Stage(),
    Program {
    override val program by lazy(LazyThreadSafetyMode.NONE) { resolveProgram() }
    override val programInPlace by lazy(LazyThreadSafetyMode.NONE) { resolveProgramInPlace() }
    override val rendersInPlace: Boolean
      get() = programInPlace != null || shader.colorMatrix != null

    /**
     * The standard deviation in px of the blur that the content gets before the program reads it, or 0.
     * Call it after the uniforms of the draw are bound.
     */
    fun contentBlur(density: Float): Float {
      // The uniforms came from this shader's own factory, see [MiragePipelineBuilder].
      @Suppress("UNCHECKED_CAST")
      val blur = shader.contentBlur as (ShaderUniforms.() -> Dp)? ?: return 0f
      val radius = uniforms.blur().value * density
      if (!(radius > 0f)) return 0f // Also for NaN
      // The deviation that Android gives a blur of this radius.
      return (0.57735f * radius + 0.5f).coerceAtMost(MAX_CONTENT_BLUR)
    }
  }

  /** A content-free overlay generator — drawn over the content with [blendMode]. */
  class Overlay(
    override val shader: GeneratorShader<*>,
    override val uniforms: ShaderUniforms,
    override val uniformsBlock: (ShaderUniforms.() -> Unit)?,
    val blendMode: BlendMode,
    override val shape: Shape? = null,
  ) : Stage(),
    Program {
    override val program by lazy(LazyThreadSafetyMode.NONE) { resolveProgram() }
    override val programInPlace by lazy(LazyThreadSafetyMode.NONE) { resolveProgramInPlace() }
  }

  /**
   * The platform blur stage. [radius]/[progressive] are draw-time cache keys, **not** structural
   * (see [sameStructure]): every blur code path treats a radius change as a draw-time re-key of the
   * cached effect, so a slider animation re-keys the effect without re-warming layers.
   */
  class PlatformFilter(val radius: Dp, val progressive: CloudyProgressive) : Stage()
}

/** Skia limits the standard deviation to the same value. */
private const val MAX_CONTENT_BLUR = 532f

/** Uses the schema the stage's own uniforms declared, so each draw binds the defaults equality compares. */
private fun Stage.Program.resolveProgram(): CachedProgram? {
  val dialect = currentDialect()
  val schema = UniformSchema(uniforms.schemaEntries)
  return MirageProgramCache.obtain(shader, dialect, schema)?.forStage()
}

private fun Stage.Program.resolveProgramInPlace(): CachedProgram? =
  program?.takeUnless { it.backend.isBlit }

/**
 * Builds the immutable stage list for a pipeline by running the caller's `pipeline` block once. Each
 * `filter`/`overlay` call mints the shader's uniforms instance (via its `uniformsFactory`) and captures
 * the per-draw block; the built [stages] are what the node draws through.
 */
@OptIn(ExperimentalMirage::class)
internal class MiragePipelineBuilder : MirageScopeImplementation {

  val stages: MutableList<Stage> = mutableListOf()

  @Suppress("UNCHECKED_CAST")
  override fun <P : ShaderUniforms> filter(shader: FilterShader<P>, uniforms: (P.() -> Unit)?) {
    // uniformsFactory mints a P; the block is P.() -> Unit. Both are erased to ShaderUniforms for storage
    // and re-cast at the (type-safe by construction) call site — the instance came from this shader.
    stages +=
      Stage.ProgramFilter(
        shader,
        shader.uniformsFactory(),
        uniforms as (ShaderUniforms.() -> Unit)?,
      )
  }

  override fun filter(filter: MirageFilter) {
    stages +=
      Stage.ProgramFilter(
        filter.shader,
        filter.shader.uniformsFactory(),
        filter.binding,
        filter.shape,
      )
  }

  override fun imageFilter(body: ImageFilterScope.() -> Half4) =
    filter(MirageShader.imageFilter(body))

  override fun colorFilter(colorMatrix: (() -> ColorMatrix)?, body: ColorFilterScope.() -> Half4) =
    filter(MirageShader.colorFilter(colorMatrix, body))

  override fun overlay(blendMode: BlendMode, body: OverlayScope.() -> Half4) {
    val recorded = recordBody("overlay", ::OverlayScope, body) { module, uniformNames ->
      emitMain(module, uniformNames, declaresContent = false)
    }
    val source = recorded.source
    val shader =
      GeneratorShader(
        MirageShader.nameOf("overlay", source),
        recorded.uniforms::copy,
        source,
        source,
      )
    stages += Stage.Overlay(
      shader,
      shader.uniformsFactory(),
      SourceBinding(recorded.uniforms.sources),
      blendMode,
      recorded.shape,
    )
  }

  @Suppress("UNCHECKED_CAST")
  override fun <P : ShaderUniforms> overlay(
    shader: GeneratorShader<P>,
    blendMode: BlendMode,
    uniforms: (P.() -> Unit)?,
  ) {
    stages += Stage.Overlay(
      shader,
      shader.uniformsFactory(),
      uniforms as (ShaderUniforms.() -> Unit)?,
      blendMode,
    )
  }
}

/**
 * Builds the [EffectElement] for a `Modifier.mirage` pipeline: runs [pipeline] once to fix the stages and
 * wires the stateless [MirageEffect] with an empty [PostProcess] (mirage clips/tints nothing — it
 * grades in-shader).
 */
@OptIn(ExperimentalMirage::class)
internal fun mirageElement(
  sky: com.skydoves.cloudy.Sky?,
  clock: com.skydoves.cloudy.MirageClock,
  enabled: Boolean,
  pipeline: MirageScope.() -> Unit,
): EffectElement =
  mirageElement(sky, clock, enabled, MiragePipelineBuilder().apply(pipeline).stages)

/** The [EffectElement] over already-built [stages], which [postProcess] clips and tints. */
@OptIn(ExperimentalMirage::class)
internal fun mirageElement(
  sky: com.skydoves.cloudy.Sky?,
  clock: com.skydoves.cloudy.MirageClock,
  enabled: Boolean,
  stages: List<Stage>,
  postProcess: PostProcess = mirageOnly,
): EffectElement = EffectElement(
  effectFactory = MirageEffect,
  sky = sky,
  clock = clock,
  enabled = enabled,
  stages = stages,
  postProcess = postProcess,
  onStateChanged = null,
)

/** The [PostProcess] of a pipeline that nothing is drawn around. */
internal val mirageOnly = PostProcess(
  shape = androidx.compose.ui.graphics.RectangleShape,
  tint = androidx.compose.ui.graphics.Color.Transparent,
  light = null,
)

/**
 * True when two stage lists describe the same pipeline structure: same length and, in order, the same
 * stage kind, shader program, and (for overlays) blend mode. The uniform defaults and the per-draw
 * uniforms blocks are deliberately not compared — this is the "would the same programs and layer stack
 * be built?" test that decides whether [EffectNode.update] can take the cheap uniforms-only path. Kept
 * beside [EffectElement.equals], which starts from the same comparison to decide element equality.
 *
 * [Stage.PlatformFilter] matches by kind only: its radius/progressive are draw-time cache keys (a
 * blur re-keys the cached effect at draw time without a re-warm), so they must not force a structural
 * update or a slider animation would tear down and rebuild the blur layer on every frame.
 */
@OptIn(ExperimentalMirage::class)
internal fun sameStructure(a: List<Stage>, b: List<Stage>): Boolean {
  if (a.size != b.size) return false
  for (i in a.indices) {
    val x = a[i]
    val y = b[i]
    if (x::class != y::class) return false
    when {
      x is Stage.ProgramFilter && y is Stage.ProgramFilter ->
        if (!x.shader.runsSameProgram(y.shader)) return false

      x is Stage.Overlay && y is Stage.Overlay ->
        if (!x.shader.runsSameProgram(y.shader) || x.blendMode != y.blendMode) return false

      // PlatformFilter: kind match suffices — radius/progressive are draw-time keys.
    }
  }
  return true
}

/**
 * True when [b] is [a] with other numbers: a body that calculates with a Kotlin number can need another
 * program for another one. Its animation goes on then.
 */
@OptIn(ExperimentalMirage::class)
internal fun differsOnlyInNumbers(a: List<Stage>, b: List<Stage>): Boolean =
  a.size == b.size && a.zip(b).all { (x, y) ->
    x::class == y::class && (x as? Stage.Overlay)?.blendMode == (y as? Stage.Overlay)?.blendMode &&
      (
        x !is Stage.Program || y !is Stage.Program ||
          (x.shape == y.shape && (x.shape != null || x.shader.runsSameProgram(y.shader)))
        )
  }

/** True when [a] and [b] declare the same uniforms with the same defaults. */
@OptIn(ExperimentalMirage::class)
internal fun sameDefaults(a: ShaderUniforms, b: ShaderUniforms): Boolean {
  if (a.schemaEntries.size != b.schemaEntries.size) return false
  for (i in a.schemaEntries.indices) {
    val x = a.schemaEntries[i]
    val y = b.schemaEntries[i]
    if (x.name != y.name || x.glslType != y.glslType) return false
    if (x.isColor != y.isColor || x.isTexture != y.isTexture) return false
    val xDefault = x.default
    val yDefault = y.default
    val sameDefault = if (xDefault is FloatArray && yDefault is FloatArray) {
      xDefault.contentEquals(yDefault)
    } else {
      xDefault == yDefault
    }
    if (!sameDefault) return false
    // The tile mode is declared with the texture but lives on the handle, not in the schema entry.
    val xHandle = a.handles[i]
    val yHandle = b.handles[i]
    if (xHandle is UniformTexture && yHandle is UniformTexture &&
      xHandle.declaredTileMode != yHandle.declaredTileMode
    ) {
      return false
    }
  }
  return true
}
