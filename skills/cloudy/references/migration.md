# Names by version

## Choose a route before editing

Start with [existing reports and configuration](version.md). For each affected target verify the artifact origin
and API. These version columns refer to public releases, except Current. A local build may reuse the same
coordinate. If evidence is missing or conflicting, report the affected targets and stop before choosing a column.
Keep the installed version unless an upgrade was requested. If either end of a requested upgrade is unknown,
ask which build to use and leave dependencies and code alone. A request for the latest release means a
published artifact, never an unreleased checkout.

Here **Current** means the post-alpha01 API shown in this skill. Check the
[core versions](https://repo.maven.apache.org/maven2/com/github/skydoves/cloudy/maven-metadata.xml)
and, for textures, the matching shaders artifact. While alpha01 is the newest publication, treat Current as
a preview. Use it only with an explicitly selected source build. Do not put `VERSION` or a guessed alpha
number into Gradle. For a later release, confirm the signatures in that release first.

| Requested change | What to inspect |
|---|---|
| Stay on 0.7.x or alpha01 | Use the installed column. Keep integer blur radii, pixel lens sizes and bundled shaders in core. |
| 0.7.x to alpha01 | Compare only the first two Mirage columns. For example, `MirageOptics.Duotone` becomes `MirageShaders.Duotone`. Keep pixel lengths. |
| 0.7.x to Current | Compare the first and last columns directly. Skip the alpha01 DSL conversion. |
| alpha01 to Current | Use the shared blur and glass tables and the middle-to-last Mirage changes. Check Kotlin shader bodies only if present. |
| Already on the target | Check for leftover old calls and defaults. If none need edits, report the checks and stop. |

Change only affected modules and calls. Update the version at its owner once. Check other users of a shared
catalog key before editing it. Add the matching shaders dependency only where a moved preset needs it.
Leave custom shaders in core. Never convert a length already in dp a second time.

### Preserve the blur across densities

Before (0.7.x or alpha01), inside a composable with a recorded Sky:

```text
Modifier.cloudy(sky = sky, radius = 24, cpuBlurEnabled = true)
```

After (Current), preserve the 24 physical pixels and the CPU fallback:

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.skydoves.cloudy.BlurFallback
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.cloudy

@Composable
fun migratedBar(sky: Sky): Modifier {
  val radius = with(LocalDensity.current) { 24.toDp() }
  return Modifier.cloudy(sky = sky, radius = radius, fallback = BlurFallback.CpuBlur)
}
```

## Blur

| 0.7.x and 1.0.0-alpha01 | Current |
|---|---|
| `cloudy(radius = 24)` and `cloudy(sky, radius = 24)`, an `Int` in pixels | a `Dp`: `radius = 10.dp` |
| `CloudyDefaults.BACKGROUND_RADIUS` | `CloudyDefaults.BackgroundBlurRadius` |
| `cpuBlurEnabled = true` | `fallback = BlurFallback.CpuBlur` |
| `cpuBlurEnabled = false`, the default | leave it out, or choose the color: `fallback = BlurFallback.ColorOverlay(color)` |

- The `Int` overloads are deprecated, and only they take `cpuBlurEnabled`: change it together with the radius. To keep the exact old look, pass `with(LocalDensity.current) { 24.toDp() }`. A
  plain `Dp` value is better for new code, because it looks the same on every screen: divide the old number by the density
  it was chosen on, which is 2.5 to 3 on most phones.

- **A radius that the old call left out changes without a warning.** `cloudy()` was 10 pixels and is now 4 dp.
  `cloudy(sky = sky)` was 20 pixels and is now 8 dp. To keep the look, pass the old value converted to `Dp`.

## Liquid glass

| 0.7.x and 1.0.0-alpha01 | Current |
|---|---|
| `lensSize = Size(350f, 350f)`, in pixels | `lensSize = DpSize(130.dp, 130.dp)` |
| `cornerRadius = 50f`, in pixels | `cornerRadius = 20.dp` |
| `refraction` | `refractionHeight` |
| `curve` | `refractionAmount` |
| `edge = x` | `rimWidth`: `x * 20` pixels, converted to `Dp` |
| `edge = 0f` | `rimWidth = 0.dp` **and** `specular = LiquidGlassDefaults.NoSpecular` |
| `glow`, `LiquidGlassGlow` | `specular`, `LiquidGlassSpecular` |
| `LiquidGlassDefaults.Glow`, `NoGlow` | `Specular`, `NoSpecular` |
| `LiquidGlassDefaults.LENS_SIZE`, `CORNER_RADIUS`, `EDGE` | `LensSize`, `CornerRadius`, `RimWidth` |
| `LiquidGlassDefaults.REFRACTION`, `CURVE` | `REFRACTION_HEIGHT`, `REFRACTION_AMOUNT` |
| `LiquidGlassDefaults.GLOW_INTENSITY`, `GLOW_SHARPNESS` | `SPECULAR_INTENSITY`, `SPECULAR_SHARPNESS` |

`lensCenter` stays in pixels, like pointer positions. To keep the exact old size, convert each pixel value with the
density: `with(LocalDensity.current) { DpSize(350f.toDp(), 350f.toDp()) }`. A plain `Dp` value looks the same on every screen.

- **A length that the old call left out changes too**, without a warning if it passes no pixel length and no old argument name. The old defaults were 350 x 350 and 50 pixels, the new ones are
  130 x 130 and 20 dp. To keep the look, pass the old value converted to `Dp`.
- **`edge` passed by position** is the tenth argument, after `tint`. It is now read as `rimWidth` in pixels, and
  every call with pixels gets the same warning. Multiply it by 20, and for 0 also pass `NoSpecular`.
- Old and new argument names in one call do not compile. Rename all of them.
- Where there is a shader (Android 13+, iOS, macOS, desktop, web), the old rim was 12 pixels wide for every `edge` above
  0. `x * 20` pixels is the library's mapping, and 12 pixels keeps the old look there.
- Old names and pixel lengths still compile as deprecated calls, so check for warnings and not only for errors.

`sky`, `cloudy` and `liquidGlass` are no longer `@Composable`, except for the deprecated versions.

## Mirage

| 0.7.x | 1.0.0-alpha01 | Current |
|---|---|---|
| `Optic`, `FilterOptic` | `MirageShader`, `FilterShader` | same as alpha01 |
| `Optic.composite`, `CompositeOptic` | `MirageShader.composite`, `CompositeShader` | `MirageShader.imageFilter`, `ImageFilterShader` |
| `Optic.colorize`, `ColorizeOptic` | `MirageShader.colorize`, `ColorizeShader` | `MirageShader.colorFilter`, `ColorFilterShader` |
| `Optic.generate`, `GenerateOptic` | `MirageShader.generate`, `GeneratorShader` | same as alpha01 |
| `filter(optic = ...)`, `overlay(optic = ...)` | `shader = ...` | same as alpha01 |
| `mirage(plan = ...)` | `pipeline = ...` | same as alpha01 |
| `MirageParams`, `DuotoneParams`, ... | same as 0.7.x | `ShaderUniforms`, `DuotoneUniforms`, ... |
| `paramsFactory = ...`, `params = { }` | same as 0.7.x | `uniformsFactory`, `uniforms` |
| `UFloat`, `UOffset`, `USize`, `UInt1`, `UVec3`, `UVec4`, `UFloatArray`, `UColor`, `UTexture` | same as 0.7.x | `UniformFloat`, `UniformOffset`, `UniformSize`, `UniformInt1`, ... |
| `iLight` uniform | same as 0.7.x | `lightDir` |

A class with uniforms and a named shader keep working after these renames. A new shader is shorter with the body written in
place, see [shader-dsl.md](shader-dsl.md). `MirageScope` is sealed, so an app cannot implement it anymore. A body passed in a
variable needs its name: `MirageShader.imageFilter("name", ::Uniforms, body = body)`.

These names have no deprecated aliases, so the compiler finds all of them. `sksl` now defaults to `agsl`: leave it out when
both are the same text.

### Bundled shaders

`MirageOptics` (0.7.x) and `MirageShaders` (alpha01) are gone.

| Before | Current |
|---|---|
| `Duotone`, `DuotoneParams` | `CloudyTextures.Duotone` and `DuotoneUniforms` in `com.skydoves.cloudy.shaders`. Add `com.github.skydoves:cloudy-shaders` in the same version. Translucent pixels get a little darker |
| `Chromatic` | removed: copy the [ThinFilm example](https://github.com/skydoves/Cloudy/blob/main/docs/src/wasmJsMain/kotlin/docs/example/ThinFilm.kt) into the app. Its uniforms `chromatic...` are now `thinFilm...` |
| `OilSlick`, `SoapBubble`, `MetallicFoil`, `Pearl` | removed: the same example with the uniforms below |
| `Specular` | removed: `Modifier.liquidGlass` with a `LiquidGlassSpecular`. The picture is not the same |
| `Foil`, `RainyWindow` | removed, without a replacement |

| Look | `thinFilmGain` | `thinFilmKRGB` | `thinFilmFloor` | `thinFilmWashout` | `thinFilmModulate` | `thinFilmRimBoost` |
|---|---|---|---|---|---|---|
| `OilSlick` | 5.5 | 1, 1.30, 1.72 | 0.05 | 0.07 | 0.75 | 0 |
| `SoapBubble` | 1.7 | 1, 1.11, 1.26 | 0.22 | 0.50 | 0.22 | 0 |
| `MetallicFoil` | 3.6 | 1, 1.26, 1.62 | 0.03 | 0.05 | 0.82 | 0.45 |
| `Pearl` | 2.4 | 1, 1.07, 1.18 | 0.46 | 0.58 | 0.20 | 0.45 |

`thinFilmKRGB` takes four numbers, the last one 0: `thinFilmKRGB(1f, 1.30f, 1.72f, 0f)`.

### Kotlin shader bodies, new in alpha01

| 1.0.0-alpha01 | Current |
|---|---|
| `{ xy -> sampleContent(xy) }` | `{ content, xy -> content.eval(xy) }` |
| `color.rgb = x`, `color.a = x` | `color = color.copy(rgb = x)`, `color = color.copy(a = x)` |
| `Float1Type`, `Half4Type`, ... | `Float1`, `Half4`, ... |
| `LocalFloat1`, `LocalHalf4`, ... | `ShaderLocal` |
| `UBool` | `Bool` |
| `boxRoundedSDF` | `sdRoundedBox` |
| `signSelect(v)` | `select(v greaterThanEqual 0f, float1(1f), float1(-1f))` |
| `processColor`, `lensNormalDirection`, `foilHash` | removed: write the code in a `shaderFunction` |

**Two changes in a body compile and draw something else.** After `val old = pixel`, writing to `pixel` no longer changes `old`. And
on Android 10-14, `content.eval` outside of the content is now transparent instead of the color of the edge; to keep the
old picture, limit the position as in [shader-dsl.md](shader-dsl.md).

A shader can also throw now where it drew before: for a uniform of another object, a division by the number 0, and for names
that are not only A to Z, digits and `_`, or that are used twice. `clamp` of a `Half1` returns a `Half1`.

## Before 0.3

`cloudy(radius, graphicsLayer = ...)` lost its `graphicsLayer` argument. `CloudyState.Success(bitmap)` became
`CloudyState.Success.Applied`, which has no bitmap (Android 12+, iOS), and `CloudyState.Success.Captured(bitmap)`. In
the current version, `CloudyState.Success.Scrim` is `Success.ColorOverlay` and `CloudyState.Nothing` is `Idle`, with deprecated
aliases, and a `when` over a `CloudyState` needs an `else` branch.

## When you are done

Only in a trusted project with permission to run the build, verify the migration as follows.
Otherwise request existing build and rendering results.

For Current, rebuild shared libraries calling `sky`, `cloudy`, `Modifier.mirage` or the old
`CloudyState.Nothing` and `Success.Scrim` entries. Obtain compatible binaries for third-party callers.
A 0.7.x library calling only `liquidGlass` remains binary compatible. Build the consuming app against the
rebuilt libraries. Discover tasks with `./gradlew :shared:tasks --all` and use the project's actual targets,
for example `./gradlew :shared:compileKotlinDesktop :app:assembleDebug`. Recheck the resolved versions.

Compare the same screen at two densities, including omitted lengths and a zero rim. Check CPU fallback on
Android 11 or earlier and shader output on a supported target. Report which targets you could not run.
Compile all targets and look for deprecation warnings from Cloudy. Then render the changed composables before and after
the upgrade, as in [check.md](check.md), or tell the user which screens to look at.
