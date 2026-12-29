---
name: cloudy
description: Use when code uses or should use Cloudy (com.github.skydoves:cloudy, com.skydoves.cloudy) in Jetpack Compose or Compose Multiplatform - blur, backdrop blur or frosted glass, liquid glass, Mirage shaders and their Kotlin shader DSL, porting AGSL, upgrading from 0.7.x or 1.0.0-alpha01, or an effect that is missing on some Android versions.
license: Apache-2.0
---

# Cloudy

Read existing evidence for each target before editing. Do not run project code for diagnosis.
Verify the artifact origin and API even if the coordinate looks familiar. Leave dependencies untouched unless asked to upgrade.
If it is unclear, use [Gradle version checks](references/version.md) first. For older versions or an upgrade,
choose a [migration route](references/migration.md) before using the examples below. They target the API
after `1.0.0-alpha01` and require a matching build. Public alpha01 takes integer blur radii and has no `cloudy-shaders`.

## When to use it

| Effect | API |
|---|---|
| Blur a composable's own content | `Modifier.cloudy(radius = 6.dp)` |
| Blur what is behind a composable (frosted glass) | `Modifier.sky(sky)` on the background, `Modifier.cloudy(sky = sky)` on the surface |
| A glass lens that bends a composable's own content | `Modifier.liquidGlass(lensCenter = ...)` |
| Reeded (fluted) glass, sand-blasted glass, a mosaic or a duotone over what is behind a composable | `Modifier.sky(sky)` on the background, `Modifier.cloudy(sky = sky, texture = CloudyTextures.Reeded)` on the surface, from `cloudy-shaders` |
| Your own shader over a composable's own content | `Modifier.mirage { imageFilter { ... } }`: read [references/shader-dsl.md](references/shader-dsl.md) first |
| Your own shader over what is behind a composable | the same body in `cloudy(sky = sky, texture = MirageShader.imageFilter { ... })`, or in `Modifier.mirage(sky = sky) { ... }` for several stages |

Everything is in the package `com.skydoves.cloudy`, except `CloudyTextures` in `com.skydoves.cloudy.shaders` and the parts
of the shader DSL in `com.skydoves.cloudy.edsl`. Mirage and textures need `@OptIn(ExperimentalMirage::class)`.

What each Android version draws. iOS, macOS, desktop and web draw everything.

| API | Android 6-9 (23-28) | Android 10-11 (29-30) | Android 12-12L (31-32) | Android 13+ (33+) |
|---|---|---|---|---|
| `cloudy(radius)` | CPU blur | CPU blur | blur | blur |
| `cloudy(sky)` | **no blur**, a color over the sharp background, unless `fallback = BlurFallback.CpuBlur` | same as 6-9 | blur | blur |
| `liquidGlass` | zoom, tint and rim, **no refraction** | same | same | everything |
| `mirage { }` | only color filters with a `colorMatrix`, such as `CloudyTextures.Duotone` | same as 6-9 | same as 6-9 | everything |
| `mirage(sky)` | same as `mirage { }` | the first filter that can run | the first filter that can run | everything |
| `cloudy(sky, texture)` | `CloudyTextures.Duotone`; for others the `fallback` color | the texture | the texture | everything |

On Android 10-12L, `mirage(sky)` and `cloudy(sky, texture)` cannot run overlays, `MirageShader.raw`, or a shader that reads
`mirageTime` or an image. There the first result also comes a few frames late, and again after a resize.

`mirage` throws nothing when it skips a stage: the content or the backdrop shows unchanged. When no stage can run, its argument
`fallback` draws something else: `MirageFallback.Content(modifier)`, or `MirageFallback.Solid(color)`, which lies under the
composable's own content. Over a `sky`, only `Solid` also covers the frames before the first result.

The `fallback` of `cloudy(sky, texture)` is a color, opaque by default. It covers the backdrop in every frame that cannot draw
the texture, and lies under a texture that is transparent. The `tint` is drawn over it too, so do not mix the tint into it. A
texture with an `amount` below 1 still shows the backdrop.

Tell the user when the app's `minSdk` includes a version that does not draw what they asked for.

## When to use something else

- Only Android 12 and later, and one even blur of a composable's own content: Compose's `Modifier.blur` is enough.
- A lens that refracts the background behind it: `liquidGlass` cannot do it, because it only sees its own content.

## Set up

Check that a version after `1.0.0-alpha01` is published before you add Cloudy to a project. If it is not, tell the user: use
`1.0.0-alpha01` with the old names, and do not invent a version.

Add `com.github.skydoves:cloudy` to `commonMain` (or to the Android module). `CloudyTextures` needs
`com.github.skydoves:cloudy-shaders` too, in the same version; `1.0.0-alpha01` and earlier public releases do not have it.
Cloudy needs Kotlin 2.4.0, Compose Multiplatform 1.11.1, `minSdk` 23 and `compileSdk` 35 or later.

Frosted glass:

```kotlin
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.BlurFallback
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky

@Composable
fun FrostedNavigation(background: @Composable () -> Unit, tabs: @Composable () -> Unit) {
  val sky = rememberSky()
  Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().sky(sky)) { background() }
    Box(
      Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .height(64.dp)
        .cloudy(
          sky = sky,
          radius = 10.dp,
          tint = Color.Black.copy(alpha = 0.25f),
          fallback = BlurFallback.CpuBlur, // without it, Android 11 and earlier show only a color
          shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        ),
    ) { tabs() }
  }
}
```

A glass lens that follows the finger, with a label that stays sharp:

```kotlin
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.liquidGlass

@Composable
fun GlassLoupe(map: @Composable () -> Unit, label: @Composable () -> Unit) {
  var center by remember { mutableStateOf(Offset(200f, 200f)) }
  Box {
    Box(
      Modifier
        .pointerInput(Unit) { detectDragGestures { change, _ -> center = change.position } }
        .liquidGlass(
          lensCenter = center, // pixels, like pointer positions
          lensSize = DpSize(150.dp, 100.dp),
          cornerRadius = 30.dp,
          refractionHeight = 0.35f, // width of the bending band, as a fraction of half the shorter side
          refractionAmount = 0.25f, // displacement at the edge, as a fraction of half the shorter side
          dispersion = 0.1f,
          rimWidth = 1.5.dp,
        ),
    ) { map() }
    label() // outside of the modifier, so the lens does not bend it
  }
}
```

A panel of reeded glass over a moving background, from the package `cloudy-shaders`:

```kotlin
@file:OptIn(ExperimentalMirage::class)

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky

@Composable
fun ReededPanel(background: @Composable () -> Unit, controls: @Composable BoxScope.() -> Unit) {
  val sky = rememberSky()
  Box {
    Box(Modifier.sky(sky)) { background() }
    Box(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(16.dp)
        .fillMaxWidth()
        .height(72.dp)
        .cloudy(
          sky = sky,
          texture = CloudyTextures.Reeded { ribWidth(16.dp) },
          tint = Color.Black.copy(alpha = 0.3f), // over the texture
          fallback = Color.DarkGray, // under the tint, where the texture cannot draw; an opaque tint by default
          shape = RoundedCornerShape(24.dp),
        ),
      content = controls,
    )
  }
}
```

`CloudyTextures` has these and no others. Lengths are in dp. `amount` goes from 0, the plain backdrop, to 1.

| Texture | Values |
|---|---|
| `Reeded` | `ribWidth`, `angle`, `refraction`, `softness`, `shading`, `amount` |
| `Frosted`, sand-blasted glass with a fine grain | `softness`, `amount` |
| `Mosaic`, flat cells. It is not a security feature: text under it can be recovered | `cellSize`, `amount` |
| `Duotone`, two colors in place of all others | `shadow`, `highlight`, `amount` |

A texture is also a filter: `Modifier.mirage { filter(CloudyTextures.Duotone) { shadow(Color.Blue) } }` draws it over the
composable's own content. A texture covers a blur of the same `sky` instead of mixing with it.

## Common mistakes

- **Wrong modifier for the job.** `cloudy(radius)`, `liquidGlass` and `mirage { }` change the content of the composable
  they are on. Only the overloads with `sky` read what is behind it.
- **Pixels taken as dp.** Lengths of `cloudy`, `liquidGlass` and `CloudyTextures` are in dp. `lensCenter` and all positions in
  a shader are in pixels. `uniform` turns a `Dp` into pixels.
- **Rounded glass made with `clip`.** Pass `shape` to `cloudy(sky, ...)`, for a blur and for a texture. With a
  `Modifier.clip`, a thin line of a texture's `fallback` can show at the edge, and a glass inside its own `sky` gets slower on
  Android and misses some changes elsewhere. `shape` does not clip the glass's own content. `mirage(sky)` has no `shape`, so
  it does need `clip`.
- **Needless `sky.invalidate()`.** The glass follows scrolls, animations and new content by itself. Call it only for what
  Compose cannot see, such as a video in an `AndroidView`, or on Android a change of only a render effect or a shadow. The
  KDoc of `Sky.invalidate` lists the rest. For a change that lasts, pass its length: `sky.invalidate(durationMillis = 240)`.
- **A shader or texture without `filter`.** `mirage { CloudyTextures.Reeded { ... } }` compiles and draws nothing. Write
  `mirage { filter(CloudyTextures.Reeded) { ... } }`.
- **Two `Modifier.sky` with one `Sky`.** A `Sky` holds one background. Use one `rememberSky()` for each.
- **State read too early.** Read changing values inside the block of a texture or of `filter(...) { }`, or in a shader body
  through `uniform { state.value }`. Those run on every draw, without recomposition.
- **`light.direction = ...`.** `direction` is read-only. For a fixed light, use `remember { LiquidGlassLight(Offset(0f, -1f)) }`. For
  one that moves, use `rememberGyroLightSource` or `rememberTransformLightSource`, with
  `@OptIn(ExperimentalLiquidGlassMotion::class)`. The gyro light needs `NSMotionUsageDescription` in the iOS app's
  `Info.plist`, or iOS ends the app. It stands still below Android 13, on desktop and on web. Read `light.direction` while drawing to light something else the same way:
  it points toward the light, y grows down, and its length has no meaning and can be zero.
- **Uniforms set with `=`.** Call them: `ribWidth(16.dp)`, not `ribWidth = 16.dp`.

## Migrate

Follow [references/migration.md](references/migration.md). Some renamed arguments also changed their unit, and a few cases
compile without a warning and draw something else, such as a call that leaves out a length.

## Check the app

A shader mistake often shows only when the shader is built or drawn, so compiling is not enough. Render the composable
to a PNG on the JVM and look at it: [references/check.md](references/check.md). That covers the shader itself. The
Android 12L and earlier paths need a device or an emulator of that version.
