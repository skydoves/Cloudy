# Write a Mirage shader in Kotlin

The body is ordinary Kotlin that runs once, when the shader is built, and records a shader. It becomes AGSL, SkSL and
GLSL ES. Values in it (`Float1`, `Float2`, `Half4`) are expressions, not numbers.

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

val Spotlight = MirageShader.composite("spotlight", ::SpotlightUniforms) { xy ->
  val disc by shaderFunction(Float2Type, Float1Type, Float1Type) { p, r -> length(p) / r }

  val d = disc(xy - center, radius)
  var pixel by local(sampleContent(xy))
  val original by local(pixel)
  If(d greaterThan 1f) {
    pixel = mix(pixel, shade, float1(0.8f))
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

Import `com.skydoves.cloudy.edsl.*`. Operators, swizzles and `greaterThan` are extensions, so listing single imports is
where most compile errors come from.

## Choose the factory

| Factory | Body | May read the content |
|---|---|---|
| `MirageShader.composite(name, ::Uniforms) { xy -> }` | the pixel position, a `Float2` in pixels | anywhere, with `sampleContent(position)` |
| `MirageShader.colorize(name, ::Uniforms) { src -> }` | the pixel's color, a `Half4` | only `src` |
| `MirageShader.generate(name, ::Uniforms) { xy -> }` | the pixel position; use it with `overlay`, not `filter` | no |

`sampleContent` in `colorize` or `generate` compiles, and throws when the shader is built.

Uniforms: `uniform(Float | Offset | Size | Int | FloatArray)`, `uniform3(FloatArray)`, `uniform4(FloatArray)`,
`uniformColor(Color)`, `texture(ImageBitmap?)`. An `Int` and a `uniform3` cannot be used in a Kotlin body: declare a
`Float`, or a `uniform4` and read `.xyz`. `mirageResolution` (size in pixels) and `mirageTime` (seconds) are always there.

## Mistakes that compile

| Written | What happens | Write |
|---|---|---|
| `radius.value` in the body | the default is baked in, and later changes are ignored | `radius` |
| `val before = pixel`, when `pixel` is a `local` | `before` changes together with `pixel` | `val before by local(pixel)` |
| a plain `var` assigned inside `If` | the assignment also applies when the condition is false | `var x by local(...)` |
| Kotlin `if (a == b)` | compares two Kotlin objects while the shader is built | `If`, `select`, `branch` |
| `colorize` with `sampleContent` | throws when the shader is built | `composite` |

## From AGSL

| AGSL | Kotlin body |
|---|---|
| `content.eval(p)` | `sampleContent(p)` |
| `float x = 1.0; x = ...;` | `var x by local(float1(1f)); x = ...` (also for `Float2` and `Half4`, not for `Half3`) |
| `if (c) { ... }` | `If(c) { ... }` |
| `if (c) return v;` | `guard(c) { v }` |
| `c ? a : b` | `select(c, a, b)` for `Float1`; `branch(c) { a } Else { b }` for the other types |
| `if` / `else if` / `else` that gives a value | `When { c1 then { a }; c2 then { b }; otherwise { c } }` |
| `a < b` | `b greaterThan a`. There is no `lessThan`. If `a` is a Kotlin number, `float1(a)` |
| `half4(c.r, d.g, e.b, 1.0)` | there is no `.g`, `.b` or four-channel constructor: `half4(c.rgb * half3(1f, 0f, 0f) + d.rgb * half3(0f, 1f, 0f) + e.rgb * half3(0f, 0f, 1f), half(1f))` |
| `float f(float2 p) { ... }` | `val f by shaderFunction(Float2Type, Float1Type) { p -> ... }`: the parameter types, then the result type, up to 5 parameters. The name must not be a shader built-in |
| `for (int i = 0; i < 4; i++)` | `unroll(4) { i -> ... }`, where `i` is a Kotlin `Int` |
| a loop with a computed count | `loop(count, maxIterations = 16) { i -> ... }`, where `i` is a `Float1` |
| `uniform shader noise; noise.eval(p)` | `val noise by texture()`, then `noise.eval(p)` |
| `fwidth`, `dFdx`, `#define` | not available |

- An operation that is missing for a type needs a detour. Use `x` and `y`, or `float1(...)` to lift a number.
- Content colors are premultiplied by alpha, as in AGSL.
- A read outside of the content is transparent on some platforms and repeats the edge on others. `clamp` the position
  when the shader samples at an offset and the edge matters.
- To keep a finished AGSL string instead, pass it to `MirageShader.composite(name, ::Uniforms, agsl = S, sksl = S)`
  without its `uniform` lines: Cloudy declares `content` and every property of the uniforms class.

## Every operation

Nothing else exists. `Float` is a Kotlin number. An operator returns the larger of its two types.

<!-- Generated from the library source. Run ./gradlew :skills-check:desktopTest -PupdateSkills to update. -->
```text
greaterThan: Float1 greaterThan Float1, Float1 greaterThan Float
lessThanEqual: Half1 lessThanEqual Float
and: Bool and Bool
+: Float1 + Float1, Float1 + Float, Float + Float1, Float2 + Float2, Float2 + Float1, Float2 + Float, Float3 + Float3, Half3 + Half3, Half4 + Half4, Float3 + Float, Float3 + Float1
-: Float1 - Float1, Float1 - Float, Float - Float1, Float2 - Float2, Float3 - Float1, Float3 - Float, Half3 - Half3, Float2 - Float
*: Float1 * Float1, Float1 * Float, Float * Float1, Float2 * Float1, Float2 * Float, Float2 * Float2, Float3 * Float1, Float3 * Float, Float1 * Float3, Float3 * Float3, Half3 * Half3, Half3 * Half1, Half1 * Half3, Half3 * Float1, Float * Float2, Half4 * Half1, Half1 * Half1
/: Float1 / Float1, Float1 / Float, Float / Float1, Float2 / Float1, Float2 / Float2, Float3 / Float1
-: -Float1, -Float2
greaterThanEqual: Float1 greaterThanEqual Float
[]: UniformFloatArray [] Int
Float2: .x: Float1, .y: Float1, .yx: Float2
Float3: .x: Float1, .y: Float1, .z: Float1, .xy: Float2, .yzx: Float3
Float4: .xyz: Float3
Half4: .rgb: Half3, .a: Half1, .r: Half1
mirageTime: Float1, mirageResolution: Float2
half3(Float) | half3(Float3) | half3(Float, Float, Float): Half3
float1(Float): Float1
float2(Float1, Float1) | float2(Float, Float): Float2
float3(Float, Float, Float) | float3(Float1) | float3(Float2, Float1) | float3(Float2, Float) | float3(Float1, Float1, Float1): Float3
float4(Float, Float, Float, Float): Float4
half(Float1) | half(Float): Half1
half4(Half3, Half1) | half4(Float): Half4
mix(Half4, Half4, Float1) | mix(Half4, Color, Float1) | mix(Half4, Half4, Half1): Half4; mix(Float1, Float1, Float1) | mix(Float1, Float1, Float) | mix(Float, Float1, Float1) | mix(Float, Float, Float1): Float1; mix(Float3, Float3, Float1) | mix(Float3, Float3, Float): Float3; mix(Half3, Half3, Half1) | mix(Half3, Half3, Float1): Half3; mix(Half1, Half1, Half1): Half1
select(Bool, Float1, Float1): Float1
signSelect(Float1): Float1
min(Float1, Float1) | min(Float1, Float): Float1
max(Float1, Float1) | max(Float1, Float): Float1; max(Half1, Half1) | max(Half1, Float): Half1; max(Float2, Float2): Float2
exp(Float1): Float1
abs(Float1): Float1; abs(Float2): Float2; abs(Float3): Float3
clamp(Float1, Float1, Float1) | clamp(Float1, Float, Float) | clamp(Half1, Float, Float): Float1; clamp(Float3, Float1, Float1) | clamp(Float3, Float, Float): Float3; clamp(Float2, Float2, Float2) | clamp(Float2, Float, Float): Float2
smoothstep(Float1, Float1, Float1) | smoothstep(Float, Float, Float1) | smoothstep(Float, Float1, Float1) | smoothstep(Float1, Float, Float1): Float1
step(Float1, Float1) | step(Float, Float1): Float1
length(Float2): Float1
normalize(Float2): Float2; normalize(Float3): Float3
dot(Float2, Float2) | dot(Float3, Float3): Float1
pow(Float1, Float1) | pow(Float1, Float): Float1
sqrt(Float1): Float1
processColor(Half3, Float1, Float1, Float4) | processColor(Half3, Float, Float, Float4): Half3
fract(Float1): Float1; fract(Float2): Float2; fract(Float3): Float3
floor(Float2): Float2
sin(Float1): Float1
cos(Float3): Float3
boxRoundedSDF(Float2, Float2, Float1): Float1
lensNormalDirection(Float2, Float2, Float1): Float2
luma(Half3): Half1
foilHash(Float2): Float1
color(Long) | color(Color): Half4
offset(Offset): Float2
size(Size): Float2
UniformTexture.eval(Float2): Half4
mod(Float1, Float): Float1
local(Half4); local(Float2); local(Float1)
sampleContent(Float2): Half4
```
