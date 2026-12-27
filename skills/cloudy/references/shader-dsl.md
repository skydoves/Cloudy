# Write a Mirage shader in Kotlin

The body is ordinary Kotlin that runs once, when the shader is built, and records a shader. It becomes AGSL, SkSL and
GLSL ES. Values in it (`Float1`, `Float2`, `Half4`) are expressions, not numbers. This page is for the version after
`1.0.0-alpha01`; for alpha01 see the last section.

```kotlin
@file:OptIn(ExperimentalMirage::class)

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.*
import com.skydoves.cloudy.mirage

class SpotlightUniforms : ShaderUniforms() {
  val center by uniform(Offset.Zero)
  val radius by uniform(120f)
  val shade by uniformColor(Color.Black)
}

val Spotlight = MirageShader.imageFilter("spotlight", ::SpotlightUniforms) { content, xy ->
  val disc by shaderFunction(Float2, Float1, Float1) { p, r -> length(p) / r }

  val d = disc(xy - center, radius)
  var pixel by local(content.eval(xy))
  val original = pixel
  If(d greaterThan 1f) {
    pixel = mix(pixel, shade, 0.8f)
  }
  mix(original, pixel, smoothstep(0.9f, 1.1f, d))
}

fun Modifier.spotlight(center: () -> Offset, radius: () -> Float): Modifier = mirage {
  filter(Spotlight) {
    center(center())
    radius(radius())
  }
}
```

Import `com.skydoves.cloudy.edsl.*`. Operators, swizzles and `greaterThan` are extensions, so single imports are easy to
miss.

## Choose the factory

| Factory | Body | May read the content |
|---|---|---|
| `MirageShader.imageFilter(name, ::Uniforms) { content, xy -> }` | the content, and the pixel position in pixels | anywhere, with `content.eval(position)` |
| `MirageShader.colorFilter(name, ::Uniforms) { src -> }` | the pixel's color, a `Half4` | only `src` |
| `MirageShader.generate(name, ::Uniforms) { xy -> }` | the pixel position; use it with `overlay`, not `filter` | no |

A Kotlin helper that reads the content takes it as an argument:
`fun shifted(content: ContentScope, xy: Float2): Half4 = content.eval(xy + 4f)`.

Uniforms: `uniform(Float | Offset | Size | Int | FloatArray)`, `uniform3(FloatArray)`, `uniform4(FloatArray)`,
`uniformColor(Color)`, `texture(ImageBitmap?)`. In a body, use the uniform itself, without `.value`. An `Int` needs
`.toFloat1()`. `mirageResolution` (size in pixels), `mirageTime` (seconds) and `mirageDensity` are always there.

## Frequent mistakes

| Written | What happens | Write |
|---|---|---|
| `branch(c) { gain } Else { otherGain }`, when every arm is a uniform or a loop index; the same in `When` | compiles, then a `ClassCastException` when the shader is built | name the type: `branch<Float1>(c) { gain } Else { otherGain }`, `When<Float1> { ... }` |
| a plain `var` assigned inside `If` or `loop` | throws, or ignores the condition when the block also changes a `local` | `var x by local(...)` |
| `a == b`, `radius.value` | throws when the shader is built | `a equalTo b`, `radius` |
| Kotlin `if` on a shader value | does not compile | `If`, `select`, `branch` |
| `color.rgb = x` | does not compile | `color = color.copy(rgb = x)` |
| `color.copy(a = color.a * 0.5f)` to fade a pixel | wrong picture: colors are premultiplied by alpha | `color * 0.5f` |
| `xy` or a `local` of the body inside a `shaderFunction` | throws when the shader is built | pass it as a parameter |
| a position outside of the content | reads transparent | to repeat the edge: `content.eval(clamp(p, float2(0.5f), mirageResolution - 0.5f))` |

A mistake that the library detects throws a `MirageShaderException` where the shader is created. Its `hint` tells the fix.

## From AGSL

Functions, operators and swizzles have the same names. These differ:

| AGSL | Kotlin body |
|---|---|
| `float x = 1.0; x = ...;` | `var x by local(float1(1f)); x = ...` (any type). A `val` that never changes needs no `local` |
| `if (c) { ... } else { ... }` | `If(c) { ... } Else { ... }`. `Else` follows directly |
| `if (c) return v;` | `guard(c) { v }`, where `v` is a `Half4` |
| `c ? a : b` | `select(c, a, b)`, or `branch(c) { a } Else { b }` when a value is expensive |
| `if` / `else if` / `else` that gives a value | `When { c1 then { a }; c2 then { b }; otherwise { c } }` |
| `<`, `<=`, `>`, `>=`, `==`, `!=` | `lessThan`, `lessThanEqual`, `greaterThan`, `greaterThanEqual`, `equalTo`, `notEqualTo`, with a shader value on the left |
| `&&`, `\|\|`, `!` | `and`, `or`, `!`. Put each comparison in parentheses |
| `float f(float2 p) { ... }` | `val f by shaderFunction(Float2, Float1) { p -> ... }`: the parameter types, then the result type, up to 5 parameters. The name must not be a shader built-in |
| `for (int i = 0; i < 4; i++)` | `unroll(4) { i -> ... }`, where `i` is a Kotlin `Int` |
| a loop with a computed count | `loop(count, maxIterations = 16) { i -> ... }`, where `i` is a `Float1` that also reads an array: `weights[i]` |
| `uniform shader noise; noise.eval(p)` | `val noise by texture()`, then `noise.eval(p)` |
| `fwidth`, `dFdx`, `#define`, `half2`, matrices | not available |

- `Float` and `Half` vectors do not mix in one operation. Convert: `half3(float3Value)`, `float3(half3Value)`.
- To keep a finished AGSL string instead, pass it to `MirageShader.imageFilter(name, ::Uniforms, agsl = S)` without its
  `uniform` lines: Cloudy declares `content` and every property of the uniforms class.

## Every operation

Nothing else exists. `Float` is a Kotlin number. "Mixes with numbers" means that a scalar may stand where GLSL allows one,
as in `v * 2f`, `clamp(v, 0f, 1f)`, `smoothstep(0f, 1f, v)` and `half4(rgb, 1f)`. The constructors `float2` to `half4` take
one scalar for all components, one scalar for each, or shorter vectors that add up.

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
lessThan, lessThanEqual, greaterThan, greaterThanEqual, equalTo, notEqualTo: (Float1, Float1) -> Bool | (Float1, Half1) -> Bool | (Float1, Float) -> Bool | (Half1, Float1) -> Bool | (Half1, Half1) -> Bool | (Half1, Float) -> Bool
and, or: (Bool, Bool) -> Bool
!: (Bool) -> Bool
float1: (Float) -> Float1 | (Half1) -> Float1
float2: (Float1) -> Float2 | (Float) -> Float2 | (Float1, Float1) -> Float2 | (Float1, Float) -> Float2 | (Float, Float1) -> Float2 | (Float, Float) -> Float2 | (Half1, Half1) -> Float2
float3: (Float1) -> Float3 | (Float1, Float1, Float1) -> Float3 | (Float2, Float1) -> Float3, and mixes with numbers
float4: (Float1) -> Float4 | (Float1, Float1, Float1, Float1) -> Float4 | (Float2, Float2) -> Float4 | (Float2, Float1, Float1) -> Float4, and mixes with numbers
half: (Float) -> Half1 | (Float1) -> Half1
half3: (Half1) -> Half3 | (Half1, Half1, Half1) -> Half3, and mixes with numbers
half4: (Half1) -> Half4 | (Half1, Half1, Half1, Half1) -> Half4 | (Half3, Half1) -> Half4, and mixes with numbers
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
