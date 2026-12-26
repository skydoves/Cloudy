# Names by version

Find the version the project had and the version it has now. "Current" is the version after `1.0.0-alpha01`. In a project
that stays on an older version, use that version's column.

## Blur

| 0.7.x and 1.0.0-alpha01 | Current |
|---|---|
| `cloudy(radius = 24)` and `cloudy(sky, radius = 24)`, an `Int` in pixels | a `Dp`: `radius = 10.dp` |
| `CloudyDefaults.BACKGROUND_RADIUS` | `CloudyDefaults.BackgroundBlurRadius` |

- The `Int` overloads are deprecated. To keep the exact old look, pass `with(LocalDensity.current) { 24.toDp() }`. A
  plain `Dp` value is better for new code, because it looks the same on every screen: divide the old number by the density
  it was chosen on, which is 2.5 to 3 on most phones.

## Liquid glass

| 0.7.x and 1.0.0-alpha01 | Current |
|---|---|
| `refraction` | `refractionHeight` |
| `curve` | `refractionAmount` |
| `edge = x` | `rimWidth = x * 20f`, in pixels |
| `edge = 0f` | `rimWidth = 0f` **and** `specular = LiquidGlassDefaults.NoSpecular` |
| `glow`, `LiquidGlassGlow` | `specular`, `LiquidGlassSpecular` |
| `LiquidGlassDefaults.Glow`, `NoGlow` | `Specular`, `NoSpecular` |
| `LiquidGlassDefaults.REFRACTION`, `CURVE`, `EDGE` | `REFRACTION_HEIGHT`, `REFRACTION_AMOUNT`, `RIM_WIDTH` |
| `LiquidGlassDefaults.GLOW_INTENSITY`, `GLOW_SHARPNESS` | `SPECULAR_INTENSITY`, `SPECULAR_SHARPNESS` |

- **`edge` passed by position is a silent change.** It is the tenth argument, after `tint`. The call compiles without a
  warning, and the value is now read as `rimWidth` in pixels. Multiply it by 20, and for 0 also pass `NoSpecular`.
- Old and new argument names in one call do not compile. Rename all of them.
- Where there is a shader (Android 13+, iOS, macOS, desktop, web), the old rim was 12 pixels wide for every `edge` above
  0. `x * 20f` is the library's mapping, and `rimWidth = 12f` keeps the old look there.
- Old names still compile as deprecated calls, so check for warnings and not only for errors.

## Mirage

| 0.7.x | 1.0.0-alpha01 | Current |
|---|---|---|
| `Optic`, `FilterOptic` | `MirageShader`, `FilterShader` | same as alpha01 |
| `ColorizeOptic`, `CompositeOptic`, `GenerateOptic` | `ColorizeShader`, `CompositeShader`, `GeneratorShader` | same as alpha01 |
| `MirageOptics` | `MirageShaders` | same as alpha01 |
| `filter(optic = ...)`, `overlay(optic = ...)` | `shader = ...` | same as alpha01 |
| `mirage(plan = ...)` | `pipeline = ...` | same as alpha01 |
| `MirageParams` | `MirageParams` | `ShaderUniforms` |
| `DuotoneParams`, `SpecularParams`, ... | `DuotoneParams`, ... | `DuotoneUniforms`, `SpecularUniforms`, ... |
| `paramsFactory = ...`, `params = { }` | `paramsFactory`, `params` | `uniformsFactory`, `uniforms` |
| `UFloat`, `UOffset`, `USize`, `UInt1`, `UVec3`, `UVec4`, `UFloatArray`, `UColor`, `UTexture` | same as 0.7.x | `UniformFloat`, `UniformOffset`, `UniformSize`, `UniformInt1`, ... |
| no shader DSL | `com.skydoves.cloudy.edsl`, with `UBool` | `com.skydoves.cloudy.edsl`, with `Bool` |

These names have no deprecated aliases, so the compiler finds all of them.

## Before 0.3

`cloudy(radius, graphicsLayer = ...)` lost its `graphicsLayer` argument. `CloudyState.Success(bitmap)` became
`CloudyState.Success.Applied`, which has no bitmap (Android 12+, iOS), and `CloudyState.Success.Captured(bitmap)`. Later
versions added `CloudyState.Success.Scrim`.

## When you are done

Compile all targets and look for deprecation warnings from Cloudy. Then render the changed composables before and after
the upgrade, as in [check.md](check.md), or tell the user which screens to look at.
