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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.unit.Dp
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.Kernel
import com.skydoves.cloudy.edsl.KernelCache
import com.skydoves.cloudy.edsl.ShaderModule
import com.skydoves.cloudy.edsl.Shape
import com.skydoves.cloudy.edsl.trace

/**
 * The uniforms that a body declared while it ran, in the order of the calls. [sources] tells where the value
 * of each one comes from.
 */
internal class ScopeUniforms : ShaderUniforms() {
  val sources: MutableList<() -> Any?> = mutableListOf()
  private val declarations = mutableListOf<ScopeUniforms.() -> Unit>()

  /** The same uniforms with handles of their own, for a stage. */
  fun copy(): ScopeUniforms = ScopeUniforms().also { copy -> declarations.forEach { it(copy) } }

  fun float(source: () -> Float): Float1 = Float1(add(uniform(0f), source) { float(source) }.e)

  fun offset(source: () -> Offset): Float2 =
    Float2(add(uniform(Offset.Zero), source) { offset(source) }.e)

  fun size(source: () -> Size): Float2 = Float2(add(uniform(Size.Zero), source) { size(source) }.e)

  fun color(source: () -> Color): Half4 =
    Half4(add(uniformColor(Color.Transparent), source) { color(source) }.e)

  fun array(size: Int, source: () -> FloatArray): UniformFloatArray =
    add(uniform(FloatArray(size)), source) { array(size, source) }

  fun image(tileMode: TileMode, source: () -> ImageBitmap?): UniformTexture =
    add(texture(null, tileMode), source) { image(tileMode, source) }

  private fun <H : UniformHandle> add(
    provider: UniformProvider<H>,
    source: () -> Any?,
    declareAgain: ScopeUniforms.() -> Unit,
  ): H {
    declarations += declareAgain
    sources += source
    return provider.register("_u${sources.lastIndex}")
  }
}

/** A value of the composition that made the modifier. */
internal data class FixedSource<T>(private val value: T) : () -> T {
  override fun invoke(): T = value
}

/** The numbers that [KernelCache] found to change. */
private data class ChangedNumbers(private val numbers: List<Float>) : () -> FloatArray {
  override fun invoke(): FloatArray = numbers.toFloatArray()
}

internal class IntSource(val value: () -> Int) : () -> Float {
  override fun invoke(): Float = value().toFloat()
}

internal class DpSource(val value: () -> Dp) : () -> Float {
  override fun invoke(): Float = value().value
}

/** The uniforms block of a shader that brings its own values: writes each source into its handle. */
internal class SourceBinding(private val sources: List<() -> Any?>) : (ShaderUniforms) -> Unit {
  override fun invoke(uniforms: ShaderUniforms) {
    uniforms.handles.forEachIndexed { i, handle ->
      val value = sources[i]()
      when (handle) {
        is UniformFloat -> handle.value = value as Float
        is UniformOffset -> handle.value = value as Offset
        is UniformSize -> handle.value = value as Size
        is UniformColor -> handle.value = value as Color
        is UniformFloatArray -> handle.value = value as FloatArray
        is UniformTexture -> handle.value = value as ImageBitmap?
        is UniformInt1, is UniformVec3, is UniformVec4 -> error("no scope declares $handle")
      }
    }
  }

  override fun equals(other: Any?): Boolean = this === other ||
    (
      other is SourceBinding && sources.size == other.sources.size &&
        sources.indices.all { sources[it] sameAs other.sources[it] }
      )

  override fun hashCode(): Int = sources.size

  /** An equal lambda, such as a bound reference, can read another object, so lambdas are the same or not. */
  private infix fun (() -> Any?).sameAs(other: () -> Any?): Boolean =
    this === other || when (this) {
      is FixedSource<*>, is ChangedNumbers -> this == other
      is IntSource -> other is IntSource && value === other.value
      is DpSource -> other is DpSource && value === other.value
      else -> false
    }
}

/** A recorded body, before it becomes a filter or an overlay. */
internal class RecordedBody(val source: String, val shape: Shape, val uniforms: ScopeUniforms)

/** Runs [body] with a new [scope]. [write] prints the kernel, given the names of the uniforms. */
internal fun <S : ShaderScope> recordBody(
  kind: String,
  scope: () -> S,
  body: S.() -> Half4,
  write: (ShaderModule, uniformNames: List<String>) -> String,
): RecordedBody {
  // The scope needs the open trace for its arguments, and the trace needs the uniforms of the scope.
  val uniforms = ScopeUniforms()
  val (result, context) = trace(uniforms, takesAnyNumber = true) { scope().body() }
  val kernel: Kernel = KernelCache.kernelOf(kind, context, result.e) { module, lifted ->
    val names = uniforms.schemaEntries.map { it.name }
    write(module, if (lifted > 0) names + "_u${names.size}" else names)
  }
  if (kernel.lifted.isNotEmpty()) uniforms.array(kernel.lifted.size, ChangedNumbers(kernel.lifted))
  return RecordedBody(kernel.source, kernel.shape, uniforms)
}
