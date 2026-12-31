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
@file:OptIn(ExperimentalMirage::class, InternalMirageValue::class)

package com.skydoves.cloudy

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import com.skydoves.cloudy.edsl.Expression
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.Float3
import com.skydoves.cloudy.edsl.Float4
import com.skydoves.cloudy.edsl.Half4
import com.skydoves.cloudy.edsl.InternalMirageValue
import com.skydoves.cloudy.edsl.MirageDiagnosticCode
import com.skydoves.cloudy.edsl.MirageShaderException
import com.skydoves.cloudy.edsl.ShaderType
import com.skydoves.cloudy.edsl.UniformRef
import com.skydoves.cloudy.edsl.currentTrace
import com.skydoves.cloudy.edsl.description
import com.skydoves.cloudy.edsl.isSameObject
import com.skydoves.cloudy.edsl.noteHashed
import com.skydoves.cloudy.internal.UniformEntry
import com.skydoves.cloudy.internal.UniformSchema
import com.skydoves.cloudy.internal.resetToDefaults
import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty

/**
 * The uniform schema of a mirage shader, declared by subclassing and writing one
 * `val <name> by uniform(...)` property per uniform.
 *
 * Each delegated property does two things at once: it names a shader uniform (the property name is
 * the uniform identifier the codegen emits) and it exposes a typed [handle][UniformHandle] the
 * caller writes each draw (`strength(8f)` or `strength.value = 8f`). Declaration order is the
 * uniform binding order — the delegate registers slots eagerly in `provideDelegate`, so the slot
 * index equals the source order with no reflection (KMP-safe).
 *
 * Reusing a modifier retains the declared uniforms object, including fields added by subclasses.
 * Pass [snapshotUniforms] directly for independent instances built from the same array snapshot.
 *
 * A handle plays two roles from one object: at draw time it carries the per-draw value and its binding
 * slot; inside a traced kernel body it *is* the shader expression that reads that uniform — the typed
 * handles ([UniformFloat] etc.) implement the matching value interface ([Float1] etc.) and hand back a
 * [UniformRef] node, so a body writes `shadow.rgb` with no lift/convert step.
 */
@ExperimentalMirage
public abstract class ShaderUniforms {

  init {
    currentTrace?.createdUniforms?.add(this)
  }

  private val registered: MutableList<UniformEntry> = mutableListOf()

  /**
   * The live handles, parallel to [registered] by declaration order (handle.slot == list index). The
   * node walks these to read each draw's current value; the schema entry at the same slot carries the
   * name / type / default. Kept alongside the entries so the two lists never drift.
   */
  private val registeredHandles: MutableList<UniformHandle> = mutableListOf()

  internal val schemaEntries: List<UniformEntry>
    get() = registered

  /** The declared handles in binding order (index == [UniformHandle.slot]). Read per draw. */
  internal val handles: List<UniformHandle>
    get() = registeredHandles

  internal fun restoreDeclaration(original: ShaderUniforms) {
    require(registered.size == original.schemaEntries.size)
    for (i in registered.indices) {
      val entry = original.schemaEntries[i]
      val current = registered[i]
      require(
        current.name == entry.name && current.glslType == entry.glslType &&
          current.isColor == entry.isColor && current.isTexture == entry.isTexture,
      )
      registered[i] = entry
      val handle = handles[i]
      if (handle is UniformTexture) {
        handle.declaredTileMode = (original.handles[i] as UniformTexture).declaredTileMode
      }
    }
    resetToDefaults(this, UniformSchema(registered))
  }

  /** Declares a `uniform float`. Handle: [UniformFloat]. */
  protected fun uniform(default: Float): UniformProvider<UniformFloat> =
    registerHandle("float", default) { UniformFloat(it, default, this) }

  /** Declares a `uniform float2` for a coordinate or direction (y-down local px). Handle: [UniformOffset]. */
  protected fun uniform(default: Offset): UniformProvider<UniformOffset> =
    registerHandle("float2", default) { UniformOffset(it, default, this) }

  /** Declares a `uniform float2` for a size. Handle: [UniformSize]. */
  protected fun uniform(default: Size): UniformProvider<UniformSize> =
    registerHandle("float2", default) { UniformSize(it, default, this) }

  /** Declares a `uniform int` (Android `setIntUniform` / skiko `uniform(Int)`). Handle: [UniformInt1]. */
  protected fun uniform(default: Int): UniformProvider<UniformInt1> =
    registerHandle("int", default) { UniformInt1(it, default, this) }

  /** Declares a `uniform float3`. Handle: [UniformVec3]. */
  protected fun uniform3(default: FloatArray): UniformProvider<UniformVec3> {
    require(default.size == 3) { "uniform3 default must have size 3, was ${default.size}" }
    return registerHandle("float3", default.copyOf()) { UniformVec3(it, default.copyOf(), this) }
  }

  /** Declares a `uniform float4`. Handle: [UniformVec4]. */
  protected fun uniform4(default: FloatArray): UniformProvider<UniformVec4> {
    require(default.size == 4) { "uniform4 default must have size 4, was ${default.size}" }
    return registerHandle("float4", default.copyOf()) { UniformVec4(it, default.copyOf(), this) }
  }

  /** Declares a fixed-length `uniform float[N]` where `N == default.size`. Handle: [UniformFloatArray]. */
  protected fun uniform(default: FloatArray): UniformProvider<UniformFloatArray> {
    require(default.isNotEmpty()) { "an array uniform needs at least one element" }
    return registerHandle("float[${default.size}]", default.copyOf()) {
      UniformFloatArray(it, default.copyOf(), this)
    }
  }

  /**
   * Declares a `layout(color) uniform vec4`. Android converts to the working color space via
   * `setColorUniform` (official guarantee); skiko writes sRGB unpremultiplied `float4` directly.
   * Handle: [UniformColor].
   */
  protected fun uniformColor(default: Color): UniformProvider<UniformColor> =
    registerHandle("float4", default, isColor = true) { UniformColor(it, default, this) }

  /**
   * Declares an image that the shader reads, such as noise, a mask or a displacement map. It is not the look
   * of a surface that `Modifier.cloudy(sky, texture)` takes, which is a [CloudyTexture].
   *
   * In the source it is a `uniform shader`. Android binds a
   * `BitmapShader` via `setInputShader`; skiko binds `Image.makeShader`. Unlike SwiftUI's one-image
   * limit, any number of textures may be declared. Handle: [UniformTexture].
   */
  protected fun texture(
    default: ImageBitmap? = null,
    tileMode: TileMode = TileMode.Clamp,
  ): UniformProvider<UniformTexture> = registerHandle("shader", default, isTexture = true) {
    UniformTexture(it, default, tileMode, this)
  }

  /**
   * Provider whose slot index is the current registration size at delegate time, so the handle and
   * its schema entry are appended together in declaration order.
   */
  private inline fun <H : UniformHandle> registerHandle(
    glslType: String,
    default: Any?,
    isColor: Boolean = false,
    isTexture: Boolean = false,
    crossinline makeHandle: (slot: Int) -> H,
  ): UniformProvider<H> = UniformProvider { name ->
    val handle = makeHandle(registered.size)
    registered += UniformEntry(name, glslType, default, isColor, isTexture)
    registeredHandles += handle
    handle
  }
}

/**
 * `PropertyDelegateProvider` that registers a uniform slot under the delegated property's name and
 * returns a read-only handle. Naming happens in `provideDelegate`, which is where the property name
 * is available without reflection.
 */
@ExperimentalMirage
public class UniformProvider<H : Any> internal constructor(
  internal val register: (name: String) -> H,
) : PropertyDelegateProvider<ShaderUniforms, ReadOnlyProperty<ShaderUniforms, H>> {

  override fun provideDelegate(
    thisRef: ShaderUniforms,
    property: KProperty<*>,
  ): ReadOnlyProperty<ShaderUniforms, H> {
    val handle = register(property.name)
    return ReadOnlyProperty { _, _ -> handle }
  }
}

/** Common contract of a uniform handle: a typed slot reference into the per-draw param buffer. */
@ExperimentalMirage
public sealed interface UniformHandle {
  /** The binding slot index, equal to the declaration order in [ShaderUniforms]. */
  public val slot: Int
}

/** The value of a uniform belongs to a draw. A shader body runs once, long before that. */
private fun UniformHandle.refuseInBody() {
  // The body may be the first to use a file, whose own uniforms get their values at that moment.
  val trace = currentTrace ?: return
  if (trace.createdUniforms.none { it.handles.getOrNull(slot) === this }) refuseReadInBody()
}

private fun refuseReadInBody() {
  if (currentTrace == null) return
  throw MirageShaderException(
    MirageDiagnosticCode.UNIFORM_VALUE_IN_BODY,
    "a shader body reads or sets the value of a uniform, which would stay a constant",
    "use the uniform itself, such as 'radius' instead of 'radius.value'",
  )
}

/** A scalar `float` uniform slot; a [Float1] expression inside a traced body. */
@ExperimentalMirage
public class UniformFloat internal constructor(
  override val slot: Int,
  value: Float,
  internal val owner: ShaderUniforms,
) : UniformHandle,
  Float1 {
  /** The value of the next draw. A shader body uses the uniform itself instead. */
  public var value: Float = value
    get() {
      refuseReadInBody()
      return field
    }
    set(v) {
      refuseInBody()
      field = v
    }

  override val e: Expression get() = UniformRef(slot, ShaderType.Float1, owner)

  override fun equals(other: Any?): Boolean = isSameObject(other)

  override fun hashCode(): Int = super.hashCode().also { noteHashed() }

  override fun toString(): String = description()

  public operator fun invoke(v: Float) {
    value = v
  }
}

/** A `float2` uniform slot carrying a coordinate or direction; a [Float2] expression in a body. */
@ExperimentalMirage
public class UniformOffset internal constructor(
  override val slot: Int,
  value: Offset,
  internal val owner: ShaderUniforms,
) : UniformHandle,
  Float2 {
  /** The value of the next draw. A shader body uses the uniform itself instead. */
  public var value: Offset = value
    get() {
      refuseReadInBody()
      return field
    }
    set(v) {
      refuseInBody()
      field = v
    }

  override val e: Expression get() = UniformRef(slot, ShaderType.Float2, owner)

  override fun equals(other: Any?): Boolean = isSameObject(other)

  override fun hashCode(): Int = super.hashCode().also { noteHashed() }

  override fun toString(): String = description()

  public operator fun invoke(v: Offset) {
    value = v
  }

  public operator fun invoke(x: Float, y: Float) {
    value = Offset(x, y)
  }
}

/** A `float2` uniform slot carrying a size; a [Float2] expression in a body. */
@ExperimentalMirage
public class UniformSize internal constructor(
  override val slot: Int,
  value: Size,
  internal val owner: ShaderUniforms,
) : UniformHandle,
  Float2 {
  /** The value of the next draw. A shader body uses the uniform itself instead. */
  public var value: Size = value
    get() {
      refuseReadInBody()
      return field
    }
    set(v) {
      refuseInBody()
      field = v
    }

  override val e: Expression get() = UniformRef(slot, ShaderType.Float2, owner)

  override fun equals(other: Any?): Boolean = isSameObject(other)

  override fun hashCode(): Int = super.hashCode().also { noteHashed() }

  override fun toString(): String = description()

  public operator fun invoke(v: Size) {
    value = v
  }
}

/** An `int` uniform slot. In a body, read it with [com.skydoves.cloudy.edsl.toFloat1]. */
@ExperimentalMirage
public class UniformInt1 internal constructor(
  override val slot: Int,
  value: Int,
  internal val owner: ShaderUniforms,
) : UniformHandle {
  /** The value of the next draw. A shader body uses the uniform itself instead. */
  public var value: Int = value
    get() {
      refuseReadInBody()
      return field
    }
    set(v) {
      refuseInBody()
      field = v
    }

  override fun equals(other: Any?): Boolean = isSameObject(other)

  override fun hashCode(): Int = super.hashCode().also { noteHashed() }

  override fun toString(): String = "an int uniform of a shader"

  public operator fun invoke(v: Int) {
    value = v
  }
}

/** A `float3` uniform slot; a [Float3] expression in a body. The backing array is always length 3. */
@ExperimentalMirage
public class UniformVec3 internal constructor(
  override val slot: Int,
  value: FloatArray,
  internal val owner: ShaderUniforms,
) : UniformHandle,
  Float3 {
  /** The current elements. Every write is length-checked and stored as a copy. */
  public var value: FloatArray = value
    get() {
      refuseReadInBody()
      return field
    }
    set(v) {
      refuseInBody()
      require(v.size == 3) { "UniformVec3 value must have size 3, was ${v.size}" }
      field = v.copyOf()
    }

  override val e: Expression get() = UniformRef(slot, ShaderType.Float3, owner)

  override fun equals(other: Any?): Boolean = isSameObject(other)

  override fun hashCode(): Int = super.hashCode().also { noteHashed() }

  override fun toString(): String = description()

  public operator fun invoke(v: FloatArray) {
    value = v
  }

  public operator fun invoke(x: Float, y: Float, z: Float) {
    value = floatArrayOf(x, y, z)
  }
}

/** A `float4` uniform slot; a [Float4] expression in a body. The backing array is always length 4. */
@ExperimentalMirage
public class UniformVec4 internal constructor(
  override val slot: Int,
  value: FloatArray,
  internal val owner: ShaderUniforms,
) : UniformHandle,
  Float4 {
  /** The current elements. Every write is length-checked and stored as a copy. */
  public var value: FloatArray = value
    get() {
      refuseReadInBody()
      return field
    }
    set(v) {
      refuseInBody()
      require(v.size == 4) { "UniformVec4 value must have size 4, was ${v.size}" }
      field = v.copyOf()
    }

  override val e: Expression get() = UniformRef(slot, ShaderType.Float4, owner)

  override fun equals(other: Any?): Boolean = isSameObject(other)

  override fun hashCode(): Int = super.hashCode().also { noteHashed() }

  override fun toString(): String = description()

  public operator fun invoke(v: FloatArray) {
    value = v
  }

  public operator fun invoke(x: Float, y: Float, z: Float, w: Float) {
    value = floatArrayOf(x, y, z, w)
  }
}

/**
 * A fixed-length `float[N]` uniform slot. Inside a traced body, each element reads as a [Float1] via
 * the constant-index `get` operator (`weights[3]`) declared in the eDSL surface
 * ([com.skydoves.cloudy.edsl] ShaderValues.kt).
 */
@ExperimentalMirage
public class UniformFloatArray internal constructor(
  override val slot: Int,
  value: FloatArray,
  internal val owner: ShaderUniforms,
) : UniformHandle {
  /** The declared `N` in `float[N]` — fixed at declaration; a later write cannot resize it. */
  public val size: Int = value.size

  /** The current elements. Every write is length-checked against [size] and stored as a copy. */
  public var value: FloatArray = value
    get() {
      refuseReadInBody()
      return field
    }
    set(v) {
      refuseInBody()
      require(v.size == size) {
        "UniformFloatArray value must have size $size, was ${v.size}. " +
          "Write $size values. If the input changes, use snapshotUniforms(input, ::YourUniforms) " +
          "when declaring the shader. For a new length, redeclare the shader and modifier."
      }
      field = v.copyOf()
    }

  public operator fun invoke(v: FloatArray) {
    value = v
  }
}

/** A `layout(color) vec4` uniform slot; a [Half4] color expression in a body. */
@ExperimentalMirage
public class UniformColor internal constructor(
  override val slot: Int,
  value: Color,
  internal val owner: ShaderUniforms,
) : UniformHandle,
  Half4 {
  /** The value of the next draw. A shader body uses the uniform itself instead. */
  public var value: Color = value
    get() {
      refuseReadInBody()
      return field
    }
    set(v) {
      refuseInBody()
      field = v
    }

  override val e: Expression get() = UniformRef(slot, ShaderType.Half4, owner)

  override fun equals(other: Any?): Boolean = isSameObject(other)

  override fun hashCode(): Int = super.hashCode().also { noteHashed() }

  override fun toString(): String = description()

  public operator fun invoke(v: Color) {
    value = v
  }
}

/**
 * An image that a shader reads, with its tile mode. It is not the look of a surface that
 * `Modifier.cloudy(sky, texture)` takes, which is a [CloudyTexture].
 */
@ExperimentalMirage
public class UniformTexture internal constructor(
  override val slot: Int,
  value: ImageBitmap?,
  tileMode: TileMode,
  internal val owner: ShaderUniforms,
) : UniformHandle {
  /** The image of the next draw. A shader body samples the uniform itself with `eval`. */
  public var value: ImageBitmap? = value
    get() {
      refuseReadInBody()
      return field
    }
    set(v) {
      refuseInBody()
      field = v
    }

  /** How the image continues outside its bounds. */
  public var tileMode: TileMode = tileMode
    get() {
      refuseReadInBody()
      return field
    }
    set(v) {
      refuseInBody()
      field = v
    }

  /** The tile mode of the declaration, which a uniforms block cannot change. */
  internal var declaredTileMode: TileMode = tileMode

  public operator fun invoke(v: ImageBitmap?) {
    value = v
  }
}
