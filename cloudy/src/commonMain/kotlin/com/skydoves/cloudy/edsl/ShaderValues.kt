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

package com.skydoves.cloudy.edsl

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.UniformFloatArray
import com.skydoves.cloudy.UniformInt1
import com.skydoves.cloudy.UniformTexture

/**
 * Marks the types that only Cloudy implements. A member can be added to them in any version, which
 * breaks other implementations.
 */
@RequiresOptIn(message = "Only Cloudy implements the shader value types.")
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS)
@ExperimentalMirage
public annotation class InternalMirageValue

/**
 * The typed values a mirage kernel body works with — a `float2` position, a `half4` color, etc. Public
 * (behind `@ExperimentalMirage`, so out of the committed ABI dump) because the body lambda handed to
 * [com.skydoves.cloudy.MirageShader.colorFilter] / `imageFilter` / `generate` operates on them directly.
 *
 * Each is an interface, not a class, for one reason: a [com.skydoves.cloudy.ShaderUniforms] uniform
 * handle (`UniformFloat`, `UniformColor`, ...) implements the matching value interface, so a handle *is* an
 * expression the body can use bare — `mix(shadow.rgb, highlight.rgb, g)` with no `.lift()` step. It is
 * **not** `sealed`: a handle lives in a different package (`com.skydoves.cloudy`), and Kotlin's sealed
 * rule confines implementors to the declaring package. The backing node is carried through [e]; every
 * producer either wraps a node via the companion `invoke` factory ([Float1] etc.) or, for a handle,
 * returns a [UniformRef] from its own `e`.
 *
 * [e] is public because interface members cannot be `internal` in Kotlin — but the only concrete
 * [Expression] a caller can obtain is opaque (all node types are `internal`), so exposing it does not
 * widen the authoring surface, it only lets a handle satisfy the interface.
 *
 * The one member every mirage value type carries — its backing [Expression] node. A shared supertype so
 * a generic consumer ([branch]/[When]/[otherwise], which take an arbitrary value type `T`) can reach the
 * node without a per-type cast. Value-neutral: it adds no authoring surface (the node is opaque), it only
 * unifies the `.e` the eight leaves already declare identically.
 */
@ExperimentalMirage
@SubclassOptInRequired(InternalMirageValue::class)
public interface ShaderValue {
  public val e: Expression
}

/**
 * Wraps [node] in the leaf value type matching [type] — the inverse of reading `.e`, keyed on the node's
 * own [ShaderType]. Lets a generic consumer ([branch]/[When]) hand back a `VarRef(_temp)` as a value of
 * the type the arms produced without knowing which leaf it is; the returned leaf implements the arms'
 * common interface `T`, so the consumer's `as T` cast holds.
 */
internal fun wrapNode(type: ShaderType, node: Expression): ShaderValue = when (type) {
  ShaderType.Float1 -> Float1(node)
  ShaderType.Float2 -> Float2(node)
  ShaderType.Float3 -> Float3(node)
  ShaderType.Float4 -> Float4(node)
  ShaderType.Half1 -> Half1(node)
  ShaderType.Half3 -> Half3(node)
  ShaderType.Half4 -> Half4(node)
  ShaderType.Bool -> Bool(node)
}

@ExperimentalMirage
@SubclassOptInRequired(InternalMirageValue::class)
public interface Float1 : ShaderValue {
  override val e: Expression

  @ExperimentalMirage
  public companion object :
    ShaderValueType<Float1>(ShaderType.Float1, { Float1Node(it) }, { it.e }) {
    internal operator fun invoke(e: Expression): Float1 = Float1Node(e)
  }
}

@ExperimentalMirage
@SubclassOptInRequired(InternalMirageValue::class)
public interface Float2 : ShaderValue {
  override val e: Expression

  @ExperimentalMirage
  public companion object :
    ShaderValueType<Float2>(ShaderType.Float2, { Float2Node(it) }, { it.e }) {
    internal operator fun invoke(e: Expression): Float2 = Float2Node(e)
  }
}

@ExperimentalMirage
@SubclassOptInRequired(InternalMirageValue::class)
public interface Float3 : ShaderValue {
  override val e: Expression

  @ExperimentalMirage
  public companion object :
    ShaderValueType<Float3>(ShaderType.Float3, { Float3Node(it) }, { it.e }) {
    internal operator fun invoke(e: Expression): Float3 = Float3Node(e)
  }
}

@ExperimentalMirage
@SubclassOptInRequired(InternalMirageValue::class)
public interface Float4 : ShaderValue {
  override val e: Expression

  @ExperimentalMirage
  public companion object :
    ShaderValueType<Float4>(ShaderType.Float4, { Float4Node(it) }, { it.e }) {
    internal operator fun invoke(e: Expression): Float4 = Float4Node(e)
  }
}

@ExperimentalMirage
@SubclassOptInRequired(InternalMirageValue::class)
public interface Half1 : ShaderValue {
  override val e: Expression

  @ExperimentalMirage
  public companion object :
    ShaderValueType<Half1>(ShaderType.Half1, { Half1Node(it) }, { it.e }) {
    internal operator fun invoke(e: Expression): Half1 = Half1Node(e)
  }
}

@ExperimentalMirage
@SubclassOptInRequired(InternalMirageValue::class)
public interface Half3 : ShaderValue {
  override val e: Expression

  @ExperimentalMirage
  public companion object :
    ShaderValueType<Half3>(ShaderType.Half3, { Half3Node(it) }, { it.e }) {
    internal operator fun invoke(e: Expression): Half3 = Half3Node(e)
  }
}

@ExperimentalMirage
@SubclassOptInRequired(InternalMirageValue::class)
public interface Half4 : ShaderValue {
  override val e: Expression

  @ExperimentalMirage
  public companion object :
    ShaderValueType<Half4>(ShaderType.Half4, { Half4Node(it) }, { it.e }) {
    internal operator fun invoke(e: Expression): Half4 = Half4Node(e)
  }
}

/** A boolean value — the result of a comparison, consumed only by [guard] / [If]. */
@ExperimentalMirage
@SubclassOptInRequired(InternalMirageValue::class)
public interface Bool : ShaderValue {
  override val e: Expression

  @ExperimentalMirage
  public companion object {
    internal operator fun invoke(e: Expression): Bool = BoolNode(e)
  }
}

// Concrete leaves. `internal`, so a value interface can only ever be a handle or one of these — the
// companion `invoke`s above are the sole way to wrap a traced node.
internal abstract class ShaderNode : ShaderValue {
  final override fun equals(other: Any?): Boolean = isSameObject(other)

  final override fun hashCode(): Int = super.hashCode().also { noteHashed() }

  final override fun toString(): String = description()
}

/**
 * The `equals` of every shader value and int uniform. Two values are equal only when they are the same object,
 * and a shader body that compares others is mistaken: `if (a == b)` would keep one of the two paths for every
 * pixel. Array and texture uniforms have none of this, because a body cannot compare them in the shader and
 * may well ask which of them it got.
 */
internal fun Any.isSameObject(other: Any?): Boolean {
  if (this === other) return true
  if ((other is ShaderValue || other is UniformInt1) && currentTrace?.hasHashedValues == false) {
    throw MirageShaderException(
      MirageDiagnosticCode.KOTLIN_EQUALS_IN_BODY,
      "a shader body compares two shader values with '==' or '!='",
      "use equalTo or notEqualTo with select, If, branch or When" +
        if (other is UniformInt1) ", after toFloat1()" else "",
    )
  }
  return false
}

/**
 * Every `hashCode` calls this. A set or a map asks for the hash first and may then compare two different
 * values, which looks like `==` in the body, so [isSameObject] no longer complains.
 */
internal fun noteHashed() {
  currentTrace?.hasHashedValues = true
}

/** The `toString` of every shader value. The default one asks for the hash, which [noteHashed] must not see. */
internal fun ShaderValue.description(): String = "a ${e.type.name} of a shader"

internal class Float1Node(override val e: Expression) :
  ShaderNode(),
  Float1
internal class Float2Node(override val e: Expression) :
  ShaderNode(),
  Float2
internal class Float3Node(override val e: Expression) :
  ShaderNode(),
  Float3
internal class Float4Node(override val e: Expression) :
  ShaderNode(),
  Float4
internal class Half1Node(override val e: Expression) :
  ShaderNode(),
  Half1
internal class Half3Node(override val e: Expression) :
  ShaderNode(),
  Half3
internal class Half4Node(override val e: Expression) :
  ShaderNode(),
  Half4
internal class BoolNode(override val e: Expression) :
  ShaderNode(),
  Bool

/**
 * This color with another [rgb] or [a], for changing a part of a `local`: `pixel = pixel.copy(rgb = x)`.
 * Colors are premultiplied, and this does not multiply [rgb] by a new [a]. For another opacity, scale the
 * whole color: `pixel * half(0.5f)`.
 */
@ExperimentalMirage
public fun Half4.copy(rgb: Half3 = this.rgb, a: Half1 = this.a): Half4 = half4(rgb, a)

/**
 * `cond ? ifTrue : ifFalse` — Kotlin has no ternary to overload, so this is the DSL spelling of one. The
 * shader may compute both values. For an expensive one, such as a sample, use [If] or [branch].
 */
@ExperimentalMirage
public fun select(condition: Bool, ifTrue: Float1, ifFalse: Float1): Float1 =
  Float1(Select(condition.e, ifTrue.e, ifFalse.e, ShaderType.Float1))

/** See [select] over [Float1]. */
@ExperimentalMirage
public fun select(condition: Bool, ifTrue: Float, ifFalse: Float): Float1 =
  select(condition, float1(ifTrue), float1(ifFalse))

/** See [select] over [Float1]. */
@ExperimentalMirage
public fun select(condition: Bool, ifTrue: Float2, ifFalse: Float2): Float2 =
  Float2(Select(condition.e, ifTrue.e, ifFalse.e, ShaderType.Float2))

/** See [select] over [Float1]. */
@ExperimentalMirage
public fun select(condition: Bool, ifTrue: Float3, ifFalse: Float3): Float3 =
  Float3(Select(condition.e, ifTrue.e, ifFalse.e, ShaderType.Float3))

/** See [select] over [Float1]. */
@ExperimentalMirage
public fun select(condition: Bool, ifTrue: Float4, ifFalse: Float4): Float4 =
  Float4(Select(condition.e, ifTrue.e, ifFalse.e, ShaderType.Float4))

/** See [select] over [Float1]. */
@ExperimentalMirage
public fun select(condition: Bool, ifTrue: Half1, ifFalse: Half1): Half1 =
  Half1(Select(condition.e, ifTrue.e, ifFalse.e, ShaderType.Half1))

/** See [select] over [Float1]. */
@ExperimentalMirage
public fun select(condition: Bool, ifTrue: Half3, ifFalse: Half3): Half3 =
  Half3(Select(condition.e, ifTrue.e, ifFalse.e, ShaderType.Half3))

/** See [select] over [Float1]. */
@ExperimentalMirage
public fun select(condition: Bool, ifTrue: Half4, ifFalse: Half4): Half4 =
  Half4(Select(condition.e, ifTrue.e, ifFalse.e, ShaderType.Half4))

/** See [select] over [Float1]. */
@ExperimentalMirage
public fun select(condition: Bool, ifTrue: Bool, ifFalse: Bool): Bool =
  Bool(Select(condition.e, ifTrue.e, ifFalse.e, ShaderType.Bool))

/**
 * The signed distance from [p] to the edge of a box with rounded corners: negative inside, positive
 * outside. The box is centered at the origin, reaches [halfDim] to each side and has corners of radius
 * [r].
 */
@ExperimentalMirage
public fun sdRoundedBox(p: Float2, halfDim: Float2, r: Float1): Float1 =
  Float1(Call("sdRoundedBox", listOf(p.e, halfDim.e, r.e), ShaderType.Float1))

/** Rec. 709 luma weights — the same constant the hand-written Duotone kernel uses. */
@ExperimentalMirage
public fun luma(c: Half3): Half1 = Half1(Call("mirage_luma", listOf(c.e), ShaderType.Half1))

/**
 * A pseudo-random number in `0..1` for the cell [c], declared as a function of the shader. The input is
 * bounded so that `sin()` stays precise.
 */
internal fun foilHash(c: Float2): Float1 {
  activeTrace().addHelper(
    HelperFunction(
      name = "foilHash",
      params = listOf("c" to ShaderType.Float2),
      returnType = ShaderType.Float1,
      body = emptyList(),
      returnExpr = fract(
        sin(dot(Float2(Argument("c", ShaderType.Float2)), float2(127.1f, 311.7f))) * 43758.5453f,
      ).e,
    ),
  )
  return Float1(Call("foilHash", listOf(c.e), ShaderType.Float1))
}

// --- Host-type literals: bake a Compose Color/Offset/Size into the source as a constructor call, so a
// body can write a design-token color or a geometry constant without hand-expanding its channels. ---

/**
 * A `half4` color literal from packed `0xAARRGGBB` bits, e.g. `color(0xFF1B1B3A)`.
 *
 * Unlike a `layout(color)` uniform, a literal is baked into the source and receives **no** color-space
 * conversion — its channels are emitted as-is (sRGB). For a color that must match a `layout(color)`
 * uniform's working-space value, pass it as a uniform, not a literal.
 */
@ExperimentalMirage
public fun color(argb: Long): Half4 {
  val a = ((argb shr 24) and 0xFF) / 255f
  val r = ((argb shr 16) and 0xFF) / 255f
  val g = ((argb shr 8) and 0xFF) / 255f
  val b = (argb and 0xFF) / 255f
  return Half4(
    Call("half4", listOf(Literal(r), Literal(g), Literal(b), Literal(a)), ShaderType.Half4),
  )
}

/**
 * A `half4` color literal from a Compose [Color] (e.g. an app design token). Its raw sRGB channels are
 * emitted verbatim — see [color] for the color-space note (no `layout(color)` conversion is applied).
 */
@ExperimentalMirage
public fun color(c: Color): Half4 = Half4(
  Call(
    "half4",
    listOf(Literal(c.red), Literal(c.green), Literal(c.blue), Literal(c.alpha)),
    ShaderType.Half4,
  ),
)

/** A `float2` literal from a Compose [Offset] (`float2(o.x, o.y)`). */
@ExperimentalMirage
public fun offset(o: Offset): Float2 =
  Float2(Call("float2", listOf(Literal(o.x), Literal(o.y)), ShaderType.Float2))

/** A `float2` literal from a Compose [Size] (`float2(s.width, s.height)`). */
@ExperimentalMirage
public fun size(s: Size): Float2 =
  Float2(Call("float2", listOf(Literal(s.width), Literal(s.height)), ShaderType.Float2))

/**
 * `mix(half4, color, t)` — convenience so a body can blend toward a literal [Color] without wrapping it
 * in [color] first. The literal's raw sRGB channels are baked in ([color]'s color-space note applies).
 */
@ExperimentalMirage
public fun mix(a: Half4, b: Color, t: Float1): Half4 = mix(a, color(b), t)

/**
 * `<texture>.eval(coord)` — samples an arbitrary `uniform shader` texture child (a mask or a
 * lookup map), the texture counterpart of [ContentScope.eval]. Position-dependent: each
 * tap stays where written (the four bilinear taps of a mask read are never CSE-merged) — see
 * [SampleTexture].
 */
@ExperimentalMirage
public fun UniformTexture.eval(coord: Float2): Half4 =
  Half4(SampleTexture(UniformRef(slot, ShaderType.Half4, owner), coord.e))

/** The value of an `int` uniform, which a body can only use as a float. */
@ExperimentalMirage
public fun UniformInt1.toFloat1(): Float1 =
  // The node is typed float, but only this conversion ever reads it.
  Float1(Call("float", listOf(UniformRef(slot, ShaderType.Float1, owner)), ShaderType.Float1))

/**
 * `<array>[index]` — reads one element of a `float[N]` uniform as a [Float1] (`weights[3]`). The index
 * is a Kotlin `Int`, so it is baked into the source as a constant — the array-access shape AGSL/SkSL's
 * ES2-restricted profile always accepts. Pair with [unroll] to walk all elements (its trace-time `Int`
 * index makes every subscript constant), or with [loop], whose [LoopIndex] works here as well. Any other
 * [Float1] cannot be an index: ES2 makes that dialect-dependent, so a kernel that needs one stays a source
 * string. Bounds are checked against the declared [UniformFloatArray.size] at trace time.
 */
@ExperimentalMirage
public operator fun UniformFloatArray.get(index: Int): Float1 {
  if (index !in 0 until size) {
    throw MirageShaderException(
      MirageDiagnosticCode.INVALID_LOOP_BOUND,
      "index $index is outside an array uniform of $size elements",
      "use an index from 0 to ${size - 1}",
    )
  }
  return Float1(UniformIndexRef(slot, index, owner))
}

/**
 * `<array>[index]` at the index of a [loop]: `loop(count, weights.size) { i -> sum = sum + weights[i] }`. The
 * `maxIterations` of the loop cannot be larger than the [UniformFloatArray.size].
 */
@ExperimentalMirage
public operator fun UniformFloatArray.get(index: LoopIndex): Float1 {
  if (index.maxIterations > size) {
    throw MirageShaderException(
      MirageDiagnosticCode.INVALID_LOOP_BOUND,
      "a loop of up to ${index.maxIterations} iterations reads an array uniform of $size elements",
      "pass $size or less as maxIterations",
    )
  }
  return Float1(UniformLoopIndexRef(slot, index.e, owner))
}
