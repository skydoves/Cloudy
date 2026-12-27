---
title: Migrate to 1.0
summary: Names and lengths that changed from 0.7.x, and the new names in the shader API.
section: Reference
order: 2
---

Lengths are now in `Dp`, so an effect looks the same on every screen density, and `Modifier.liquidGlass` uses the usual graphics terms. `Modifier.sky`, `Modifier.cloudy` and `Modifier.liquidGlass` are no longer `@Composable`, except for the deprecated pixel versions.

## Lengths in Dp

| 0.7.x | 1.0 | Old form |
| --- | --- | --- |
| `cloudy(radius = 20)`, `cloudy(sky, radius = 20)` | `radius = 8.dp` | Deprecated |
| `CloudyDefaults.BACKGROUND_RADIUS` | `CloudyDefaults.BackgroundBlurRadius` | Deprecated |
| `liquidGlass(lensSize = Size(350f, 350f), cornerRadius = 50f)` | `lensSize = DpSize(130.dp, 130.dp)`, `cornerRadius = 20.dp` | Deprecated |
| `LiquidGlassDefaults.LENS_SIZE`, `CORNER_RADIUS` | `LensSize`, `CornerRadius` | Deprecated |

Calls with pixel values still compile, with a deprecation warning. One exception is a call that passes a current argument, such as `rimWidth` or `specular`, together with a pixel `cornerRadius` or `rimWidth` but without `lensSize`. Convert its lengths to `Dp`.

To keep the exact size, convert the pixel value with the density: `with(LocalDensity.current) { 350f.toDp() }`. `lensCenter` is still in pixels, like pointer positions.

A call that passes no length now takes the `Dp` default. The defaults match the old pixel values at a density of about 2.6, so the effect is smaller in pixels on a lower density, such as a desktop at 1x, and larger on a higher one.

## Blur on Android 11 and lower

| 0.7.x | 1.0 | Old form |
| --- | --- | --- |
| `cloudy(sky, cpuBlurEnabled = true)` | `cloudy(sky, fallback = BlurFallback.CpuBlur)` | Deprecated together with the pixel `radius`; without a `radius`, replace it |
| `cloudy(sky, cpuBlurEnabled = false)` | `cloudy(sky, fallback = BlurFallback.ColorOverlay())`, the default | Same as above |
| `CloudyDefaults.CPP_BLUR_ENABLED` | `BlurFallback.ColorOverlay()` | Deprecated |

To choose the color on those devices, pass it: `BlurFallback.ColorOverlay(color)` draws `color` instead of `tint`.

## Liquid glass names

The refraction and specular renames do not change the rendering of a call that also passes its lengths. A call without `lensSize` or `cornerRadius` moves from the pixel defaults of the old names to the `Dp` defaults of the new ones, so its lens changes size. To keep the size, convert 350 and 50 pixels to `Dp` and pass them. The same goes for a call without `edge`: its rim was 4 pixels wide where the shader does not run, and is now `1.5.dp`.

| 0.7.x name | 1.0 name | Old name |
| --- | --- | --- |
| `refraction` argument | `refractionHeight` | Deprecated |
| `curve` argument | `refractionAmount` | Deprecated |
| `glow` argument | `specular` | Deprecated |
| `edge` argument | `rimWidth` | Deprecated: multiply the value by 20 for the width in pixels, then convert it to `Dp` |
| `LiquidGlassGlow` | `LiquidGlassSpecular` | Deprecated |
| `LiquidGlassDefaults.REFRACTION`, `CURVE` | `REFRACTION_HEIGHT`, `REFRACTION_AMOUNT` | Deprecated |
| `LiquidGlassDefaults.EDGE` | `RimWidth` | Deprecated |
| `LiquidGlassDefaults.Glow`, `NoGlow` | `Specular`, `NoSpecular` | Deprecated |
| `LiquidGlassDefaults.GLOW_INTENSITY`, `GLOW_SHARPNESS` | `SPECULAR_INTENSITY`, `SPECULAR_SHARPNESS` | Deprecated |

The older `Modifier.liquidGlassTuned` is deprecated too. Pass `specular` to `Modifier.liquidGlass` instead.

The highlight itself is also drawn in a new way, so it looks different from 0.7.x on purpose. The fixed light keeps its direction.

```kotlin
// 0.7.x
Modifier.liquidGlass(
  lensCenter = center,
  refraction = 0.3f,
  curve = 0.2f,
  glow = LiquidGlassGlow(intensity = 0.5f),
)

// 1.0
Modifier.liquidGlass(
  lensCenter = center,
  refractionHeight = 0.3f,
  refractionAmount = 0.2f,
  specular = LiquidGlassSpecular(intensity = 0.5f),
)
```

`edge` was only an on/off switch on every platform with a shader. `rimWidth` is a real width everywhere:

- The default is about as wide as before on Android 23–32 at a density of about 2.6, and narrower on a lower one. On the other platforms the rim is narrower than before (1.5.dp instead of a fixed 12 pixels), which is a slight difference. Pass 12 pixels converted to `Dp` for the previous look.
- `edge = 0f` also removed the whole highlight. Use `rimWidth = 0.dp` with `specular = LiquidGlassDefaults.NoSpecular` for that.
- On Android 23–32 the stroke opacity is now fixed at 10%. It used to grow with `edge`.

Calls that use the 0.7.x argument names still compile, with a deprecation warning. `edge` is multiplied by 20 for you, and `edge = 0f` still removes the whole highlight. Two kinds of call need a manual change:

- **`edge` passed by position**, when `glow` is not passed: the value is now read as `rimWidth`, in pixels. This is the tenth argument, after `tint`. The deprecation warning is about the change to `Dp`; it does not find these calls for you. Multiply it by 20, and for 0 also pass `specular = LiquidGlassDefaults.NoSpecular`.
- **Old and new names in one call**, such as `refraction` with `specular`: this does not compile. Rename all the arguments of the call.

## Compiled libraries

A library compiled against 0.7.x that calls `liquidGlass` keeps working without a rebuild. One that calls `sky` or `cloudy` must be rebuilt, because these functions are no longer `@Composable`.

`LiquidGlassShaderSource` is deprecated, because it is the source that the library runs and not an API. It keeps its text and its uniform names (`refraction`, `curve`, `specStrength`, `specPower`). To change the glass, copy the source into your own project.

## Shader API names

The experimental Mirage API now uses shader and uniform terminology. Update imports and call sites, then recompile consumers.

| Previous name | Current name |
| --- | --- |
| `MirageOptics`, `MirageShaders` | Removed: see [Moving from MirageShaders](#moving-from-mirageshaders) |
| `RainyWindowOptic`, `RainyWindowParams` | Removed, with no replacement |
| `MirageParams`, preset `*Params` | `ShaderUniforms`, preset `*Uniforms` |
| `paramsFactory`, modifier `params` argument | `uniformsFactory`, `uniforms` |
| `UFloat`, `UOffset`, `USize` | `UniformFloat`, `UniformOffset`, `UniformSize` |
| `UInt1`, `UVec3`, `UVec4` | `UniformInt1`, `UniformVec3`, `UniformVec4` |
| `UFloatArray`, `UColor`, `UTexture` | `UniformFloatArray`, `UniformColor`, `UniformTexture` |
| `UBool` | `Bool` |
| `MirageShader.composite`, `CompositeShader` | `MirageShader.imageFilter`, `ImageFilterShader` |
| `MirageShader.colorize`, `ColorizeShader` | `MirageShader.colorFilter`, `ColorFilterShader` |
| `{ xy -> sampleContent(xy) }` in a body | `{ content, xy -> content.eval(xy) }` |
| `color.rgb = …`, `color.a = …` in a body | `color = color.copy(rgb = …)`, `color = color.copy(a = …)` |
| `LocalFloat1`, `LocalFloat2`, `LocalHalf4` | `ShaderLocal` |
| `Float1Type`, `Half4Type` and the other type tokens | `Float1`, `Half4` and so on |
| `ShaderFunction1` to `ShaderFunction5` | A Kotlin function type, such as `(Float1) -> Half4` |
| `boxRoundedSDF` | `sdRoundedBox` |
| `signSelect(v)` | `select(v.greaterThanEqual(0f), float1(1f), float1(-1f))` |
| `processColor`, `lensNormalDirection`, `foilHash` | Removed: copy the code that you need into a `shaderFunction` |
| `iLight` uniform | `lightDir` |
| `MirageDiagnosticCode.CONTENT_IN_COLORIZE` | `CONTENT_NOT_AVAILABLE` |
| `chromatic*` uniforms | `thinFilm*`, in the [ThinFilm example](https://github.com/skydoves/Cloudy/blob/main/docs/src/wasmJsMain/kotlin/docs/example/ThinFilm.kt) |

If you upgrade from 0.7.x, also apply these renames, which first shipped in `1.0.0-alpha01`:

| 0.7.x name | Current name |
| --- | --- |
| `Optic`, `FilterOptic` | `MirageShader`, `FilterShader` |
| `ColorizeOptic`, `CompositeOptic`, `GenerateOptic` | `ColorFilterShader`, `ImageFilterShader`, `GeneratorShader` |
| `optic` argument of `filter` and `overlay` | `shader` |

These changes in a shader body are not caught by the compiler:

- **A value keeps the color it was read with.** After `val old = pixel`, a later `pixel = …` no longer changes `old`. A shader that relied on the change draws another picture.
- **`If` and `loop` need an effect.** A block that neither writes to a `local` from outside it nor has a `guard` throws a `MirageShaderException`. It usually assigned to an ordinary Kotlin variable, which ignored the condition: declare the variable with `var c by local(…)`.
- **A value stays in its block and function.** A `shaderFunction` that uses `xy` or a `local` of the shader now throws with an explanation. Before, the shader failed to compile on the device. Pass the value as a parameter.

If one assignment reads the result of the one before it, such as `color.rgb = …` and then `color.a = color.rgb.r`, use two `copy` calls. A helper that changed its `Half4` argument now has to return the new color.

A helper that reads the content takes it as an argument:

```kotlin
fun shifted(content: ContentScope, xy: Float2): Half4 = content.eval(xy + float2(4f, 0f))
```

A mistake that the library detects in a shader throws a `MirageShaderException`, which is still an `IllegalArgumentException`. Its `code` tells what is wrong, and its `hint` how to fix it. A mistake in a Kotlin body throws where you create the shader. A source that uses a forbidden token, or `content` where there is none, throws later, when the shader is compiled for drawing. A syntax error in a source is reported by the platform, with its own exception.

These mistakes in a shader body now throw it too: `==` between two shader values, the `value` of a uniform, a number that is NaN or infinite, a `loop` whose `maxIterations` is not from 1 to 99,999, and a `guard` in a shader function that does not return a `Half4`.

In a shader body, `clamp` of a `Half1` now returns a `Half1` instead of a `Float1`. Write `float1(clamp(v, 0f, 1f))` where a `Float1` is needed.

On Android 10 to 14, `content.eval` used to repeat the color of the edge outside the content. It now reads transparent, as on Android 15 and the other platforms. A shader that moves or spreads the content can look different along the edges there. To keep the old picture, limit the coordinates as shown in [Outside the content](../shaders/first-shader.md#outside-the-content).

`UniformInt1` retains the scalar suffix and represents a signed integer. Read it in a body with `toFloat1()`. `Bool` represents a shader expression; the `Uniform` prefix is reserved for uniform handles. `lensCenter` and `lensSize` retain their names.

## Moving from MirageShaders

`MirageShaders` is gone. Only `Duotone` moved to the [Cloudy Shaders](../shaders/materials.md) package, and the core library has no ready-made shaders any more. Shaders of your own that extend `ShaderUniforms` or `MirageLensUniforms` need no new dependency.

| Before | Now |
| --- | --- |
| `MirageShaders.Duotone`, `DuotoneUniforms` | `CloudyShaders.Duotone` and `DuotoneUniforms` in `com.skydoves.cloudy.shaders` |
| `MirageShaders.ThinFilm`, `Chromatic` | Removed: copy the [ThinFilm example](https://github.com/skydoves/Cloudy/blob/main/docs/src/wasmJsMain/kotlin/docs/example/ThinFilm.kt) into your app |
| `MirageShaders.OilSlick`, `SoapBubble`, `MetallicFoil`, `Pearl` | Removed: the same example, with the values below |
| `MirageShaders.Specular` | Removed: use `Modifier.liquidGlass` with a `LiquidGlassSpecular`. The picture is not the same |
| `MirageShaders.Foil` | Removed, with no replacement |

On translucent pixels `Duotone` is now a little darker, because the shadow color is scaled by the alpha. On opaque content, and over a `sky` whose content is opaque, it looks the same.

To replace `Specular` over a backdrop, lay an empty glass panel over it. It needs no `sky`:

```kotlin
val size = DpSize(260.dp, 220.dp)
val center = with(LocalDensity.current) { Offset(size.width.toPx() / 2, size.height.toPx() / 2) }

Box(
  Modifier
    .size(size)
    .liquidGlass(
      lensCenter = center,
      lensSize = size,
      cornerRadius = 24.dp,
      refractionAmount = 0f, // Only the highlight
      specular = LiquidGlassSpecular(intensity = 0.5f),
    ),
)
```

The ThinFilm example has the look of `Chromatic`. These uniforms give the other looks:

| Look | `thinFilmGain` | `thinFilmKRGB` | `thinFilmFloor` | `thinFilmWashout` | `thinFilmModulate` | `thinFilmRimBoost` |
| --- | --- | --- | --- | --- | --- | --- |
| `OilSlick` | 5.5 | 1, 1.30, 1.72 | 0.05 | 0.07 | 0.75 | 0 |
| `SoapBubble` | 1.7 | 1, 1.11, 1.26 | 0.22 | 0.50 | 0.22 | 0 |
| `MetallicFoil` | 3.6 | 1, 1.26, 1.62 | 0.03 | 0.05 | 0.82 | 0.45 |
| `Pearl` | 2.4 | 1, 1.07, 1.18 | 0.46 | 0.58 | 0.20 | 0.45 |

```kotlin
filter(ThinFilm) { // OilSlick
  thinFilmGain(5.5f)
  thinFilmKRGB(1f, 1.30f, 1.72f, 0f)
  thinFilmFloor(0.05f)
  thinFilmWashout(0.07f)
  thinFilmModulate(0.75f)
}
```
