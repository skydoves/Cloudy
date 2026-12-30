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

import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.unit.Dp
import com.skydoves.cloudy.edsl.Content
import com.skydoves.cloudy.edsl.ContentScope
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.KERNEL_COLOR
import com.skydoves.cloudy.edsl.MAIN_POSITION
import com.skydoves.cloudy.edsl.ShaderModule
import com.skydoves.cloudy.edsl.ShaderType
import com.skydoves.cloudy.edsl.emitColorFilterKernel
import com.skydoves.cloudy.edsl.emitMain
import com.skydoves.cloudy.edsl.functionArgument
import com.skydoves.cloudy.edsl.trace
import com.skydoves.cloudy.internal.ShaderCategory
import com.skydoves.cloudy.internal.sameDefaults

/**
 * A named mirage shader: a shader effect paired with the [ShaderUniforms] subclass that declares its
 * uniforms. A shader is the authored front end — its kernel plus its uniform schema — that the
 * compiler later lowers into a per-dialect [CompiledProgram][com.skydoves.cloudy.internal.CompiledProgram].
 *
 * Build one with the [Companion] factories ([imageFilter], [colorFilter], [generate], [raw]) rather than
 * constructing subtypes directly; the constructors are `internal` so new fields can be added without
 * breaking callers.
 *
 * ## Equality
 * Equality compares the program (name, kernel sources and category), uniform defaults and
 * whether the factory comes directly from [snapshotUniforms]. Switching to or from that factory
 * changes how nodes share uniforms, so [equals] must notice the switch even when the program and
 * defaults stay the same. Rebuilding a factory with the same behavior and defaults keeps a shader
 * equal because the factory itself is not compared. The
 * `colorMatrix` of a [color filter][colorFilter] and the `contentBlur` of an [image filter][imageFilter] are
 * lambdas too, and shaders with different ones differ.
 *
 * All backends share compiled programs for the same source, category and raw status, even when
 * defaults differ. [runsSameProgram] ignores the defaults, the
 * color matrix and the blur.
 *
 * @param P The [ShaderUniforms] subclass declaring this shader's uniforms.
 * @property name Stable identifier used in cache keys and diagnostics.
 * @property uniformsFactory Creates uniforms for a stage. Reusing a modifier retains this object.
 *   Pass [snapshotUniforms] directly to construct separate instances from a captured array.
 *   Factory identity is ignored by [equals].
 */
@ExperimentalMirage
public sealed class MirageShader<P : ShaderUniforms> protected constructor(
  public val name: String,
  internal val uniformsFactory: () -> P,
) {
  internal val usesSnapshot: Boolean get() = uniformsFactory is SnapshotFactory<*>

  /** Read only by [equals], which needs the declared defaults and never writes the handles. */
  private val declaredUniforms: P by lazy(uniformsFactory)

  /** Whether [other] lowers to the same program, whatever uniform defaults it declares. */
  internal abstract fun runsSameProgram(other: MirageShader<*>): Boolean

  final override fun equals(other: Any?): Boolean = this === other ||
    (
      other is MirageShader<*> &&
        usesSnapshot == other.usesSnapshot &&
        runsSameProgram(other) &&
        (this as? FilterShader<*>)?.colorMatrix == (other as? FilterShader<*>)?.colorMatrix &&
        (this as? FilterShader<*>)?.contentBlur == (other as? FilterShader<*>)?.contentBlur &&
        sameDefaults(declaredUniforms, other.declaredUniforms)
      )

  /** Hashing the program and reuse behavior does not invoke the uniforms factory. */
  abstract override fun hashCode(): Int

  /**
   * The companion is a separate ABI class (MirageShader$Companion); the marker on the outer class does not
   * reach it, so it carries its own to stay out of the stable dumps.
   */
  @ExperimentalMirage
  public companion object {
    /**
     * Creates a filter that draws each pixel from any part of the content. [body] returns the color of the
     * pixel at `xy` and brings the values of the app in with [uniform][ShaderScope.uniform]:
     * ```kotlin
     * fun shift(distance: () -> Dp): MirageFilter = MirageShader.imageFilter {
     *   content(xy + float2(uniform(distance), 0f))
     * }
     * ```
     * Making the filter again at each recomposition compiles nothing: a body that records the same uses the
     * same shader. Do not put it in a `remember`, which would keep the values of the first composition.
     *
     * To use a shader in one place only, write [MirageScope.imageFilter] there. For a public shader with many
     * parameters, declare them in a [ShaderUniforms] class instead: a new one then does not change the
     * signature of a function, and the caller sets only the ones it needs.
     */
    public fun imageFilter(body: ImageFilterScope.() -> Half4): MirageFilter {
      val recorded = recordBody("image", ::ImageFilterScope, body) { module, uniformNames ->
        emitMain(module, uniformNames, declaresContent = true)
      }
      return filterOf("imageFilter", recorded) { name, source ->
        ImageFilterShader(name, recorded.uniforms::copy, source, source)
      }
    }

    /**
     * Creates a filter that gives each pixel another color. [body] works as for [imageFilter], but gets the
     * color `src` of the pixel instead of the content.
     *
     * @param colorMatrix Draws the filter where the shader cannot run, see the [colorFilter] with uniforms.
     *   It runs on every draw that needs it.
     */
    public fun colorFilter(
      colorMatrix: (() -> ColorMatrix)? = null,
      body: ColorFilterScope.() -> Half4,
    ): MirageFilter {
      val recorded =
        recordBody("color", ::ColorFilterScope, body) { module, uniformNames ->
          emitColorFilterKernel(module, uniformNames)
        }
      return filterOf("colorFilter", recorded) { name, source ->
        val matrix = colorMatrix?.let(::SourceMatrix)
        ColorFilterShader(name, recorded.uniforms::copy, source, source, matrix)
      }
    }

    private fun filterOf(
      kind: String,
      recorded: RecordedBody,
      shader: (name: String, source: String) -> FilterShader<ScopeUniforms>,
    ) = MirageFilter(
      shader(nameOf(kind, recorded.source), recorded.source),
      SourceBinding(recorded.uniforms.sources),
      recorded.shape,
    )

    /** Tells the shaders without a name apart in a message, as in `imageFilter 3f2a91c0`. */
    internal fun nameOf(kind: String, source: String): String =
      "$kind ${source.hashCode().toUInt().toString(16)}"

    /**
     * Creates a shader that draws each pixel from any part of the content.
     *
     * [body] runs once, when the shader is built, and records the shader.
     * Its receiver is the shader's [ShaderUniforms]. It gets the content to sample with
     * `content.eval(position)` and the position `xy` of the pixel in px, and returns the color:
     * ```kotlin
     * val Shift = MirageShader.imageFilter("shift", ::ShiftUniforms) { content, xy ->
     *   content.eval(xy + offset)
     * }
     * ```
     *
     * A body that reads a few points out of a large area picks up single strokes of a text, and its colors
     * jump while the content scrolls. Pass [contentBlur] to let every point stand for the area around it:
     * ```kotlin
     * // `cell` is a uniform with a size in dp
     * val Cells = MirageShader.imageFilter(
     *   name = "cells",
     *   uniformsFactory = ::CellUniforms,
     *   contentBlur = { (cell.value / 2).dp },
     * ) { content, xy ->
     *   val size = cell * mirageDensity
     *   val middle = (floor(xy / size) + 0.5f) * size
     *   content.eval(clamp(middle, float2(0.5f), mirageResolution - 0.5f))
     * }
     * ```
     *
     * @param name Stable identifier for cache keys and error messages.
     * @param uniformsFactory Creates the shader's [ShaderUniforms]; see [MirageShader.uniformsFactory].
     * @param contentBlur The radius of a blur that the content gets before [body] reads it, on the same scale
     *   as the radius of [cloudy]. It runs on every draw, after the uniforms are set. It does not know the
     *   density of the screen, so keep the size that it depends on in dp. A radius that is not above `0` does
     *   not blur, and one above 920 px counts as 920 px. At its edges the content goes on with its outermost
     *   pixels, or on Android 10 to 12L with the average of a few of them for a wide blur. The blur costs GPU
     *   time in every frame that draws the filter again.
     */
    public fun <P : ShaderUniforms> imageFilter(
      name: String,
      uniformsFactory: () -> P,
      contentBlur: (P.() -> Dp)? = null,
      body: P.(content: ContentScope, xy: Float2) -> Half4,
    ): ImageFilterShader<P> {
      val kernel = emitMain(
        traceBody(uniformsFactory) { body(Content, XY_ARGUMENT) },
        uniformNames(uniformsFactory),
        declaresContent = true,
      )
      return ImageFilterShader(
        name,
        uniformsFactory,
        agsl = kernel,
        sksl = kernel,
        contentBlur = contentBlur,
      )
    }

    /**
     * Creates a shader that draws each pixel from its own color, for a tint or a grade. [body] works as
     * for [imageFilter], but gets the color `src` of the pixel instead of the content.
     *
     * Android 6 to 9 cannot run the shader, and Android 10 to 12L can run it only over a [Sky]. When a
     * color matrix gives the same colors as [body], pass it as [colorMatrix] to draw the filter there too:
     * ```kotlin
     * val Fade = MirageShader.colorFilter(
     *   name = "fade",
     *   uniformsFactory = ::FadeUniforms,
     *   colorMatrix = { ColorMatrix().apply { setToSaturation(1f - amount.value) } },
     * ) { src ->
     *   half4(mix(src.rgb, half3(luma(src.rgb)), amount), src.a)
     * }
     * ```
     * The matrix works on colors that are not multiplied by alpha, and `src` is. To match on translucent
     * pixels, multiply what [body] adds to a color by `src.a`. The last column of the matrix is that
     * addition, in 0 to 255.
     *
     * Over a sky on Android 10 to 12L, the matrix draws only when no filter of the pipeline runs as a
     * shader.
     *
     * @param name Stable identifier for cache keys and error messages.
     * @param uniformsFactory Creates the shader's [ShaderUniforms]; see [MirageShader.uniformsFactory].
     * @param colorMatrix Creates the matrix from the current uniform values, on every draw that needs it.
     *   Read them with `value`, unlike in [body]. The library does not check that both give the same
     *   colors. `null`, the default, leaves the filter out where the shader cannot run.
     */
    public fun <P : ShaderUniforms> colorFilter(
      name: String,
      uniformsFactory: () -> P,
      colorMatrix: (P.() -> ColorMatrix)? = null,
      body: P.(src: Half4) -> Half4,
    ): ColorFilterShader<P> {
      val kernel = emitColorFilterKernel(
        traceBody(uniformsFactory) { body(SRC_ARGUMENT) },
        uniformNames(uniformsFactory),
      )
      return ColorFilterShader(name, uniformsFactory, agsl = kernel, sksl = kernel, colorMatrix)
    }

    /**
     * Creates a shader for an [overlay][MirageScope.overlay], which draws over the content without
     * reading it. [body] works as for [imageFilter], but gets only the position `xy`.
     *
     * @param name Stable identifier for cache keys and error messages.
     * @param uniformsFactory Creates the shader's [ShaderUniforms]; see [MirageShader.uniformsFactory].
     */
    public fun <P : ShaderUniforms> generate(
      name: String,
      uniformsFactory: () -> P,
      body: P.(xy: Float2) -> Half4,
    ): GeneratorShader<P> {
      val kernel = emitMain(
        traceBody(uniformsFactory) { body(XY_ARGUMENT) },
        uniformNames(uniformsFactory),
        declaresContent = false,
      )
      return generate(name, uniformsFactory, agsl = kernel, sksl = kernel)
    }

    /**
     * Creates an image filter from source text that defines `half4 main(float2 xy)`. The uniforms, the
     * `content` shader and the shared lens functions are declared for it.
     *
     * @param name Stable identifier for cache keys and error messages.
     * @param uniformsFactory Creates the shader's [ShaderUniforms]; see [MirageShader.uniformsFactory].
     * @param agsl The source for Android.
     * @param sksl The source for iOS, macOS, Desktop and Wasm. Both languages are the same for most
     *   shaders, so it defaults to [agsl].
     * @param contentBlur Blurs the content before the shader reads it, see the other [imageFilter].
     */
    public fun <P : ShaderUniforms> imageFilter(
      name: String,
      uniformsFactory: () -> P,
      agsl: String,
      sksl: String = agsl,
      contentBlur: (P.() -> Dp)? = null,
    ): ImageFilterShader<P> =
      ImageFilterShader(name, uniformsFactory, agsl, sksl, contentBlur = contentBlur)

    /**
     * Creates a color filter from source text that defines `half4 kernel(float2 p, half4 src)`: the
     * position in px and the color of one pixel. The uniforms are declared for it. Sampling `content`
     * throws a [MirageShaderException][com.skydoves.cloudy.edsl.MirageShaderException].
     *
     * @param name Stable identifier for cache keys and error messages.
     * @param uniformsFactory Creates the shader's [ShaderUniforms]; see [MirageShader.uniformsFactory].
     * @param agsl The source for Android.
     * @param sksl The source for iOS, macOS, Desktop and Wasm; the same as [agsl] by default.
     * @param colorMatrix Draws the filter where the shader cannot run, see the other [colorFilter].
     */
    public fun <P : ShaderUniforms> colorFilter(
      name: String,
      uniformsFactory: () -> P,
      agsl: String,
      sksl: String = agsl,
      colorMatrix: (P.() -> ColorMatrix)? = null,
    ): ColorFilterShader<P> = ColorFilterShader(name, uniformsFactory, agsl, sksl, colorMatrix)

    /**
     * Creates an overlay from source text that defines `half4 main(float2 xy)`. The uniforms and the
     * shared lens functions are declared for it. Sampling `content` throws a
     * [MirageShaderException][com.skydoves.cloudy.edsl.MirageShaderException].
     *
     * @param name Stable identifier for cache keys and error messages.
     * @param uniformsFactory Creates the shader's [ShaderUniforms]; see [MirageShader.uniformsFactory].
     * @param agsl The source for Android.
     * @param sksl The source for iOS, macOS, Desktop and Wasm; the same as [agsl] by default.
     */
    public fun <P : ShaderUniforms> generate(
      name: String,
      uniformsFactory: () -> P,
      agsl: String,
      sksl: String = agsl,
    ): GeneratorShader<P> = GeneratorShader(name, uniformsFactory, agsl, sksl)

    /** The uniform identifiers, in declaration (= bind) order, of a probe minted from [uniformsFactory]. */
    private fun <P : ShaderUniforms> uniformNames(uniformsFactory: () -> P): List<String> =
      uniformsFactory().schemaEntries.map { it.name }

    /**
     * Runs [body] against a fresh probe [ShaderUniforms] under one [trace], returning the recorded
     * kernel. The probe is discarded; the emitted source depends only on the uniform *schema* (slots),
     * not any per-instance default, so a probe at its own defaults yields the same text as any live
     * instance would.
     */
    private fun <P : ShaderUniforms> traceBody(
      uniformsFactory: () -> P,
      body: P.() -> Half4,
    ): ShaderModule {
      val (result, ctx) = trace(uniformsFactory(), body = body)
      return ctx.finish(result.e)
    }

    /** The `src` pixel argument a color filter body receives. */
    private val SRC_ARGUMENT: Half4 get() = Half4(functionArgument(KERNEL_COLOR, ShaderType.Half4))

    /** The `xy` fragment-position argument an image filter or overlay body receives. */
    private val XY_ARGUMENT: Float2 get() = Float2(
      functionArgument(MAIN_POSITION, ShaderType.Float2),
    )

    /**
     * Creates a raw [FilterShader] — an escape hatch with **no codegen**.
     *
     * The dialect sources are used verbatim: the author owns the uniform declarations and must keep
     * them in sync with [P] by hand. The library does not check that the two match. Always
     * [ImageFilter][ShaderCategory.ImageFilter], since a raw kernel is assumed to access content.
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
      sksl: String = agsl,
    ): FilterShader<P> = ImageFilterShader(name, uniformsFactory, agsl, sksl, skipLint = true)
  }
}

/**
 * An [MirageShader] that filters the content it is attached to — the common supertype accepted by
 * [MirageScope.filter].
 *
 * Sealed so the compiler can branch exhaustively on the concrete filtering [category] and so new
 * filter kinds can be added without breaking callers that only construct the provided subtypes.
 *
 * @property agsl The Android (AGSL) source. For [ColorFilter][ShaderCategory.ColorFilter] this is
 *   the `kernel` function; for [ImageFilter][ShaderCategory.ImageFilter] and raw shaders it is `main`.
 * @property sksl The Skia (SKSL) counterpart of [agsl].
 * @property category The codegen category this shader lowers into.
 * @property skipLint Whether the compiler emits the source verbatim with no codegen and no lint (a
 *   raw escape-hatch shader, built via [MirageShader.raw]). A raw shader and an `imageFilter` shader with
 *   the same body compile to *different* programs (raw = source verbatim; otherwise preamble + emitted
 *   uniforms + body), so this flag is part of the cache-key identity below.
 * @property colorMatrix The matrix that draws the filter where the kernel cannot run, see
 *   [MirageShader.colorFilter]. It belongs to the shader and not to its compiled program, which every
 *   shader with the same source shares.
 * @property contentBlur The blur of the content before the kernel reads it, see
 *   [MirageShader.imageFilter].
 */
@ExperimentalMirage
public sealed class FilterShader<P : ShaderUniforms> protected constructor(
  name: String,
  uniformsFactory: () -> P,
  internal val agsl: String,
  internal val sksl: String,
  internal val category: ShaderCategory,
  internal val skipLint: Boolean = false,
  internal val colorMatrix: (P.() -> ColorMatrix)? = null,
  internal val contentBlur: (P.() -> Dp)? = null,
) : MirageShader<P>(name, uniformsFactory),
  CloudyTexture {

  /**
   * This shader as a [CloudyTexture] with the parameters that [uniforms] sets. The block runs for every draw,
   * so state that it reads redraws the texture without a recomposition.
   *
   * It is for `Modifier.cloudy(sky, texture)`. In a [mirage] block, write `filter(shader) { … }`: a shader
   * without [filter][MirageScope.filter] compiles there, but draws nothing.
   */
  public operator fun invoke(uniforms: P.() -> Unit): CloudyTexture =
    TextureWithUniforms(this, uniforms)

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
    return result * 31 + usesSnapshot.hashCode()
  }

  final override fun toString(): String =
    "FilterShader(name=$name, category=$category, agsl=${agsl.length} chars, sksl=${sksl.length} chars)"
}

/**
 * A shader that draws each pixel from its own color, without its neighbors. Build one with
 * [MirageShader.colorFilter].
 */
@ExperimentalMirage
public class ColorFilterShader<P : ShaderUniforms> internal constructor(
  name: String,
  uniformsFactory: () -> P,
  agsl: String,
  sksl: String,
  colorMatrix: (P.() -> ColorMatrix)? = null,
) : FilterShader<P>(
  name,
  uniformsFactory,
  agsl,
  sksl,
  ShaderCategory.ColorFilter,
  colorMatrix = colorMatrix,
)

/**
 * A shader that draws each pixel from any part of the content. Build one with
 * [MirageShader.imageFilter], or with [MirageShader.raw] to write the uniform declarations too.
 */
@ExperimentalMirage
public class ImageFilterShader<P : ShaderUniforms> internal constructor(
  name: String,
  uniformsFactory: () -> P,
  agsl: String,
  sksl: String,
  skipLint: Boolean = false,
  contentBlur: (P.() -> Dp)? = null,
) : FilterShader<P>(
  name,
  uniformsFactory,
  agsl,
  sksl,
  ShaderCategory.ImageFilter,
  skipLint,
  contentBlur = contentBlur,
)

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
    return result * 31 + usesSnapshot.hashCode()
  }

  override fun toString(): String =
    "GeneratorShader(name=$name, agsl=${agsl.length} chars, sksl=${sksl.length} chars)"
}
