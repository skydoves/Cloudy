---
title: Migrate from 1.0.0-alpha01
summary: What to change when you move from 1.0.0-alpha01 to a later version.
section: Reference
order: 3
---

## Blur and liquid glass

Outside the shader API, `1.0.0-alpha01` still has the names and pixel lengths of 0.7.x. So you change the same things as someone who comes from 0.7.x:

- [Lengths in Dp](migrate.md#lengths-in-dp)
- [Blur on Android 11 and lower](migrate.md#blur-on-android-11-and-lower)
- [Blur states](migrate.md#blur-states)
- [Liquid glass names](migrate.md#liquid-glass-names)
- [Compiled libraries](migrate.md#compiled-libraries)

The rest of this page is only for code that uses `Modifier.mirage`. The shader API is experimental, so the old names are gone and not deprecated.

## Shader API names

Update the imports too.

| 1.0.0-alpha01 | Now |
| --- | --- |
| `MirageShader.composite`, `CompositeShader` | `MirageShader.imageFilter`, `ImageFilterShader` |
| `MirageShader.colorize`, `ColorizeShader` | `MirageShader.colorFilter`, `ColorFilterShader` |
| `MirageParams`, `MirageLensParams` | `ShaderUniforms`, `MirageLensUniforms` |
| `ChromaticParams`, `FoilParams`, `DuotoneParams` | `ThinFilmUniforms`, `FoilUniforms`, `DuotoneUniforms` |
| `paramsFactory` argument | `uniformsFactory` |
| `params` argument of `filter` and `overlay` | `uniforms` |
| `mirage(sky, clock, enabled, { … })`, with the block inside the parentheses | Write the block after them. `fallback` now comes before it |
| `UFloat`, `UOffset`, `USize` | `UniformFloat`, `UniformOffset`, `UniformSize` |
| `UInt1`, `UVec3`, `UVec4` | `UniformInt1`, `UniformVec3`, `UniformVec4` |
| `UFloatArray`, `UColor`, `UTexture` | `UniformFloatArray`, `UniformColor`, `UniformTexture` |
| `iLight` uniform | `lightDir` |
| `chromatic*` uniforms | `thinFilm*` |
| `MirageShaders.Chromatic` | `MirageShaders.ThinFilm` |
| `MirageShaders.OilSlick`, `SoapBubble`, `MetallicFoil`, `Pearl` | `MirageShaders.ThinFilm`, with the values in [Thin film looks](migrate.md#thin-film-looks) |
| `MirageShaders.Specular`, `SpecularParams` | Removed: use `Modifier.liquidGlass` with a `LiquidGlassSpecular` |
| `RainyWindowOptic`, `RainyWindowParams` | Removed, with no replacement |
| `MirageDiagnosticCode.CONTENT_IN_COLORIZE` | `CONTENT_NOT_AVAILABLE` |

In the source text of a shader, `boxRoundedSDF` is now `sdRoundedBox`.

## Shaders written in Kotlin

These names changed for the body of a shader:

| 1.0.0-alpha01 | Now |
| --- | --- |
| `{ xy -> sampleContent(xy) }` | `{ content, xy -> content.eval(xy) }` |
| `color.rgb = …`, `color.a = …` | `color = color.copy(rgb = …)`, `color = color.copy(a = …)` |
| `UBool` | `Bool` |
| `LocalFloat1`, `LocalFloat2`, `LocalHalf4` | `ShaderLocal` |
| `Float1Type`, `Half4Type` and the other type tokens | `Float1`, `Half4` and so on |
| `ShaderFunction1` to `ShaderFunction5` | A Kotlin function type, such as `(Float1) -> Half4` |
| `boxRoundedSDF` | `sdRoundedBox` |
| `signSelect(v)` | `select(v.greaterThanEqual(0f), float1(1f), float1(-1f))` |
| `processColor`, `lensNormalDirection`, `foilHash` | Removed: copy the code that you need into a `shaderFunction` |

If one assignment reads the result of the one before it, such as `color.rgb = …` and then `color.a = color.rgb.r`, use two `copy` calls. A helper that changed its `Half4` argument now has to return the new color.

A helper that reads the content takes it as an argument:

```kotlin
fun shifted(content: ContentScope, xy: Float2): Half4 = content.eval(xy + float2(4f, 0f))
```

In a shader body, `clamp` of a `Half1` now returns a `Half1` instead of a `Float1`. Write `float1(clamp(v, 0f, 1f))` where you need a `Float1`.

### Changes that the compiler does not find

- **A value keeps the color it was read with.** After `val old = pixel`, a later `pixel = …` no longer changes `old`. A shader that relied on the change draws another picture.
- **`If` and `loop` need an effect.** A block that neither writes to a `local` from outside it nor has a `guard` now throws. It usually assigned to an ordinary Kotlin variable, which ignored the condition: declare the variable with `var c by local(…)`.
- **A value stays in its block and function.** A `shaderFunction` that uses `xy` or a `local` of the shader now throws with an explanation. Before, the shader failed to compile on the device. Pass the value as a parameter.
- **More mistakes throw.** They are listed in [Errors](../shaders/language.md#errors). The exception is now a public `MirageShaderException`, and it is still an `IllegalArgumentException`.

## Edges on Android 10 to 14

A shader that reads outside the content can look different there. See [Edges on Android 10 to 14](migrate.md#edges-on-android-10-to-14).
