# Migrate from 0.7.x

> Lengths, names and shader code to change when you move from 0.7.x to 1.0.

Page: https://skydoves.github.io/Cloudy/reference/migrate/

This page is for apps on 0.7.x. If you already use `1.0.0-alpha01`, start with [Migrate from 1.0.0-alpha01](https://skydoves.github.io/Cloudy/reference/migrate-alpha01.md).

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

## Blur states

| 0.7.x | 1.0 | Old form |
| --- | --- | --- |
| `CloudyState.Success.Scrim` | `CloudyState.Success.ColorOverlay` | Deprecated |
| `CloudyState.Nothing` | `CloudyState.Idle` | Deprecated |

The old names are the same objects as the new ones, so `is`, `==` and `when` match them as before. They need Kotlin 2.3 or newer. The text of a state follows its new name: `toString()` returns `Idle` and `ColorOverlay`, so check code that compares or logs it.

`CloudyState` is no longer sealed, because a later version can add states. A `when` that returns a value now needs an `else` branch, and so does one over `CloudyState.Success`. One that returns nothing compiles as before, but the compiler no longer tells you about a state it misses. Kotlin code can no longer implement either type.

`state.bitmap` of `CloudyState.Success.Captured` now stays valid for as long as you keep it. In 0.7.x a backdrop blur recycled it as soon as the next blur was ready, and when it left the screen. A copy made only to avoid that is no longer needed. Do not change or recycle the bitmap.

## Liquid glass names

The refraction and specular renames do not change the rendering of a call that also passes its lengths. A call without `lensSize` or `cornerRadius` moves from the pixel defaults of the old names to the `Dp` defaults of the new ones, so its lens changes size. To keep the size, convert 350 and 50 pixels to `Dp` and pass them. The rim changes too if you do not pass `edge`: it was 4 pixels wide where the shader does not run and 12 pixels elsewhere, and is now `1.5.dp`.

On Android 12L and older, the lens now magnifies its content by 1.03x. Pass `zoom = 1f` for the previous look, also in a call with the old names.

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

```kotlin old
// 0.7.x
Modifier.liquidGlass(
  lensCenter = center,
  refraction = 0.3f,
  curve = 0.2f,
  glow = LiquidGlassGlow(intensity = 0.5f),
)
```

```kotlin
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

When upgrading from 0.7.1 or 1.0.0-alpha01, update and rebuild each library that calls `sky` or `cloudy` (both lost `@Composable`), uses `CloudyState.Nothing` or `CloudyState.Success.Scrim`, or calls `Modifier.mirage`. For Mirage, follow the shader changes for [0.7.x](https://skydoves.github.io/Cloudy/reference/migrate.md#shader-api) or [1.0.0-alpha01](https://skydoves.github.io/Cloudy/reference/migrate-alpha01.md#shader-api-names).

Rebuild the app against the updated libraries. If a dependency comes from another team, request a build for Cloudy 1.0.0. A 0.7.x library that calls only `liquidGlass` retains binary compatibility.

`LiquidGlassShaderSource` is deprecated, because it is the source that the library runs and not an API. Its text can change, but it keeps its uniform names (`refraction`, `curve`, `specStrength`, `specPower`). To change the glass, copy the source into your own project.

## Shader API

This part is only for code that uses `Modifier.mirage`. The shader API is experimental, so the old names are gone and not deprecated. Update the imports too.

| 0.7.x | 1.0 |
| --- | --- |
| `MirageOptics` | Removed: see [Moving from MirageShaders](https://skydoves.github.io/Cloudy/reference/migrate.md#moving-from-mirageshaders) |
| `Optic`, `FilterOptic` | `MirageShader`, `FilterShader` |
| `Optic.composite`, `CompositeOptic` | `MirageShader.imageFilter`, `ImageFilterShader` |
| `Optic.colorize`, `ColorizeOptic` | `MirageShader.colorFilter`, `ColorFilterShader` |
| `Optic.generate`, `GenerateOptic` | `MirageShader.generate`, `GeneratorShader` |
| `Optic.raw` | `MirageShader.raw` |
| `optic` and `params` arguments of `filter` and `overlay` | `shader`, `uniforms` |
| `plan` argument of `Modifier.mirage` | `pipeline` |
| `mirage(sky, clock, enabled, { … })`, with the block inside the parentheses | Write the block after them. `fallback` now comes before it |
| `MirageParams`, `MirageLensParams` | `ShaderUniforms`, `MirageLensUniforms` |
| `paramsFactory` argument | `uniformsFactory` |
| `UFloat`, `UOffset`, `USize` | `UniformFloat`, `UniformOffset`, `UniformSize` |
| `UInt1`, `UVec3`, `UVec4` | `UniformInt1`, `UniformVec3`, `UniformVec4` |
| `UFloatArray`, `UColor`, `UTexture` | `UniformFloatArray`, `UniformColor`, `UniformTexture` |
| `iLight` uniform | `lightDir` |
| `chromatic*` uniforms | `thinFilm*`, in the [ThinFilm example](https://github.com/skydoves/Cloudy/blob/main/docs/src/wasmJsMain/kotlin/docs/example/ThinFilm.kt) |

`lensCenter` and `lensSize` keep their names.

`MirageScope` is now a sealed interface. An app that implements it no longer compiles; call `Modifier.mirage` and use the scope of its block instead.

In the source text of a shader:

- `boxRoundedSDF` is now `sdRoundedBox`.
- Rename `iLight` if your shader reads it from `MirageLensParams`.
- One string is enough when AGSL and SkSL are the same, because `sksl` now defaults to `agsl`.

You can now also write a shader in Kotlin instead of source text. See [Your first shader](https://skydoves.github.io/Cloudy/shaders/first-shader.md).

A forbidden word in source text, or `content` where there is none, still throws an `IllegalArgumentException` when the shader is compiled for drawing. It is now a public `MirageShaderException`, with a `code` and a `hint`, see [Errors](https://skydoves.github.io/Cloudy/shaders/language.md#errors). An array uniform now needs at least one element.

### Edges on Android 10 to 14

On Android 10 to 14, `content.eval` used to repeat the color of the edge outside the content. It now reads transparent, as on Android 15 and the other platforms. A shader that moves or spreads the content can look different along the edges there. To keep the old picture, limit the coordinates as shown for [source text](https://skydoves.github.io/Cloudy/shaders/language.md#source-text) or for [a Kotlin body](https://skydoves.github.io/Cloudy/shaders/first-shader.md#outside-the-content).

## Moving from MirageShaders

`MirageShaders`, which was `MirageOptics` in 0.7.x, is gone. Only `Duotone` moved to the [Cloudy Textures](https://skydoves.github.io/Cloudy/effects/texture-gallery.md) package, and the core library has no ready-made shaders any more. Shaders of your own that extend `ShaderUniforms` or `MirageLensUniforms` need no new dependency.

| Before | Now |
| --- | --- |
| `Duotone`, `DuotoneParams` | `CloudyTextures.Duotone` and `DuotoneUniforms` in `com.skydoves.cloudy.shaders` |
| `Chromatic`, `ChromaticParams` | Removed: copy the [ThinFilm example](https://github.com/skydoves/Cloudy/blob/main/docs/src/wasmJsMain/kotlin/docs/example/ThinFilm.kt) into your app |
| `OilSlick`, `SoapBubble`, `MetallicFoil`, `Pearl` | Removed: the same example, with the values below |
| `Specular`, `SpecularParams` | Removed: use `Modifier.liquidGlass` with a `LiquidGlassSpecular`. The picture is not the same |
| `Foil`, `FoilParams` | Removed, with no replacement |

On translucent pixels `Duotone` is now a little darker, because the shadow color is scaled by the alpha. Android 6 to 9 always did that. On opaque content, and over a `sky` whose content is opaque, it looks the same. On Android 6 to 9, a `shadow` or `highlight` that is not in sRGB now has the same color as everywhere else.

To replace `Specular` over a backdrop, lay an empty glass panel over it. It needs no `sky`. On Android 12L and older a glass has no such highlight, only a fixed translucent rim:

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

The ThinFilm example has the look of `Chromatic`. For the other looks, set these uniforms in the block of `filter(ThinFilm)`. `thinFilmKRGB` takes a fourth value, which is not used: `thinFilmKRGB(1f, 1.30f, 1.72f, 0f)`.

| Look | `thinFilmGain` | `thinFilmKRGB` | `thinFilmFloor` | `thinFilmWashout` | `thinFilmModulate` | `thinFilmRimBoost` |
| --- | --- | --- | --- | --- | --- | --- |
| `OilSlick` | 5.5 | 1, 1.30, 1.72 | 0.05 | 0.07 | 0.75 | 0 |
| `SoapBubble` | 1.7 | 1, 1.11, 1.26 | 0.22 | 0.50 | 0.22 | 0 |
| `MetallicFoil` | 3.6 | 1, 1.26, 1.62 | 0.03 | 0.05 | 0.82 | 0.45 |
| `Pearl` | 2.4 | 1, 1.07, 1.18 | 0.46 | 0.58 | 0.20 | 0.45 |
