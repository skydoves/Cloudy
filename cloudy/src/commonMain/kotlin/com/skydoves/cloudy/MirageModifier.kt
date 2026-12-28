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
package com.skydoves.cloudy

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.internal.MiragePipelineBuilder
import com.skydoves.cloudy.internal.mirageElement
import com.skydoves.cloudy.internal.mirageOnly
import com.skydoves.cloudy.internal.pipelineRenders
import com.skydoves.cloudy.internal.pipelineRendersOverSky

/**
 * Time-driving policy for the standard `mirageTime` uniform. Pipeline-level — the pipeline (not each
 * stage) owns a single frame loop, so all time-driven stages advance off one clock.
 */
@ExperimentalMirage
public sealed interface MirageClock {
  /**
   * Default. Spins a frame loop only if some stage's compiled kernel references `mirageTime`
   * (statically detected by the compiler via [CompiledProgram.usesTime]
   * [com.skydoves.cloudy.internal.CompiledProgram]). The value fed to the shader is seconds since the
   * node attached, wrapped at 3600s so a long-running session never grows the argument large enough
   * to decay float32 `sin()` precision.
   *
   * RequiresOptIn does not propagate to nested members, so each carries the marker explicitly to stay
   * out of the stable ABI dumps.
   */
  @ExperimentalMirage
  public data object Auto : MirageClock

  /** Freezes time at whatever value the clock last held; no frame loop runs. */
  @ExperimentalMirage
  public data object Paused : MirageClock

  /**
   * Supplies a constant `mirageTime` and runs no frame loop, so the pipeline is fully deterministic —
   * the intended clock for screenshot tests of animated shaders.
   */
  @ExperimentalMirage
  public data class Fixed(val seconds: Float) : MirageClock
}

/**
 * Stage declaration scope for [Modifier.mirage]. The block runs once (when the node attaches) to fix
 * the ordered stage list; each stage's `uniforms` block re-runs every draw.
 *
 * This scope *declares* the shaders of a pipeline; it does not write uniforms — a stage's uniforms are
 * bound each draw from its `uniforms` block against the shader's [ShaderUniforms].
 *
 * Only Cloudy implements it, so that a later version can add functions to it.
 */
@ShaderDsl
@ExperimentalMirage
public sealed interface MirageScope {
  /**
   * Declares a content-transforming stage (a [ColorFilterShader] / [ImageFilterShader] / raw filter). The
   * content pixels feed the shader and its output replaces them. Declared filters apply in the order
   * they are added: `content -> f1 -> f2 -> … -> screen`.
   *
   * @param shader the filter shader to run.
   * @param uniforms optional per-draw uniform block, run against a uniform-state instance the node mints once
   *   and reuses (no per-draw allocation). `null` leaves every uniform at its declared default.
   */
  public fun <P : ShaderUniforms> filter(shader: FilterShader<P>, uniforms: (P.() -> Unit)? = null)

  /** Declares a stage for a filter that brings its own values, such as one that a function returns. */
  public fun filter(filter: MirageFilter)

  /**
   * Declares a content-transforming stage with a shader that is written in place. [body] returns the color of
   * the pixel at `xy`:
   * ```kotlin
   * fun Modifier.vignette(strength: () -> Float) = mirage {
   *   imageFilter {
   *     val edge = smoothstep(0.3f, 0.75f, length(xy / resolution - 0.5f))
   *     val src = content(xy)
   *     src.copy(rgb = src.rgb * (1f - uniform(strength) * edge))
   *   }
   * }
   * ```
   * [body] runs with the pipeline block. Use [uniform][ShaderScope.uniform] for a value that changes.
   */
  public fun imageFilter(body: ImageFilterScope.() -> Half4)

  /**
   * Declares a content-transforming stage that gives each pixel another color, from its color `src`. See
   * [imageFilter].
   *
   * @param colorMatrix draws the filter where the shader cannot run, see [MirageShader.colorFilter]. It runs
   *   on every draw that needs it.
   */
  public fun colorFilter(
    colorMatrix: (() -> ColorMatrix)? = null,
    body: ColorFilterScope.() -> Half4,
  )

  /**
   * Declares an overlay stage (a [GeneratorShader]) drawn over the content without sampling it. Overlay
   * output is composited over all filter results, in declared order, under [blendMode].
   *
   * @param shader the generator shader to run.
   * @param blendMode how the overlay composites over the content. Default: [BlendMode.SrcOver].
   * @param uniforms optional per-draw uniform block; see [filter].
   */
  public fun <P : ShaderUniforms> overlay(
    shader: GeneratorShader<P>,
    blendMode: BlendMode = BlendMode.SrcOver,
    uniforms: (P.() -> Unit)? = null,
  )

  /** Declares an overlay stage with a shader that is written in place, from the position `xy`. */
  public fun overlay(blendMode: BlendMode = BlendMode.SrcOver, body: OverlayScope.() -> Half4)
}

/** The part of [MirageScope] that other packages of the library can implement. */
@ExperimentalMirage
internal interface MirageScopeImplementation : MirageScope

/**
 * What to draw when a mirage pipeline cannot render on the current device — e.g. a lens shader on
 * Android 9 and older, or without a [Sky] on Android 10 to 12L. The library never invents a degraded look
 * for a lens shader (a tint would be a different effect, not the one authored); instead the caller decides.
 *
 * A pipeline is considered unrenderable only when **no** stage produces any output on this platform. A
 * pipeline with a color filter that has a color matrix, such as Duotone, always renders, so its fallback is
 * ignored.
 *
 * Over a [Sky], an effect can also be missing for a while on a device that renders it. Only [Solid] covers
 * the backdrop then.
 */
@ExperimentalMirage
public sealed interface MirageFallback {
  /** Default: the content, or the backdrop of `mirage(sky)`, shows as it is. */
  @ExperimentalMirage
  public data object None : MirageFallback

  /**
   * Draw [modifier] in place of the unrenderable pipeline. Applied to the same node — use it to supply a
   * still image, a solid fill, or any other stand-in for the effect the device cannot run.
   *
   * On a device that renders the pipeline it never shows, not even while an effect over a [Sky] is not
   * ready. Use [Solid] for an effect that has to hide what is behind it.
   */
  @ExperimentalMirage
  public data class Content(val modifier: Modifier) : MirageFallback

  /**
   * Fills the node with [color], under its own content.
   *
   * Over a [Sky] it takes the place of the effect in every frame that cannot draw the effect: always on a
   * device that cannot render the pipeline, and otherwise until the first result is ready, after a
   * change of size on Android 10 to 12L, and when capturing or rendering fails. An opaque [color]
   * therefore keeps the backdrop hidden; a translucent one lets it show through. A pipeline counts as
   * drawn when one of its stages is, so give an effect that has to hide the backdrop its own pipeline.
   */
  @ExperimentalMirage
  public data class Solid(val color: Color) : MirageFallback
}

/**
 * Applies a mirage effect [pipeline] to the content it modifies.
 *
 * Non-composable and `Modifier.Node`-based: [pipeline] is evaluated **once** to fix the ordered stage
 * list (which, together with [clock] and [enabled], forms the node's equality key), while each stage's
 * `uniforms` block is re-evaluated **per draw**. Reading snapshot state inside a `uniforms` block
 * therefore invalidates only the draw — recomposition is never required. Hoisting the whole modifier
 * into a top-level `val` / `remember` is unnecessary for correctness (the node reconciles on the key),
 * though still cheap.
 *
 * Compiled GPU programs are shared through a process-wide cache keyed on the generated shader source,
 * so two pipelines that declare the same shader — or the same pipeline re-attached after [enabled]
 * toggles — reuse one program instead of recompiling.
 *
 * ## Stage order
 * Filters chain in declared order (`content -> f1 -> f2 -> …`); overlays are then composited over the
 * filtered result in declared order. Stages are not fused: each is a separate program applied in
 * sequence (see the node for why).
 *
 * @param clock time-driving policy for the standard `mirageTime` uniform. Default: [MirageClock.Auto].
 * @param enabled when `false`, the whole pipeline is bypassed and the content passes through unmodified.
 *   Compiled programs remain cached process-wide, so re-enabling incurs no recompile.
 * @param fallback what to draw when the pipeline cannot render on this device (see [MirageFallback]).
 *   Default [MirageFallback.None] — content passes through, matching the historic behavior.
 * @param pipeline the stage declaration block; see [MirageScope].
 * @return a [Modifier] that applies the pipeline.
 */
@ExperimentalMirage
public expect fun Modifier.mirage(
  clock: MirageClock = MirageClock.Auto,
  enabled: Boolean = true,
  fallback: MirageFallback = MirageFallback.None,
  pipeline: MirageScope.() -> Unit,
): Modifier

/**
 * Shared body of the content [Modifier.mirage] actuals. Kept in commonMain so the platform actuals are
 * one-liners: they differ only because [Modifier.mirage] is `expect` (historic), not in behavior.
 *
 * When the pipeline renders nothing on this device (every stage's program is unavailable — e.g. a lens
 * shader below API 33), the mirage node is skipped and the [fallback] is applied in its place. Otherwise
 * the normal mirage node attaches; a [MirageFallback.None] never changes the chain.
 */
@ExperimentalMirage
internal fun Modifier.mirageOrFallback(
  clock: MirageClock,
  enabled: Boolean,
  fallback: MirageFallback,
  pipeline: MirageScope.() -> Unit,
): Modifier {
  val stages = MiragePipelineBuilder().apply(pipeline).stages
  if (enabled && fallback != MirageFallback.None && !pipelineRenders(stages)) {
    return when (fallback) {
      MirageFallback.None -> this
      is MirageFallback.Content -> this.then(fallback.modifier)
      is MirageFallback.Solid -> this.background(fallback.color)
    }
  }
  return this.then(mirageElement(sky = null, clock, enabled, stages))
}

/**
 * Applies a mirage effect [pipeline] to the [sky] **backdrop** behind the modified node, instead of to the
 * node's own content. Use it to grade, tint, or overlay the captured background — e.g.
 * `Modifier.mirage(sky = sky) { filter(MirageShaders.Duotone) }` renders a duotone "material" from the
 * backdrop, the mirage counterpart of `Modifier.cloudy(sky = sky)`'s blur.
 *
 * The node samples the region of [sky]'s captured backdrop directly behind it (tracked via its layout
 * position, like [Modifier.cloudy]), feeds those pixels through the pipeline's filter stages, and draws the
 * result. The modified node's own content is drawn on top, so this is typically applied to an otherwise
 * empty surface.
 *
 * Backdrop capture requires a `Modifier.sky(sky)` ancestor to record the background. The effect
 * follows that backdrop by itself, see [Sky.invalidate] for the exceptions and `Modifier.sky` for the cost.
 *
 * ## Platform support
 * - **Android 13 and later, iOS, macOS, Desktop and Web** run every stage.
 * - **Android 10 to 12L** (API 29 to 32) run the first filter that they support on the GPU, through
 *   OpenGL ES, and skip the other stages. They support neither overlays and [raw][MirageShader.raw]
 *   shaders, nor shaders that read `mirageTime` or a texture other than the content. The result arrives a
 *   few frames late: the backdrop shows without the effect until the first one, and again after a change
 *   of size. When no filter can run that way, the color filters with a color matrix draw instead.
 * - **Android 6 to 9** (API 23 to 28) only draw color filters with a color matrix, such as
 *   [MirageShaders.Duotone].
 *
 * A stage that is skipped leaves the backdrop as it is. Pass a [fallback] to draw something else.
 *
 * This is a distinct overload from the content [mirage] above: `mirage { … }` filters the content,
 * `mirage(sky = …) { … }` filters the backdrop. Otherwise it behaves identically — [pipeline] is evaluated
 * once to fix the stages, each stage's `uniforms` block is re-evaluated per draw (no recomposition), and
 * programs are shared through the same process-wide cache.
 *
 * @param sky the backdrop state holder captured by a `Modifier.sky` ancestor; the source of the pixels
 *   the pipeline grades. Identity-stable via `rememberSky`, so it participates in the node's key cheaply.
 * @param clock time-driving policy for the standard `mirageTime` uniform. Default: [MirageClock.Auto].
 * @param enabled when `false`, the pipeline is bypassed and the node's content passes through unmodified.
 * @param fallback what to draw instead of the backdrop where the effect cannot be drawn. The default,
 *   [MirageFallback.None], shows the backdrop without the effect. Use [MirageFallback.Solid] for an effect
 *   that hides the backdrop, because it also covers the frames in which the effect is not ready.
 * @param pipeline the stage declaration block; see [MirageScope].
 * @return a [Modifier] that applies the pipeline to the [sky] backdrop.
 */
@ExperimentalMirage
public fun Modifier.mirage(
  sky: Sky,
  clock: MirageClock = MirageClock.Auto,
  enabled: Boolean = true,
  fallback: MirageFallback = MirageFallback.None,
  pipeline: MirageScope.() -> Unit,
): Modifier {
  val stages = MiragePipelineBuilder().apply(pipeline).stages
  if (fallback is MirageFallback.Content && enabled && !pipelineRendersOverSky(stages)) {
    return this.then(fallback.modifier)
  }
  val cover = (fallback as? MirageFallback.Solid)?.color ?: Color.Unspecified
  return this.then(mirageElement(sky, clock, enabled, stages, mirageOnly.copy(cover = cover)))
}
