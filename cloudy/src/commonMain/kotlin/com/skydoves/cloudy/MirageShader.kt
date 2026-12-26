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

package com.skydoves.cloudy

import com.skydoves.cloudy.edsl.Argument
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.ShaderModule
import com.skydoves.cloudy.edsl.ShaderType
import com.skydoves.cloudy.edsl.emitColorizeKernel
import com.skydoves.cloudy.edsl.emitCompositeOrGenerateMain
import com.skydoves.cloudy.edsl.trace
import com.skydoves.cloudy.internal.ShaderCategory
import com.skydoves.cloudy.internal.sameDefaults

/**
 * A named mirage shader: a shader effect paired with the [ShaderUniforms] subclass that declares its
 * uniforms. A shader is the authored front end — its kernel plus its uniform schema — that the
 * compiler later lowers into a per-dialect [CompiledProgram][com.skydoves.cloudy.internal.CompiledProgram].
 *
 * Build one with the [Companion] factories ([colorize], [composite], [generate], [raw]) rather than
 * constructing subtypes directly; the constructors are `internal` so new fields can be added without
 * breaking callers.
 *
 * ## Equality
 * Two shaders are equal when they run the same program (same name, kernel sources, and category) and
 * declare the same uniform defaults. The defaults are part of the look: the thin-film presets share
 * one kernel and differ only there, so a `MutableState` or a `remember` key that holds a shader has to
 * see them as different. [uniformsFactory] is a lambda and is not compared itself. The defaults it
 * declares are compared by value, so a shader rebuilt on each recomposition stays equal.
 *
 * GPU programs are shared by generated source, not by shader equality, so shaders that differ only in
 * their defaults still use one program. [runsSameProgram] is the comparison without the defaults.
 *
 * @param P The [ShaderUniforms] subclass declaring this shader's uniforms.
 * @property name Stable identifier used in cache keys and diagnostics.
 * @property uniformsFactory Mints a fresh uniforms instance per node (one per draw target, reused across
 *   draws). Not compared by identity in [equals]; see above.
 */
@ExperimentalMirage
public sealed class MirageShader<P : ShaderUniforms> protected constructor(
  public val name: String,
  internal val uniformsFactory: () -> P,
) {
  /** Read only by [equals], which needs the declared defaults and never writes the handles. */
  private val declaredUniforms: P by lazy(uniformsFactory)

  /** Whether [other] lowers to the same program, whatever uniform defaults it declares. */
  internal abstract fun runsSameProgram(other: MirageShader<*>): Boolean

  final override fun equals(other: Any?): Boolean = this === other ||
    (
      other is MirageShader<*> &&
        runsSameProgram(other) &&
        sameDefaults(declaredUniforms, other.declaredUniforms)
      )

  /** Covers the program only, which is enough for equal shaders to share a hash. */
  abstract override fun hashCode(): Int

  /**
   * The companion is a separate ABI class (MirageShader$Companion); the marker on the outer class does not
   * reach it, so it carries its own to stay out of the stable dumps.
   */
  @ExperimentalMirage
  public companion object {
    /**
     * Creates a [ColorizeShader] — a point-wise color transform.
     *
     * The author writes only the kernel `half4 kernel(float2 p, half4 src)`; codegen wraps it with
     * the uniform declarations and the standard content-sampling `main`. Use for effects that map a
     * pixel to a new color without reading its neighbours (tint, curves, grade).
     *
     * @param name Stable identifier for cache keys / diagnostics.
     * @param uniformsFactory Mints the shader's [ShaderUniforms]; see [MirageShader.uniformsFactory].
     * @param agsl The Android (AGSL) `kernel` body.
     * @param sksl The Skia (SKSL) `kernel` body for iOS / macOS / Desktop / Wasm.
     */
    public fun <P : ShaderUniforms> colorize(
      name: String,
      uniformsFactory: () -> P,
      agsl: String,
      sksl: String,
    ): ColorizeShader<P> = ColorizeShader(name, uniformsFactory, agsl, sksl)

    /**
     * Creates a [CompositeShader] — a free-access composite kernel.
     *
     * The author writes the full `half4 main(float2 xy)` directly; codegen supplies only the uniform
     * declarations and the shared lens preamble, leaving content access to the kernel. Use for
     * effects that need arbitrary sampling of the content and shared intermediates (specular,
     * chromatic thin-film).
     *
     * `content.eval(p)` reads transparent more than half a pixel outside the content. To repeat the color of
     * the edge instead, use `content.eval(clamp(p, float2(0.5), mirageResolution - 0.5))`.
     *
     * @param name Stable identifier for cache keys / diagnostics.
     * @param uniformsFactory Mints the shader's [ShaderUniforms]; see [MirageShader.uniformsFactory].
     * @param agsl The Android (AGSL) `main` body.
     * @param sksl The Skia (SKSL) `main` body for the skiko platforms.
     */
    public fun <P : ShaderUniforms> composite(
      name: String,
      uniformsFactory: () -> P,
      agsl: String,
      sksl: String,
    ): CompositeShader<P> = CompositeShader(name, uniformsFactory, agsl, sksl)

    /**
     * Creates a [GeneratorShader] — a content-free generator for an overlay.
     *
     * The author writes a `half4 main(float2 xy)` that synthesizes pixels from uniforms only; there
     * is no `content` sampler, so referencing content is a compile error. Not a [FilterShader]: the
     * type system keeps it out of the content-filtering path.
     *
     * @param name Stable identifier for cache keys / diagnostics.
     * @param uniformsFactory Mints the shader's [ShaderUniforms]; see [MirageShader.uniformsFactory].
     * @param agsl The Android (AGSL) `main` body.
     * @param sksl The Skia (SKSL) `main` body for the skiko platforms.
     */
    public fun <P : ShaderUniforms> generate(
      name: String,
      uniformsFactory: () -> P,
      agsl: String,
      sksl: String,
    ): GeneratorShader<P> = GeneratorShader(name, uniformsFactory, agsl, sksl)

    /**
     * Creates a [ColorizeShader] from a **traced body lambda** instead of two hand-written dialect
     * strings. The body runs once at construction with the shader's [ShaderUniforms] as receiver (so it
     * reads uniform handles bare) and `src` as the sampled pixel; its final expression is the returned
     * color. AGSL is a public-runtime-effect-restricted profile of SkSL, so the traced source compiles
     * unchanged under either dialect; the emitter prints it once and hands it to the string [colorize]
     * overload, so codegen, caching, and equality are unchanged.
     */
    public fun <P : ShaderUniforms> colorize(
      name: String,
      uniformsFactory: () -> P,
      body: P.(src: Half4) -> Half4,
    ): ColorizeShader<P> {
      val kernel =
        emitColorizeKernel(
          traceBody(uniformsFactory) {
            body(SRC_ARGUMENT)
          },
          uniformNames(uniformsFactory),
        )
      return colorize(name, uniformsFactory, agsl = kernel, sksl = kernel)
    }

    /**
     * Creates a [CompositeShader] from a **traced body lambda**. The body runs once with the shader's
     * [ShaderUniforms] as receiver and the fragment position `xy`; it samples content freely via
     * `sampleContent(...)` and returns the final color. See [colorize] (body overload) for the trace →
     * single-kernel-text pipeline.
     */
    public fun <P : ShaderUniforms> composite(
      name: String,
      uniformsFactory: () -> P,
      body: P.(xy: Float2) -> Half4,
    ): CompositeShader<P> {
      val kernel =
        emitCompositeOrGenerateMain(
          traceBody(uniformsFactory) {
            body(XY_ARGUMENT)
          },
          uniformNames(uniformsFactory),
          declaresContent = true,
        )
      return composite(name, uniformsFactory, agsl = kernel, sksl = kernel)
    }

    /**
     * Creates a [GeneratorShader] from a **traced body lambda**. The body synthesizes pixels from
     * uniforms and `xy` only — there is no content sampler, so referencing content is a compile error.
     * See [colorize] (body overload) for the trace → single-kernel-text pipeline.
     */
    public fun <P : ShaderUniforms> generate(
      name: String,
      uniformsFactory: () -> P,
      body: P.(xy: Float2) -> Half4,
    ): GeneratorShader<P> {
      val kernel =
        emitCompositeOrGenerateMain(
          traceBody(uniformsFactory) {
            body(XY_ARGUMENT)
          },
          uniformNames(uniformsFactory),
          declaresContent = false,
        )
      return generate(name, uniformsFactory, agsl = kernel, sksl = kernel)
    }

    /** The uniform identifiers, in declaration (= bind) order, of a probe minted from [uniformsFactory]. */
    private fun <P : ShaderUniforms> uniformNames(uniformsFactory: () -> P): List<String> =
      uniformsFactory().schemaEntries.map { it.name }

    /**
     * Runs [body] against a fresh probe [ShaderUniforms] under one [trace], returning the recorded
     * kernel. The probe is discarded; the emitted source depends only on the uniform *schema* (slots),
     * not any per-instance default, so a probe at its own defaults yields the same text as any live
     * instance would — which is why the five thin-film looks share one kernel program.
     */
    private fun <P : ShaderUniforms> traceBody(
      uniformsFactory: () -> P,
      body: P.() -> Half4,
    ): ShaderModule {
      val (result, ctx) = trace(uniformsFactory(), body)
      return ShaderModule(ctx.statements.toList(), result.e, ctx.helpers.toList())
    }

    /** The `src` pixel argument a Colorize body receives. */
    private val SRC_ARGUMENT: Half4 get() = Half4(Argument("src", ShaderType.Half4))

    /** The `xy` fragment-position argument a Composite/Generate body receives. */
    private val XY_ARGUMENT: Float2 get() = Float2(Argument("xy", ShaderType.Float2))

    /**
     * Creates a raw [FilterShader] — an escape hatch with **no codegen**.
     *
     * The dialect sources are used verbatim: the author owns the uniform declarations and must keep
     * them in sync with [P] by hand (a later debug lint cross-checks the two). Always
     * [Composite][ShaderCategory.Composite] category, since a raw kernel is assumed to access content.
     *
     * @param name Stable identifier for cache keys / diagnostics.
     * @param uniformsFactory Mints the shader's [ShaderUniforms]; see [MirageShader.uniformsFactory].
     * @param agsl The complete Android (AGSL) shader body, uniform declarations included.
     * @param sksl The complete Skia (SKSL) shader body for the skiko platforms.
     */
    public fun <P : ShaderUniforms> raw(
      name: String,
      uniformsFactory: () -> P,
      agsl: String,
      sksl: String,
    ): FilterShader<P> = CompositeShader(name, uniformsFactory, agsl, sksl, skipLint = true)
  }
}

/**
 * An [MirageShader] that filters the content it is attached to — the common supertype accepted by
 * [MirageScope.filter].
 *
 * Sealed so the compiler can branch exhaustively on the concrete filtering [category] and so new
 * filter kinds can be added without breaking callers that only construct the provided subtypes.
 *
 * @property agsl The Android (AGSL) source. For [Colorize][ShaderCategory.Colorize] and
 *   [Generate][ShaderCategory.Generate] this is the `kernel` body; for
 *   [Composite][ShaderCategory.Composite] and raw shaders it is the full `main` body.
 * @property sksl The Skia (SKSL) counterpart of [agsl].
 * @property category The codegen category this shader lowers into.
 * @property skipLint Whether the compiler emits the source verbatim with no codegen and no lint (a
 *   raw escape-hatch shader, built via [MirageShader.raw]). A raw shader and a `composite()` shader with the
 *   same body compile to *different* programs (raw = source verbatim; composite = preamble + emitted
 *   uniforms + body), so this flag is part of the cache-key identity below.
 */
@ExperimentalMirage
public sealed class FilterShader<P : ShaderUniforms> protected constructor(
  name: String,
  uniformsFactory: () -> P,
  internal val agsl: String,
  internal val sksl: String,
  internal val category: ShaderCategory,
  internal val skipLint: Boolean = false,
) : MirageShader<P>(name, uniformsFactory) {

  final override fun runsSameProgram(other: MirageShader<*>): Boolean = this === other ||
    (
      other is FilterShader<*> &&
        name == other.name &&
        agsl == other.agsl &&
        sksl == other.sksl &&
        category == other.category &&
        skipLint == other.skipLint
      )

  final override fun hashCode(): Int {
    var result = name.hashCode()
    result = result * 31 + agsl.hashCode()
    result = result * 31 + sksl.hashCode()
    result = result * 31 + category.hashCode()
    result = result * 31 + skipLint.hashCode()
    return result
  }

  final override fun toString(): String =
    "FilterShader(name=$name, category=$category, agsl=${agsl.length} chars, sksl=${sksl.length} chars)"
}

/**
 * A point-wise color transform. The author writes only `half4 kernel(float2 p, half4 src)`; codegen
 * wraps it with the uniform declarations and the content-sampling `main`. Build via [MirageShader.colorize].
 */
@ExperimentalMirage
public class ColorizeShader<P : ShaderUniforms> internal constructor(
  name: String,
  uniformsFactory: () -> P,
  agsl: String,
  sksl: String,
) : FilterShader<P>(name, uniformsFactory, agsl, sksl, ShaderCategory.Colorize)

/**
 * A free-access composite kernel. The author writes `half4 main(float2 xy)` directly; codegen
 * supplies only the uniform declarations and the shared lens preamble. Use for shared-intermediate
 * effects (specular, chromatic thin-film). Build via [MirageShader.composite] (or [MirageShader.raw] for the
 * no-codegen escape hatch).
 */
@ExperimentalMirage
public class CompositeShader<P : ShaderUniforms> internal constructor(
  name: String,
  uniformsFactory: () -> P,
  agsl: String,
  sksl: String,
  skipLint: Boolean = false,
) : FilterShader<P>(name, uniformsFactory, agsl, sksl, ShaderCategory.Composite, skipLint)

/**
 * A content-free generator for an overlay (declared via [MirageScope.overlay]). The
 * kernel synthesizes pixels from uniforms only — there is no `content` sampler, so referencing
 * content is a compile error. Deliberately **not** a [FilterShader]: the type system blocks it from
 * the content-filtering path. Its category is implicitly [Generate][ShaderCategory.Generate]. Build
 * via [MirageShader.generate].
 *
 * @property agsl The Android (AGSL) `main` body.
 * @property sksl The Skia (SKSL) `main` body for the skiko platforms.
 */
@ExperimentalMirage
public class GeneratorShader<P : ShaderUniforms> internal constructor(
  name: String,
  uniformsFactory: () -> P,
  internal val agsl: String,
  internal val sksl: String,
) : MirageShader<P>(name, uniformsFactory) {

  override fun runsSameProgram(other: MirageShader<*>): Boolean = this === other ||
    (
      other is GeneratorShader<*> &&
        name == other.name &&
        agsl == other.agsl &&
        sksl == other.sksl
      )

  override fun hashCode(): Int {
    var result = name.hashCode()
    result = result * 31 + agsl.hashCode()
    result = result * 31 + sksl.hashCode()
    return result
  }

  override fun toString(): String =
    "GeneratorShader(name=$name, agsl=${agsl.length} chars, sksl=${sksl.length} chars)"
}
