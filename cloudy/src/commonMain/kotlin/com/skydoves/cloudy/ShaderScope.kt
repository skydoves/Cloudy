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
@file:OptIn(ExperimentalMirage::class, ExperimentalTypeInference::class)

package com.skydoves.cloudy

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.unit.Dp
import com.skydoves.cloudy.edsl.Bool
import com.skydoves.cloudy.edsl.BranchBuilder
import com.skydoves.cloudy.edsl.Content
import com.skydoves.cloudy.edsl.ContentScope
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Float3
import com.skydoves.cloudy.edsl.Float4
import com.skydoves.cloudy.edsl.Half1
import com.skydoves.cloudy.edsl.Half3
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.IfStatement
import com.skydoves.cloudy.edsl.KERNEL_COLOR
import com.skydoves.cloudy.edsl.LoopIndex
import com.skydoves.cloudy.edsl.MAIN_POSITION
import com.skydoves.cloudy.edsl.MirageWhenDsl
import com.skydoves.cloudy.edsl.ShaderFunctions
import com.skydoves.cloudy.edsl.ShaderLocal
import com.skydoves.cloudy.edsl.ShaderType
import com.skydoves.cloudy.edsl.ShaderValue
import com.skydoves.cloudy.edsl.WhenScope
import com.skydoves.cloudy.edsl.activeTrace
import com.skydoves.cloudy.edsl.functionArgument
import kotlin.experimental.ExperimentalTypeInference
import kotlin.jvm.JvmName
import com.skydoves.cloudy.edsl.Else as elseValue
import com.skydoves.cloudy.edsl.If as ifStatement
import com.skydoves.cloudy.edsl.When as whenValue
import com.skydoves.cloudy.edsl.branch as branchValue
import com.skydoves.cloudy.edsl.color as colorValue
import com.skydoves.cloudy.edsl.eval as evalTexture
import com.skydoves.cloudy.edsl.get as element
import com.skydoves.cloudy.edsl.guard as guardStatement
import com.skydoves.cloudy.edsl.local as localVariable
import com.skydoves.cloudy.edsl.loop as loopStatement
import com.skydoves.cloudy.edsl.luma as lumaOf
import com.skydoves.cloudy.edsl.mirageDensity as densityUniform
import com.skydoves.cloudy.edsl.mirageResolution as resolutionUniform
import com.skydoves.cloudy.edsl.mirageTime as timeUniform
import com.skydoves.cloudy.edsl.sdRoundedBox as roundedBox
import com.skydoves.cloudy.edsl.select as selectValue

private const val FORGOT_UNIFORM: String =
  "A shader cannot calculate with a lambda. Pass it through uniform, as in uniform(strength)."

/** Keeps the scopes of a pipeline and of a shader body apart, so that a body cannot start another shader. */
@DslMarker
@Target(AnnotationTarget.CLASS)
@ExperimentalMirage
public annotation class ShaderDsl

/**
 * What the body of every shader can use: [uniform] for the values of the app, [resolution], [mirageTime] and
 * [mirageDensity], and the functions of the shader language.
 *
 * The body is ordinary Kotlin that records a shader. It runs whenever the modifier is made, and the shader is
 * compiled only when the body records something new. A function that belongs to shaders can extend a scope:
 * ```kotlin
 * fun ImageFilterScope.shifted(p: Float2): Half4 = content(p + 4f)
 * ```
 */
@ShaderDsl
@ExperimentalMirage
public abstract class ShaderScope internal constructor() : ShaderFunctions() {

  internal val uniforms: ScopeUniforms = activeTrace().uniforms as ScopeUniforms

  /** The size of the content in px. */
  public val resolution: Float2 get() = resolutionUniform

  /** The seconds of the [MirageClock]. A shader that reads it draws every frame. */
  public val mirageTime: Float1 get() = timeUniform

  /** Pixels per dp. A [Dp] that comes through [uniform] is in px already. */
  public val mirageDensity: Float1 get() = densityUniform

  /**
   * Brings a number of the app into the shader. [value] runs on every draw. A state that it reads draws again
   * without a recomposition, and no value compiles the shader again:
   * ```kotlin
   * fun Modifier.dim(amount: () -> Float) = mirage {
   *   imageFilter { content(xy) * uniform(amount) }
   * }
   * ```
   * A number that the body calculates with directly works too. A change of it needs a recomposition, and the
   * first change a second shader.
   *
   * Do not `remember` a modifier or a filter whose [value] reads a parameter: it would keep the first one.
   */
  @OverloadResolutionByLambdaReturnType
  @JvmName("uniformFloat")
  public fun uniform(value: () -> Float): Float1 = uniforms.float(value)

  /** Brings a whole number of the app into the shader. See the first [uniform]. */
  @OverloadResolutionByLambdaReturnType
  @JvmName("uniformInt")
  public fun uniform(value: () -> Int): Float1 = uniforms.float(IntSource(value))

  /** Brings a length of the app into the shader, in px. See the first [uniform]. */
  @OverloadResolutionByLambdaReturnType
  @JvmName("uniformDp")
  public fun uniform(value: () -> Dp): Float1 = uniforms.float(DpSource(value)) * mirageDensity

  /** Brings a position or a direction of the app into the shader. See the first [uniform]. */
  @OverloadResolutionByLambdaReturnType
  @JvmName("uniformOffset")
  public fun uniform(value: () -> Offset): Float2 = uniforms.offset(value)

  /** Brings a size of the app into the shader. See the first [uniform]. */
  @OverloadResolutionByLambdaReturnType
  @JvmName("uniformSize")
  public fun uniform(value: () -> Size): Float2 = uniforms.size(value)

  /**
   * Brings a color of the app into the shader. It is not multiplied by its alpha, unlike the content. See the
   * first [uniform].
   */
  @OverloadResolutionByLambdaReturnType
  @JvmName("uniformColor")
  public fun uniform(value: () -> Color): Half4 = uniforms.color(value)

  /** Brings the number of this composition into the shader. Another one does not compile it again. */
  public fun uniform(value: Float): Float1 = uniforms.float(FixedSource(value))

  /** See [uniform] of a number. */
  public fun uniform(value: Int): Float1 = uniforms.float(FixedSource(value.toFloat()))

  /** See [uniform] of a number. The shader gets px. */
  public fun uniform(value: Dp): Float1 = uniforms.float(FixedSource(value.value)) * mirageDensity

  /** See [uniform] of a number. */
  public fun uniform(value: Offset): Float2 = uniforms.offset(FixedSource(value))

  /** See [uniform] of a number. */
  public fun uniform(value: Size): Float2 = uniforms.size(FixedSource(value))

  /** See [uniform] of a number. The color is not multiplied by its alpha. */
  public fun uniform(value: Color): Half4 = uniforms.color(FixedSource(value))

  /** Brings [size] numbers of the app into the shader. [values] runs on every draw and returns that many. */
  public fun uniformArray(size: Int, values: () -> FloatArray): ShaderArray =
    ShaderArray(uniforms.array(size, values))

  /**
   * Brings an image that the shader reads into it, such as noise or a mask. It is not the look of a surface
   * that `Modifier.cloudy(sky, texture)` takes, which is a [CloudyTexture].
   *
   * [image] runs on every draw, and `null` reads as transparent. Android 10 to 12L skip a shader with an image.
   *
   * An image counts as the same one until [image] returns another object. A glass over another sky does not
   * notice when the pixels of one [ImageBitmap] change.
   */
  public fun texture(
    tileMode: TileMode = TileMode.Clamp,
    image: () -> ImageBitmap?,
  ): ShaderTexture = ShaderTexture(uniforms.image(tileMode, image))

  /** [ifTrue] where [condition] is true, else [ifFalse]. The shader may compute both, unlike [branch]. */
  public fun select(condition: Bool, ifTrue: Float, ifFalse: Float): Float1 =
    selectValue(condition, ifTrue, ifFalse)

  /** See the first [select]. */
  public fun select(condition: Bool, ifTrue: Float1, ifFalse: Float1): Float1 =
    selectValue(condition, ifTrue, ifFalse)

  /** See the first [select]. */
  public fun select(condition: Bool, ifTrue: Float2, ifFalse: Float2): Float2 =
    selectValue(condition, ifTrue, ifFalse)

  /** See the first [select]. */
  public fun select(condition: Bool, ifTrue: Float3, ifFalse: Float3): Float3 =
    selectValue(condition, ifTrue, ifFalse)

  /** See the first [select]. */
  public fun select(condition: Bool, ifTrue: Float4, ifFalse: Float4): Float4 =
    selectValue(condition, ifTrue, ifFalse)

  /** See the first [select]. */
  public fun select(condition: Bool, ifTrue: Half1, ifFalse: Half1): Half1 =
    selectValue(condition, ifTrue, ifFalse)

  /** See the first [select]. */
  public fun select(condition: Bool, ifTrue: Half3, ifFalse: Half3): Half3 =
    selectValue(condition, ifTrue, ifFalse)

  /** See the first [select]. */
  public fun select(condition: Bool, ifTrue: Half4, ifFalse: Half4): Half4 =
    selectValue(condition, ifTrue, ifFalse)

  /** See the first [select]. */
  public fun select(condition: Bool, ifTrue: Bool, ifFalse: Bool): Bool =
    selectValue(condition, ifTrue, ifFalse)

  /** This color with another [rgb] or [a]. It does not multiply [rgb] by a new [a]. */
  public fun Half4.copy(rgb: Half3 = this.rgb, a: Half1 = this.a): Half4 = half4(rgb, a)

  /** The brightness of [color], with the weights of Rec. 709. */
  public fun luma(color: Half3): Half1 = lumaOf(color)

  /** The color [color] as a constant. Use [uniform] for one that changes. */
  public fun color(color: Color): Half4 = colorValue(color)

  /** The signed distance to a box with rounded corners, see [com.skydoves.cloudy.edsl.sdRoundedBox]. */
  public fun sdRoundedBox(p: Float2, halfDim: Float2, r: Float1): Float1 = roundedBox(p, halfDim, r)

  /** A variable that an [If] or a [loop] can change: `var c by local(content(xy))`. */
  public fun local(initial: Float1): ShaderLocal<Float1> = localVariable(initial)

  /** See the first [local]. */
  public fun local(initial: Float2): ShaderLocal<Float2> = localVariable(initial)

  /** See the first [local]. */
  public fun local(initial: Float3): ShaderLocal<Float3> = localVariable(initial)

  /** See the first [local]. */
  public fun local(initial: Float4): ShaderLocal<Float4> = localVariable(initial)

  /** See the first [local]. */
  public fun local(initial: Half1): ShaderLocal<Half1> = localVariable(initial)

  /** See the first [local]. */
  public fun local(initial: Half3): ShaderLocal<Half3> = localVariable(initial)

  /** See the first [local]. */
  public fun local(initial: Half4): ShaderLocal<Half4> = localVariable(initial)

  /** See the first [local]. */
  public fun local(initial: Bool): ShaderLocal<Bool> = localVariable(initial)

  /** Runs [block] where [condition] is true, see [com.skydoves.cloudy.edsl.If]. */
  public fun If(condition: Bool, block: () -> Unit): IfStatement = ifStatement(condition, block)

  /** Ends the shader with a color where [condition] is true, see [com.skydoves.cloudy.edsl.guard]. */
  public fun guard(condition: Bool, value: () -> Half4): Unit = guardStatement(condition, value)

  /** One of two values that are computed only when they are needed, see [com.skydoves.cloudy.edsl.branch]. */
  public fun <T : ShaderValue> branch(condition: Bool, ifTrue: () -> T): BranchBuilder<T> =
    branchValue(condition, ifTrue)

  /** The other value of a [branch]. */
  public infix fun <T : ShaderValue> BranchBuilder<T>.Else(ifFalse: () -> T): T =
    this.elseValue(ifFalse)

  /** The value of the first case that is true, see [com.skydoves.cloudy.edsl.When]. */
  public fun <T : ShaderValue> When(block: (@MirageWhenDsl WhenScope<T>).() -> T): T =
    whenValue(block)

  /** Repeats [body] up to [count] times, see [com.skydoves.cloudy.edsl.loop]. */
  public fun loop(count: Float1, maxIterations: Int, body: (index: LoopIndex) -> Unit): Unit =
    loopStatement(count, maxIterations, body)

  // Without these, the compiler lists every operator and does not say what is missing.

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun <T : ShaderValue> T.plus(value: () -> Float): T = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun <T : ShaderValue> (() -> Float).plus(value: T): T = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun Float.plus(value: () -> Float): Float1 = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun (() -> Float).plus(value: Float): Float1 = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun <T : ShaderValue> T.minus(value: () -> Float): T = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun <T : ShaderValue> (() -> Float).minus(value: T): T = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun Float.minus(value: () -> Float): Float1 = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun (() -> Float).minus(value: Float): Float1 = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun <T : ShaderValue> T.times(value: () -> Float): T = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun <T : ShaderValue> (() -> Float).times(value: T): T = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun Float.times(value: () -> Float): Float1 = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun (() -> Float).times(value: Float): Float1 = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun <T : ShaderValue> T.div(value: () -> Float): T = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun <T : ShaderValue> (() -> Float).div(value: T): T = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun Float.div(value: () -> Float): Float1 = error(FORGOT_UNIFORM)

  @Deprecated(FORGOT_UNIFORM, level = DeprecationLevel.ERROR)
  public operator fun (() -> Float).div(value: Float): Float1 = error(FORGOT_UNIFORM)
}

/** The scope of an image filter, which draws the pixel at [xy] from any part of the [content]. */
@ExperimentalMirage
public class ImageFilterScope internal constructor() : ShaderScope() {
  /** The position of the pixel in px. */
  public val xy: Float2 = Float2(functionArgument(MAIN_POSITION, ShaderType.Float2))

  /** The content below the filter. `content(xy)` is its color at a position. */
  public val content: ContentScope get() = Content
}

/** The scope of a color filter, which gives a pixel with the color [src] another one. */
@ExperimentalMirage
public class ColorFilterScope internal constructor() : ShaderScope() {
  /** The color of the pixel, multiplied by its alpha. */
  public val src: Half4 = Half4(functionArgument(KERNEL_COLOR, ShaderType.Half4))
}

/** The scope of an overlay, which draws over the pixel at [xy] without reading the content. */
@ExperimentalMirage
public class OverlayScope internal constructor() : ShaderScope() {
  /** The position of the pixel in px. */
  public val xy: Float2 = Float2(functionArgument(MAIN_POSITION, ShaderType.Float2))
}

/** Numbers of the app in a shader: `weights[3]`, or `weights[i]` in a [loop][ShaderScope.loop]. */
@ExperimentalMirage
public class ShaderArray internal constructor(private val handle: UniformFloatArray) {
  /** How many numbers there are. */
  public val size: Int get() = handle.size

  /** The number at [index]. */
  public operator fun get(index: Int): Float1 = handle.element(index)

  /** The number at the [index] of a loop that runs at most [size] times. */
  public operator fun get(index: LoopIndex): Float1 = handle.element(index)
}

/** An image of the app in a shader: `noise(position)` is its color at a position in its own pixels. */
@ExperimentalMirage
public class ShaderTexture internal constructor(private val handle: UniformTexture) {
  /** The color at [position]. */
  public operator fun invoke(position: Float2): Half4 = handle.evalTexture(position)
}
