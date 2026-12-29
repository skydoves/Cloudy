# Write a Mirage shader in Kotlin

The body is ordinary Kotlin that records a shader, which becomes AGSL, SkSL and GLSL ES. Values in it (`Float1`, `Float2`,
`Half4`) are expressions, not numbers. This page is for the version after `1.0.0-alpha01`; for alpha01 see the last section.

Write the shader where it is used:

```kotlin
@file:OptIn(ExperimentalMirage::class)

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageFilter
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.shaderFunction
import com.skydoves.cloudy.mirage

fun Modifier.spotlight(center: () -> Offset, radius: () -> Dp): Modifier = mirage {
  imageFilter {
    val disc by shaderFunction(Float2, Float1, Float1) { p, r -> length(p) / r }

    val d = disc(xy - uniform(center), uniform(radius)) // a Dp arrives in pixels
    var pixel by local(content(xy))
    val original = pixel
    If(d greaterThan 1f) {
      pixel = mix(pixel, color(Color.Black), 0.8f)
    }
    mix(original, pixel, smoothstep(0.9f, 1.1f, d))
  }
}

/** The same kind of shader as a value, for `filter(dim(...))` and for `cloudy(sky, texture = dim(...))`. */
fun dim(amount: () -> Float): MirageFilter = MirageShader.colorFilter {
  src.copy(rgb = src.rgb * (1f - uniform(amount)))
}
```

| In `mirage { }` | As a value | The body reads |
|---|---|---|
| `imageFilter { }` | `MirageShader.imageFilter { }` | `xy`, the position in pixels, and `content(position)` anywhere |
| `colorFilter { }` | `MirageShader.colorFilter { }` | `src`, the color of the pixel. Not the content |
| `overlay(blendMode) { }` | none | `xy`. It draws over the content and cannot read it |

Each body also has `resolution` (size in pixels), `mirageTime` (seconds) and `mirageDensity`, and returns a `Half4`. The
functions and operators need no import. Only `shaderFunction`, `unroll`, the type names such as `Float2`, and helpers outside of
a body do, from `com.skydoves.cloudy.edsl`. A helper can also extend the scope, which is in `com.skydoves.cloudy`:
`fun ImageFilterScope.shifted(p: Float2): Half4 = content(p + 4f)`.

Values of the app come in through these, which take a lambda that runs on every draw:

- `uniform(value)` or `uniform { state.value }`: a `Float`, `Int` or `Dp` becomes a `Float1`, an `Offset` or `Size` a `Float2`,
  and a `Color` a `Half4` that is not multiplied by its alpha. Without a lambda, as in `uniform(0.5f)`, it is the value of this
  composition.
- `uniformArray(size) { floats }`, then `weights[i]`.
- `texture { imageBitmap }`, then `noise(position)` in the pixels of the image.

To make a color filter draw on Android 12L and earlier too, also pass a matrix with the same result:
`colorFilter(colorMatrix = { ColorMatrix() }) { ... }`.

## With a class for the values

Prefer this form for a public shader with many values, and use it for a shader that is source text or that needs a
`contentBlur`, which only this form has. `contentBlur` blurs the content before the body reads it, so that a few points can
stand for a large area:

```kotlin
@file:OptIn(ExperimentalMirage::class)

import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.*

class CellUniforms : ShaderUniforms() {
  val cell by uniform(24f) // in dp
}

val Cells = MirageShader.imageFilter(
  name = "cells",
  uniformsFactory = ::CellUniforms,
  contentBlur = { (cell.value / 2).dp },
) { content, xy ->
  val size = cell * mirageDensity
  val middle = (floor(xy / size) + 0.5f) * size
  content.eval(clamp(middle, float2(0.5f), mirageResolution - 0.5f))
}
```

Use it with `mirage { filter(Cells) { cell(32f) } }` or `cloudy(sky, texture = Cells { cell(32f) })`. The differences:

- `MirageShader.imageFilter(name, ::Uniforms) { content, xy -> }`, `colorFilter(name, ::Uniforms) { src -> }`, and
  `generate(name, ::Uniforms) { xy -> }` for `overlay(...)`.
- Uniforms: `uniform(Float | Offset | Size | Int | FloatArray)`, `uniform3(FloatArray)`, `uniform4(FloatArray)`,
  `uniformColor(Color)`, `texture(ImageBitmap?)`. In the body, use the uniform itself, without `.value`. An `Int` needs
  `.toFloat1()`.
- The size is `mirageResolution`, and an image is read with `noise.eval(position)`.
- Import `com.skydoves.cloudy.edsl.*`. Operators and swizzles are extensions, so single imports are easy to miss.

## Frequent mistakes

| Written | What happens | Write |
|---|---|---|
| `content(xy) * strength()` or `* state.value` in a body written in place | keeps the value of the last composition | `uniform(strength)`, `uniform { state.value }` |
| `remember { ... }` around a modifier or filter that reads parameters | keeps the first parameters. Making it again costs little | no `remember` |
| `mirage { dim { 0.5f } }` | compiles, draws nothing | `mirage { filter(dim { 0.5f }) }` |
| `branch(c) { gain } Else { otherGain }` when every arm is a uniform of a class or a loop index; the same in `When` | compiles, then a `ClassCastException` when the shader is built | name the type: `branch<Float1>(c) { gain } Else { otherGain }`, `When<Float1> { ... }` |
| a plain `var` assigned inside `If` or `loop` | throws, or ignores the condition when the block also changes a `local` | `var x by local(...)` |
| `a == b`, `radius.value` | throws | `a equalTo b`, `radius` |
| Kotlin `if` on a shader value | does not compile | `If`, `select`, `branch` |
| `color.rgb = x` | does not compile | `color = color.copy(rgb = x)` |
| `color.copy(a = color.a * 0.5f)` to fade a pixel | wrong picture: colors are premultiplied by alpha | `color * 0.5f` |
| `xy` or a `local` of the body inside a `shaderFunction` | throws | pass it as a parameter |
| a uniform of another `ShaderUniforms` object, or a value of another body | throws | declare it in this shader |
| a uniform or `shaderFunction` named like a function of the language, twice, or with letters other than A to Z | throws | another name |
| `x / 0f`, a number that is NaN or infinite, in the class form | throws | a divisor that cannot be 0: `max(size, 1f)` |
| a position outside of the content | reads transparent | to repeat the edge: `content(clamp(p, float2(0.5f), resolution - 0.5f))` |

A mistake that the library detects in a Kotlin body throws a `MirageShaderException` where the shader is created. For a body
written in place that is while the modifier is made, so usually in composition. Its `hint` tells the fix. Mistakes in source
text show only when the shader is compiled for drawing. A token that the library forbids, or `content` where there is none,
throws a `MirageShaderException` on every version. A syntax error throws the platform's own exception, and Android 12L and
earlier skip that shader instead.

## From AGSL

Functions, operators and swizzles have the same names. These differ:

| AGSL | Kotlin body |
|---|---|
| `content.eval(p)`, `uniform float x` | `content(p)`, `uniform(x)` |
| `float x = 1.0; x = ...;` | `var x by local(float1(1f)); x = ...` (any type). A `val` that never changes needs no `local` |
| `if (c) { ... } else { ... }` | `If(c) { ... } Else { ... }`. `Else` follows directly |
| `if (c) return v;` | `guard(c) { v }`, where `v` is a `Half4` |
| `c ? a : b` | `select(c, a, b)`, or `branch(c) { a } Else { b }` when a value is expensive |
| `if` / `else if` / `else` that gives a value | `When { c1 then { a }; c2 then { b }; otherwise { c } }` |
| `<`, `<=`, `>`, `>=`, `==`, `!=` | `lessThan`, `lessThanEqual`, `greaterThan`, `greaterThanEqual`, `equalTo`, `notEqualTo`: `a lessThan b` or `lessThan(a, b)`. A number may come first only in the second form |
| `&&`, `\|\|`, `!` | `and`, `or`, `!`. Put each comparison in parentheses |
| `float f(float2 p) { ... }` | `val f by shaderFunction(Float2, Float1) { p -> ... }`: the parameter types, then the result type, up to 5 parameters. The name must not be a shader built-in |
| `for (int i = 0; i < 4; i++)` | a Kotlin `for (i in 0 until 4)`, or `unroll(4) { i -> ... }` |
| a loop with a computed count | `loop(count, maxIterations = 16) { i -> ... }`, where `i` is a `Float1` that also reads an array: `weights[i]`. `maxIterations` cannot be larger than the array |
| `uniform shader noise; noise.eval(p)` | `val noise = texture { image }`, then `noise(p)` |
| `fwidth`, `dFdx`, `#define`, `half2`, matrices | not available |

- `Float` and `Half` vectors do not mix in one operation. Convert: `half3(float3Value)`, `float3(half3Value)`.
- To keep a finished AGSL string instead, pass it to `MirageShader.imageFilter(name, ::Uniforms, agsl = S)` without its
  `uniform` lines: Cloudy declares `content` and every property of the uniforms class.

## Every operation

Nothing else exists. `Float` is a Kotlin number. "Mixes with numbers" means that a scalar may stand where GLSL allows one,
as in `v * 2f`, `clamp(v, 0f, 1f)`, `smoothstep(0f, 1f, v)` and `half4(rgb, 1f)`. The constructors `float2` to `half4` take
one scalar for all components, one scalar for each, or shorter vectors that add up.

In a body written in place, `color(Long)`, `offset`, `size` and `mix` with a Compose `Color` need an import from
`com.skydoves.cloudy.edsl`, and `mirageResolution` is `resolution`.

<!-- Generated from the library source. Run ./gradlew :skills-check:desktopTest -PupdateSkills to update. -->
```text
copy: (Half4, Half3, Half1) -> Half4
select: (Bool, T, T) -> T for Float1, Float2, Float3, Float4, Half1, Half3, Half4 | (Bool, Float, Float) -> Float1 | (Bool, Bool, Bool) -> Bool
sdRoundedBox: (Float2, Float2, Float1) -> Float1
luma: (Half3) -> Half1
color: (Long) -> Half4 | (Color) -> Half4
offset: (Offset) -> Float2
size: (Size) -> Float2
mix: (Half4, Color, Float1) -> Half4 | (T, T, T) -> T for Float1, Float2, Float3, Float4, Half1, Half3, Half4, and mixes with numbers
eval: (UniformTexture, Float2) -> Half4
toFloat1: (UniformInt1) -> Float1
[]: (UniformFloatArray, Int) -> Float1 | (UniformFloatArray, LoopIndex) -> Float1
+, -, *, /: (T, T) -> T for Float1, Float2, Float3, Float4, Half1, Half3, Half4, and mixes with numbers
unary -, abs, sign, floor, ceil, fract, sqrt, inversesqrt, exp, exp2, log, log2, radians, degrees, sin, cos, tan, asin, acos: (T) -> T for Float1, Float2, Float3, Float4, Half1, Half3, Half4
lessThan, lessThanEqual, greaterThan, greaterThanEqual, equalTo, notEqualTo: (Float1, Float1) -> Bool | (Float1, Half1) -> Bool | (Float1, Float) -> Bool | (Half1, Float1) -> Bool | (Half1, Half1) -> Bool | (Half1, Float) -> Bool | (Float, Float1) -> Bool | (Float, Half1) -> Bool
and, or: (Bool, Bool) -> Bool
!: (Bool) -> Bool
float1: (Float) -> Float1 | (Half1) -> Float1
float2: (Float1) -> Float2 | (Float) -> Float2 | (Float1, Float1) -> Float2 | (Float1, Float) -> Float2 | (Float, Float1) -> Float2 | (Float, Float) -> Float2 | (Half1, Half1) -> Float2
float3: (Float1) -> Float3 | (Float1, Float1, Float1) -> Float3 | (Half3) -> Float3 | (Float2, Float1) -> Float3, and mixes with numbers
float4: (Float1) -> Float4 | (Float1, Float1, Float1, Float1) -> Float4 | (Half4) -> Float4 | (Float2, Float2) -> Float4 | (Float2, Float1, Float1) -> Float4, and mixes with numbers
half: (Float) -> Half1 | (Float1) -> Half1
half3: (Half1) -> Half3 | (Half1, Half1, Half1) -> Half3 | (Float3) -> Half3, and mixes with numbers
half4: (Half1) -> Half4 | (Half1, Half1, Half1, Half1) -> Half4 | (Float4) -> Half4 | (Half3, Half1) -> Half4, and mixes with numbers
atan: (T) -> T for Float1, Float2, Float3, Float4, Half1, Half3, Half4 | (T, T) -> T for Float1, Float2, Float3, Float4, Half1, Half3, Half4, and mixes with numbers
min, max, mod, pow: (T, T) -> T for Float1, Float2, Float3, Float4, Half1, Half3, Half4, and mixes with numbers
step: (T, T) -> T for Float1, Float2, Float3, Float4, Half1, Half3, Half4, and mixes with numbers
clamp: (T, T, T) -> T for Float1, Float2, Float3, Float4, Half1, Half3, Half4, and mixes with numbers
smoothstep: (T, T, T) -> T for Float1, Float2, Float3, Float4, Half1, Half3, Half4, and mixes with numbers
length: (Float2) -> Float1 | (Float3) -> Float1 | (Float4) -> Float1 | (Half3) -> Half1 | (Half4) -> Half1
distance, dot: (Float2, Float2) -> Float1 | (Float3, Float3) -> Float1 | (Float4, Float4) -> Float1 | (Half3, Half3) -> Half1 | (Half4, Half4) -> Half1
normalize: (T) -> T for Float2, Float3, Float4, Half3, Half4
reflect: (T, T) -> T for Float2, Float3, Float4, Half3, Half4
refract: (T, T, Float1) -> T for Float2, Float3, Float4, Half3, Half4 | (T, T, Float) -> T for Float2, Float3, Float4, Half3, Half4 | (T, T, Half1) -> T for Half3, Half4
cross: (T, T) -> T for Float3, Half3
Float2: .x .y .yx
Float3: .x .y .z .xy .xz .yx .yz .zx .zy .xzy .yxz .yzx .zxy .zyx
Float4: .x .y .z .w .xy .xz .xw .yx .yz .yw .zx .zy .zw .wx .wy .wz .xyz .yzw
Half3: .r .g .b .rbg .grb .gbr .brg .bgr
Half4: .r .g .b .a .rgb
mirageTime: Float1, mirageResolution: Float2, mirageDensity: Float1
```

## On 1.0.0-alpha01

The DSL of alpha01 is smaller and has other names: `MirageShader.composite(name, ::Params) { xy -> }` with
`sampleContent(xy)`, `colorize`, and `Float1Type` in `shaderFunction`. Many operations exist for some types only. Read
the sources of the installed version, or pass the shader as an AGSL string: `composite(name, ::Params, agsl = S, sksl = S)`.
