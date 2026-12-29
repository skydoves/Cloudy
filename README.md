<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="screenshots/logo_dark.svg" />
    <img src="screenshots/logo_light.svg" width="360" alt="Cloudy logo" />
  </picture>
</p>
<h1 align="center">Cloudy</h1></br>

<p align="center">
  <a href="https://opensource.org/licenses/Apache-2.0"><img alt="License" src="https://img.shields.io/badge/License-Apache%202.0-blue.svg"/></a>
  <a href="https://android-arsenal.com/api?level=23"><img alt="API" src="https://img.shields.io/badge/API-23%2B-brightgreen.svg?style=flat"/></a>
  <a href="https://github.com/skydoves/cloudy/actions/workflows/android.yml"><img alt="Build Status" 
  src="https://github.com/skydoves/cloudy/actions/workflows/android.yml/badge.svg"/></a>
  <a href="https://androidweekly.net/issues/issue-545"><img alt="Android Weekly" src="https://skydoves.github.io/badges/android-weekly.svg"/></a>
  <a href="https://github.com/skydoves"><img alt="Profile" src="https://skydoves.github.io/badges/skydoves.svg"/></a>
</p><br>

<p align="center">
Kotlin Multiplatform surface effects library for Compose — blur, liquid glass, and shader-driven looks — with GPU-accelerated rendering and CPU fallback for older devices. See <a href="https://skydoves.github.io/Cloudy/">documentation</a> for more details.
</p><br>

> <p align="center">Cloudy started as a backport of the blur effect for Jetpack Compose with cross-platform support, and has grown to cover liquid glass and open shader effects as well.
> The `Modifier.cloudy(radius = …)` blur path supports only Android 12 and higher without the deprecated `RenderScript` APIs; see <a href="#platform-support-self-blur">Platform Support</a> for the CPU fallback on older devices.</p>

<p align="center">
<img src="preview/gif0.gif" width="268"/>
<img src="preview/img1.png" width="270"/>
<img src="preview/img2.png" width="268"/>
</p>

Cloudy ships four independent effects you can mix and match on any composable — pick the ones you need:

| Effect | Modifier | What it does |
|--------|----------|---------------|
| [Self blur](#self-blur) | `Modifier.cloudy(radius = …)` | Blurs a composable's **own** content |
| [Backdrop blur](#backdrop-blur) | `Modifier.cloudy(sky = …)` | Blurs the content **behind** a composable (glassmorphism) |
| [Liquid Glass](#liquid-glass) | `Modifier.liquidGlass(…)` | A realistic glass lens with refraction and chromatic dispersion |
| [Mirage](#mirage) | `Modifier.mirage { }` | An open shader-effect plan: run ready-made shaders or your own |

**Table of contents**

- [Download](#download)
- **Part I — Effects**
  - [Self blur](#self-blur)
  - [Backdrop blur](#backdrop-blur)
  - [Liquid Glass](#liquid-glass)
  - [Mirage](#mirage)
- **Part II — Going further**
  - [Motion-driven light sources](#motion-driven-light-sources)
  - [Authoring your own Mirage shader](#authoring-your-own-mirage-shader)
  - [Mirage naming migration](#mirage-naming-migration)
  - [Migrating to 1.0](#migrating-to-10)
  - [Blur effect with network images](#blur-effect-with-network-images)
- [Acknowledgements](#acknowledgements)
- [License](#license)

## Download

[![Maven Central](https://img.shields.io/maven-central/v/com.github.skydoves/cloudy.svg?label=Maven%20Central)](https://search.maven.org/search?q=g:%22com.github.skydoves%22%20AND%20a:%22cloudy%22)

### Version Catalog

If you're using Version Catalog, you can configure the dependency by adding it to your `libs.versions.toml` file as follows:

```toml
[versions]
#...
cloudy = "1.0.0-alpha01"

[libraries]
#...
compose-cloudy = { module = "com.github.skydoves:cloudy", version.ref = "cloudy" }
```

### Gradle
Add the dependency below to your **module**'s `build.gradle.kts` file:

```gradle
dependencies {
    implementation("com.github.skydoves:cloudy:1.0.0-alpha01")
    
    // if you're using Version Catalog
    implementation(libs.compose.cloudy)
}
```

For Kotlin Multiplatform, add the dependency below to your **module**'s `build.gradle.kts` file:

```gradle
sourceSets {
    commonMain.dependencies {
        implementation("com.github.skydoves:cloudy:$version")
    }
}
```

### Requirements

Kotlin 2.4.0+ and Compose Multiplatform 1.11.1+. Android apps also need `minSdk` 23, `compileSdk` 35+, and Android Gradle Plugin 8.6.0+.

> **Not released yet:** the examples on this page are for the next version. In `1.0.0-alpha01`, `radius` is an `Int` in pixels, such as `Modifier.cloudy(radius = 15)`, and some other names are different. For that version, read the [`1.0.0-alpha01` README](https://github.com/skydoves/Cloudy/blob/1.0.0-alpha01/README.md), but in its Mirage examples write `MirageShaders` for `MirageOptics` and `MirageShader` for `Optic`.

### AI coding agents

An [agent skill](skills/cloudy) teaches Claude Code, Codex, Cursor and other agents the current API, the limits of each Android version, and the migration from older versions. Add it to your project:

```bash
npx skills add skydoves/cloudy
```

# Part I — Effects

## Self blur

Cloudy offers two blur modes: `Modifier.cloudy(radius = …)` blurs a composable's **own** content (covered here), while [Backdrop blur](#backdrop-blur) blurs the content *behind* a composable for glassmorphism surfaces.

### Basic Usage

You can implement blur effect with `Modifier.cloudy()` modifier as seen below:

```kotlin
Text(
  modifier = Modifier.cloudy(),
  text = "This text is blurred"
)
```

<img align="right" src="preview/img2.png" width="290"/>

You can change the degree of the blur effect by changing the `radius` parameter of `Modifier.cloudy()` modifier.

```kotlin
Column(
  modifier = Modifier.cloudy(radius = 6.dp)
) {
  Image(..)

  Text(
    modifier = Modifier
      .fillMaxWidth()
      .padding(8.dp),
    text = posterModel.name,
    fontSize = 40.sp,
    color = MaterialTheme.colors.onBackground,
    textAlign = TextAlign.Center
  )

  Text(
    modifier = Modifier
      .fillMaxWidth()
      .padding(8.dp),
    text = posterModel.description,
    color = MaterialTheme.colors.onBackground,
    textAlign = TextAlign.Center
  )
}
```

### Observing Blurring Status

You can monitor the status of the blurring effect by using the `onStateChanged` parameter, which provides `CloudyState`. This allows you to observe and respond to changes in the blurring effect's state effectively.

```kotlin
GlideImage(
  modifier = Modifier
    .size(400.dp)
    .cloudy(
      radius = 10.dp,
      onStateChanged = { state ->
        when (state) {
          is CloudyState.Success.Applied -> {
            // GPU blur applied (iOS, Android 31+)
            // No bitmap available - blur rendered directly
          }
          is CloudyState.Success.Captured -> {
            // CPU blur completed (Android 30-)
            // Blurred bitmap available: state.bitmap
            val blurredBitmap = state.bitmap
          }
          is CloudyState.Success.ColorOverlay -> {
            // Reported only by backdrop blur (Android 30-)
          }
          is CloudyState.Loading -> {
            // Blur processing in progress
          }
          is CloudyState.Error -> {
            // Handle error: state.throwable
          }
          CloudyState.Idle -> {
            // Initial state
          }
          else -> {
            // A state added in a later version
          }
        }
      }
    ),
  ..
)
```

`CloudyState` has the following types:

| State | Description | Bitmap Available |
|-------|-------------|------------------|
| `Success.Applied` | GPU blur applied in rendering pipeline | No |
| `Success.Captured` | CPU blur completed with bitmap | Yes (`state.bitmap`) |
| `Success.ColorOverlay` | Sharp backdrop under a color instead of blur (backdrop blur only, on Android 30- with `BlurFallback.ColorOverlay`) | No |
| `Loading` | Blur processing in progress | No |
| `Error` | Blur operation failed | No |
| `Idle` | Initial state | No |

You can keep `state.bitmap` and draw it later. Do not change or recycle it.

A later version can add more states, so give a `when` an `else` branch. `Success.Scrim` and `Nothing` are the former names of `Success.ColorOverlay` and `Idle`. They still work, with a deprecation warning.

### Maintaining Blurring Effect on Responsive Composable

On Android 30 and below, `Modifier.cloudy` captures the bitmap of the composable node under the hood.

```kotlin
LazyVerticalGrid(
  state = rememberLazyGridState(),
  columns = GridCells.Fixed(2)
) {
  itemsIndexed(key = { index, item -> item.id }, items = posters) { index, item ->
    HomePoster(poster = item)
  }
}

@Composable
private fun HomePoster(poster: Poster) {
    ConstraintLayout {
      val (image, title, content) = createRefs()
      GlideImage(
        modifier = Modifier
          .cloudy(radius = 6.dp)
          .aspectRatio(0.8f)
          .constrainAs(image) {
            centerHorizontallyTo(parent)
            top.linkTo(parent.top)
          }
          ..
```

### Platform Support (Self Blur)

| Platform | Implementation | Performance | State Type |
|----------|----------------|-------------|------------|
| Android 31+ | RenderEffect (GPU) | GPU-accelerated | `Success.Applied` |
| Android 30- | Native C++ (CPU) | NEON/SIMD optimized | `Success.Captured` |
| iOS | Skia BlurEffect (Metal GPU) | GPU-accelerated | `Success.Applied` |
| macOS | Skia BlurEffect (Metal GPU) | GPU-accelerated | `Success.Applied` |
| Desktop (JVM) | Skia BlurEffect (GPU) | GPU-accelerated | `Success.Applied` |
| WASM (Browser) | Skia BlurEffect (WebGL) | GPU-accelerated | `Success.Applied` |

> See [Backdrop blur](#platform-behavior-background-blur) and [Liquid Glass](#platform-support-liquid-glass) for their own platform support tables.

## Backdrop blur

Background blur — also called **backdrop blur** — blurs the content that sits *behind* a composable, producing a glassmorphism / frosted-glass surface such as a translucent app bar, bottom navigation, or card. Unlike `Modifier.cloudy(radius = …)`, which blurs a composable's **own** content, the backdrop API samples a shared snapshot of the background and renders it blurred *underneath* your overlay.

It is built from three pieces:

| API | Role |
|-----|------|
| `rememberSky()` | Creates a `Sky` — the shared state holder for the captured background. |
| `Modifier.sky(sky)` | Marks the **source** container whose content is captured for blur. |
| `Modifier.cloudy(sky = sky, …)` | The **overlay** that draws the captured background, blurred and clipped to its bounds. |

https://github.com/user-attachments/assets/c22cb656-4415-471e-a30a-521d39344447

https://github.com/user-attachments/assets/faf67c77-cb1e-4b20-994b-bb8afe340087

### Basic Usage

Put `Modifier.sky(sky)` on the background you want to blur, then overlay a composable with `Modifier.cloudy(sky = sky, …)`:

```kotlin
val sky = rememberSky()

Box(modifier = Modifier.fillMaxSize()) {
  // 1) Source — the content captured for blur
  LazyVerticalGrid(
    columns = GridCells.Fixed(2),
    modifier = Modifier.sky(sky),
  ) {
    items(posters) { poster -> GridPosterItem(poster) }
  }

  // 2) Overlay — a frosted glass app bar that blurs the grid behind it
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(56.dp)
      .cloudy(
        sky = sky,
        radius = 8.dp,
        tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.3f),
      )
  ) {
    Text("Frosted Glass App Bar")
  }
}
```

### Clipping to a Shape

By default the blurred backdrop is clipped to a rectangle. Pass a `shape` so the blur follows rounded corners instead of leaving a hard rectangular box inside a rounded glass surface:

```kotlin
val barShape = RoundedCornerShape(36.dp)

Row(
  modifier = Modifier
    .clip(barShape)
    .cloudy(sky = sky, radius = 10.dp, shape = barShape)
    .background(Color.White.copy(alpha = 0.15f)),
) {
  // tabs
}
```

### Progressive (Gradient) Blur

Use the `progressive` parameter to fade the blur across the surface — ideal for scroll-edge fades or vignettes:

```kotlin
// Blur is strongest at the top and fades to clear toward the bottom
Modifier.cloudy(
  sky = sky,
  radius = 10.dp,
  progressive = CloudyProgressive.TopToBottom(),
)
```

| Mode | Effect |
|------|--------|
| `CloudyProgressive.None` | Uniform blur (default) |
| `CloudyProgressive.TopToBottom(start, end, easing)` | Blur fades from top → bottom |
| `CloudyProgressive.BottomToTop(start, end, easing)` | Blur fades from bottom → top |
| `CloudyProgressive.Edges(fadeDistance, easing)` | Blur at all four edges, clear in the center |

`easing` shapes the transition between blurred and clear, and defaults to `FastOutSlowInEasing`.

> Progressive blur works on every platform. On Android 30 and below it needs `fallback = BlurFallback.CpuBlur`; a color overlay ignores it.

### Refreshing the Blur

The blur follows the background by itself: scrolls, animations, and content that changes, whether or not a gesture drives them. Once nothing on the screen moves, it draws no more frames.

Call `Sky.invalidate()` for changes Compose does not know about or Cloudy cannot see:

- Content that redraws without a Compose state, such as a video in an `AndroidView`.
- On Android, content where only a render effect or a shadow changes, such as an animated `Modifier.blur` or `liquidGlass`.
- On Android, a dash effect or a color matrix that a draw block makes from a value it does not read from a state itself, such as a parameter of the composable.
- On Android, a background with a draw block that draws something else each time it runs, such as random particles, unless a state that a draw block reads changes too.
- On iOS, macOS, desktop and web, a glass inside the sky with a layer in between, such as a `cloudy(sky)` item of a `LazyColumn` in the sky. Only scroll gestures refresh it.

`invalidate()` refreshes for a short moment. For a change that lasts longer, pass its duration, or the blur stops partway:

```kotlin
sky.invalidate(durationMillis = 240)
```

> **Cost on Android:** some glasses draw a capture of the background: `cloudy(sky)` on Android 30 and below, `mirage(sky)` on every version, and `cloudy(sky)` on Android 31+ with a layer between it and its sky. They capture once or more for each frame the background changes in, which can drop frames on a slow device. While the background stands still nothing is captured, even if something on the glass moves. Exceptions are the first seconds after a scroll of the background, the frame after an animation, and a background with an AGSL `RuntimeShader`: there, every frame in which any state of the app changed counts. To tell, Cloudy runs the drawing of the background once or twice more after a frame in which any state of the app changed. Keep side effects and large allocations out of its draw blocks.

### Parameters (`Modifier.cloudy(sky = …)`)

| Parameter | Default | Description |
|-----------|---------|-------------|
| `sky` | – | The `Sky` holding the captured background (required). |
| `radius` | `8.dp` (`CloudyDefaults.BackgroundBlurRadius`) | Blur radius. Must be non-negative. `0.dp` draws the backdrop without a blur or scrim. The CPU blur on Android 30 and below does not blur more above about 290 pixels. |
| `progressive` | `CloudyProgressive.None` | Gradient blur configuration. |
| `tint` | `Color.Transparent` | Optional color blended over the blurred backdrop. Also the color of the default `fallback` on Android 30-. |
| `light` | `null` | Optional experimental `LiquidGlassLight`; when non-null, a moving specular highlight is drawn over the blurred backdrop. `null` leaves the blur unchanged. A color overlay on Android 30- ignores it, and gyro-driven motion needs Android API 33+. |
| `enabled` | `true` | When `false`, no backdrop is drawn, only the composable's own content. |
| `fallback` | `BlurFallback.ColorOverlay()` | What to show on Android 30-: a color over the sharp background, or `BlurFallback.CpuBlur`, which costs more. |
| `shape` | `RectangleShape` | Shape the blurred backdrop is clipped to. |
| `onStateChanged` | `{}` | Callback for `CloudyState` changes. |

### Platform Behavior (Background Blur)

| Platform | API Level | Implementation | Progressive Blur |
|----------|-----------|----------------|------------------|
| Android | 31+ | RenderEffect | Supported |
| Android | 30- | Color overlay, or bitmap + CPU with `BlurFallback.CpuBlur` | Supported with `BlurFallback.CpuBlur` |
| iOS / macOS / Desktop / WASM | – | Skia BlurEffect | Supported |

On Android 30 and below, the default is a translucent color over the sharp backdrop (`CloudyState.Success.ColorOverlay`) instead of a blur, following a performance-first approach. Choose what those devices show with `fallback`:

```kotlin
// The tint, or CloudyDefaults.DefaultScrimColor without one. This is the default.
Modifier.cloudy(sky = sky, tint = tint)

// This color instead of the tint, for example a more opaque one that keeps text readable.
Modifier.cloudy(sky = sky, tint = tint, fallback = BlurFallback.ColorOverlay(Color.White.copy(alpha = 0.8f)))

// A real blur on the CPU, with the tint over it.
Modifier.cloudy(sky = sky, tint = tint, fallback = BlurFallback.CpuBlur)
```

## Liquid Glass

![image](screenshots/liquidglass.gif)

Cloudy provides a `Modifier.liquidGlass()` that creates a realistic glass lens effect with SDF-based crisp edges, normal-based refraction, and chromatic dispersion.

**Note:** For blur effects, use `Modifier.cloudy()` separately. The two modifiers are designed to work independently, giving you full control over each effect.

### Basic Usage

```kotlin
var lensCenter by remember { mutableStateOf(Offset(100f, 100f)) }

Box(
  modifier = Modifier
    .fillMaxSize()
    .pointerInput(Unit) {
      detectDragGestures { change, _ ->
        lensCenter = change.position
      }
    }
    .cloudy(radius = 6.dp) // Use Cloudy for blur (independent)
    .liquidGlass(lensCenter = lensCenter) // Lens distortion effect
) {
  Image(
    painter = painterResource(R.drawable.photo),
    contentDescription = null,
    modifier = Modifier.fillMaxSize()
  )
}
```

### Combining with Cloudy Blur

The `liquidGlass()` and `cloudy()` modifiers are independent and composable:

```kotlin
// Blur only
.cloudy(radius = 8.dp)

// Lens effect only
.liquidGlass(lensCenter = lensCenter)

// Both effects combined
.cloudy(radius = 6.dp)
.liquidGlass(lensCenter = lensCenter)
```

This separation gives you full access to Cloudy's blur API (`radius`, `onStateChanged`, `CloudyState`) while using the liquid glass lens effect.

### Customization

> **Not released yet:** `refractionHeight`, `refractionAmount`, `rimWidth` and `specular` arrive in the next version. `1.0.0-alpha01` and earlier use the names in the left column of [Migrating to 1.0](#migrating-to-10).

You can customize the liquid glass effect with various parameters:

```kotlin
.liquidGlass(
  lensCenter = lensCenter,
  lensSize = DpSize(130.dp, 130.dp), // Size of the glass lens
  cornerRadius = 20.dp,         // Rounded corners
  refractionHeight = 0.25f,     // Width of the refracting band along the edge
  refractionAmount = 0.25f,     // Displacement at the edge
  dispersion = 0.0f,            // Chromatic dispersion (RGB separation)
  saturation = 1.0f,            // Color saturation
  contrast = 1.0f,              // Light/dark contrast
  tint = Color.Transparent,     // Optional color tint
  rimWidth = 1.5.dp,            // Width of the lit rim
)
```

### Parameters

| Parameter | Default | Description | Fallback (Android 23–32) |
|-----------|---------|-------------|------------------------|
| `lensCenter` | - | Center position of the glass lens (required) | Yes |
| `lensSize` | 130.dp x 130.dp | Size of the lens, as a `DpSize` | Yes |
| `cornerRadius` | 20.dp | Corner radius for rounded rectangle shape | Yes |
| `refractionHeight` | 0.25f | Width of the band along the lens edge that refracts, as a fraction of half the lens's shorter side. `0` turns refraction off, `1` reaches the center | No (requires API 33+) |
| `refractionAmount` | 0.25f | How far content is displaced at the lens edge, as a fraction of half the lens's shorter side. Falls to 0 across `refractionHeight` | No (requires API 33+) |
| `dispersion` | 0.0f | Chromatic dispersion/aberration intensity | No (requires API 33+) |
| `saturation` | 1.0f | Color saturation (1.0 = normal) | Approximation |
| `contrast` | 1.0f | Light/dark contrast (1.0 = normal) | Approximation |
| `tint` | Transparent | Optional color tint overlay | Yes |
| `rimWidth` | 1.5.dp | Width of the lit rim along the lens edge. `0.dp` draws no rim. With the shader the rim fades out inward over this width, and `specular` sets its brightness | Yes (as a stroke of this width) |
| `light` | Fixed | Specular light source (see [Motion-driven light sources](#motion-driven-light-sources)) | No (requires API 33+) |
| `specular` | `LiquidGlassDefaults.Specular` | Specular highlight: brightness (`intensity`) and focus (`sharpness`, the specular exponent). Use `LiquidGlassDefaults.NoSpecular` to remove it | No (requires API 33+) |
| `enabled` | true | Enable/disable the effect | Yes |
| `zoom` | `0f` (auto) | Lens-centered magnification: auto is 1.03x on Android 23–32, 1x elsewhere; positive finite values override it | Yes |

> **Note:** On Android 32 and below, the lens refraction effect is not available since it requires `RuntimeShader` (API 33+). The fallback magnifies the content inside the lens by 1.03x and adds tint, rim lighting, and approximate color adjustments. Pass `zoom = 1f` to keep the previous unscaled fallback appearance. For blur effects, use `Modifier.cloudy()` separately.

`zoom` scales the content seen inside the lens around `lensCenter`; it does not scale the lens outline or lighting. Values below 1 zoom out and may expose transparent pixels outside the content bounds. Like the other lens effects, it transforms the modifier's own content, so keep foreground labels and controls in a separate layer if they should stay unscaled.

> **Performance on Android 31–32:** if a `liquidGlass` inside a `Modifier.sky` container has a `Modifier.cloudy(sky = …)` in its own content, any zoom other than 1 (including the default) moves every overlay of that `sky` from the live GPU blur to a bitmap capture. Pass `zoom = 1f` to avoid this. Another overlay of that `sky` inside a clip or `graphicsLayer` has the same effect.

### Platform Support (Liquid Glass)

| Platform | Implementation | Features |
|----------|----------------|----------|
| Android 33+ | RuntimeShader (AGSL) | Full effect |
| Android 23–32 | Fallback | Zoom + tint + rim + shape (no lens refraction) |
| iOS | Skia RuntimeEffect | Full effect |
| macOS | Skia RuntimeEffect | Full effect |
| Desktop (JVM) | Skia RuntimeEffect | Full effect |
| WASM | Skia RuntimeEffect | Full effect |

> Liquid Glass also supports an optional, opt-in motion-driven light source — see [Motion-driven light sources](#motion-driven-light-sources) in Part II.

## Mirage

`Modifier.mirage { }` applies an **open shader-effect plan** to any composable: one modifier runs a plan of typed `MirageShader`s — ready-made ones from [Cloudy Shaders](#cloudy-shaders) or ones you author yourself — against the content it wraps. A shader is just a kernel plus a typed uniform schema, so consumers can add new effects without any library change.

Mirage is behind an experimental opt-in and is excluded from the stable ABI while its surface settles:

```kotlin
@OptIn(ExperimentalMirage::class)
@Composable
fun Poster() { /* ... */ }
```

### Basic Usage

Apply a shader by declaring a `filter` in the pipeline. This one is in the [Cloudy Shaders](#cloudy-shaders) package:

```kotlin
Box(
  modifier = Modifier.mirage {
    filter(CloudyTextures.Duotone) {
      shadow(Color(0xFF1B1B3A))
      highlight(Color(0xFFFFE8C7))
    }
  },
) {
  Image(painter = painterResource(R.drawable.photo), contentDescription = null)
}
```

You can also [write your own](#authoring-your-own-mirage-shader). The uniforms of a lens-shaped shader extend `MirageLensUniforms`, which has a `lensCenter` and a `lensSize` in the content's local pixels. They default to the node's center and full size.

For a lit-glass highlight, use [`Modifier.liquidGlass`](#liquid-glass).

### Textures

A texture is the look of a surface. `Modifier.cloudy(sky, texture = …)` draws the backdrop with it instead of a blur. Every filter shader is a texture, and a block after it sets its values:

```kotlin
Modifier.cloudy(
  sky = sky,
  texture = Ripple { strength(10f) },
  tint = Color.Black.copy(alpha = 0.4f),
  shape = RoundedCornerShape(24.dp),
)
```

`fallback` is the color that shows while the texture cannot be drawn. It is an opaque `tint` by default, or black without one, so the backdrop stays hidden.

- **A texture is not an image.** `CloudyTexture` is the look of a surface. `UniformTexture`, declared with `texture()` in a `ShaderUniforms`, is an image that a shader reads. `cloudy(sky, texture = imageBitmap)` does not compile: `actual type is 'ImageBitmap', but 'CloudyTexture' was expected`.
- **For round corners, pass `shape`.** With a `Modifier.clip` around it, a thin line of the `fallback` can show at the edge: use `Modifier.cloudy(sky, texture = Ripple, shape = RoundedCornerShape(24.dp))`.
- **It does not mix with a blur of the same sky.** In `Modifier.cloudy(sky, 8.dp).cloudy(sky, texture = Ripple)` the texture covers the blur. To blur the result, use `Modifier.clip(shape).cloudy(radius = 6.dp).cloudy(sky, texture = Ripple)` on an empty `Box`. The blur spreads over the edge without the `clip`. On Android 11 and below, that `Box` must not be inside the `Modifier.sky(sky)`.
- **In `mirage`, write `filter(Ripple) { … }`.** `mirage(sky) { Ripple { … } }` without `filter` compiles, but draws nothing.

### Cloudy Shaders

`cloudy-shaders` is a separate package of textures for panels that lie over a photo, a video or any other moving backdrop. Always use the same version of both packages:

```kotlin
implementation("com.github.skydoves:cloudy:$version")
implementation("com.github.skydoves:cloudy-shaders:$version")
```

> **Not released yet:** the package arrives in the next version.

Pass one of the `CloudyTextures` to [`cloudy(sky, texture)`](#textures), and call it to set its parameters:

```kotlin
Box(
  Modifier.cloudy(
    sky = sky,
    texture = CloudyTextures.Reeded { ribWidth(24.dp) },
    tint = Color.Black.copy(alpha = 0.4f),
    shape = RoundedCornerShape(24.dp),
  ),
) {
  Text("Now playing", color = Color.White)
}
```

| Texture | Look | Parameters |
|----------|------|------------|
| `Reeded` | Reeded glass, also called fluted glass: ribs that split the backdrop into stripes | `ribWidth`, `angle`, `refraction`, `softness`, `shading`, `amount` |
| `Frosted` | Sand-blasted glass: a blur that keeps a fine grain | `softness`, `amount` |
| `Mosaic` | Flat cells that tell that something is there without showing it | `cellSize`, `amount` |
| `Duotone` | Two colors in place of all others, so any photo fits the colors of a brand | `shadow`, `highlight`, `amount` |

Lengths are in dp. `amount` goes from `0`, the plain backdrop, to `1`, and suits an animation that fades the texture in.

> **`Mosaic` is not a security feature.** Text under a mosaic can be recovered. Do not put anything on the screen that its viewer may not see: show a placeholder instead.

`Mosaic` blurs the backdrop before it draws the cells, which keeps their colors steady while the backdrop scrolls. On an Android 14 emulator that takes about half as much GPU time again; no real device has been measured. It costs nothing while the backdrop stands still. Make the cells larger than a line of the text behind them: smaller cells still change their color a lot while the text scrolls fast.

The textures draw on Android 10 and above, iOS, macOS, desktop and the web, and `Duotone` also on Android 6 to 9. Elsewhere the panel shows its `fallback` color, which is an opaque `tint` unless you set another one, and opaque black without a tint. That color also lies under a texture where the sky is transparent, for example when a parent of the `Modifier.sky` paints the background. Set `fallback` to the color of that background.

Each texture is a single filter, so you can also use it in a pipeline of your own with `mirage(sky) { filter(CloudyTextures.Reeded) }`. That does not cover the backdrop by itself, so do not use it for `Mosaic`. A `Mosaic` that has to cover the backdrop also needs its `amount` to stay at `1`: on Android 10 to 12L the backdrop still shows for a moment after `amount` rises to `1`. Stacking a texture with other effects needs Android 13 or above, iOS, macOS, desktop or the web.

### Clock

`Modifier.mirage(clock = …)` controls the `mirageTime` uniform that time-driven shaders read, such as a moving sparkle:

- `MirageClock.Auto` (default) — advances `mirageTime` from the frame loop.
- `MirageClock.Paused` — freezes it at the last value.
- `MirageClock.Fixed(seconds)` — pins it to a constant, for deterministic rendering.

### Overlays

An `overlay` composites a content-free generator on top of the filtered result under a blend mode. Ordering follows declaration, regardless of where the overlay appears in the block:

```kotlin
class VignetteUniforms : ShaderUniforms() {
  val amount by uniform(0.6f)
}

val Vignette = MirageShader.generate("vignette", ::VignetteUniforms) { xy ->
  val d = distance(xy / mirageResolution, float2(0.5f, 0.5f))
  half4(half3(0f), half(smoothstep(0.4f, 0.75f, d) * amount))
}

Modifier.mirage {
  filter(CloudyTextures.Duotone)
  overlay(Vignette)
}
```

### Platform Support (Mirage)

| Platform | Implementation | Behavior |
|----------|----------------|----------|
| Android 33+ | RuntimeShader (AGSL) | Full effect |
| Android 29–32 | OpenGL ES 3.0, ColorMatrix | `Modifier.mirage(sky = …)`: one filter, without overlays, raw shaders, or shaders that read `mirageTime` or a texture other than the content. `Modifier.mirage { … }`: filters with a color matrix |
| Android 23–28 | ColorMatrix | Filters with a color matrix |
| iOS / macOS / Desktop (JVM) / WASM | Skia RuntimeEffect (SKSL) | Full effect |

A stage that cannot render is skipped, and the content passes through unchanged. On Android, Cloudy logs a warning with the tag `Mirage` once for each shader that a drawn pipeline skips. When a `fallback` replaces the whole pipeline, a skipped shader may not be logged. To draw something else when no stage renders, pass a `fallback`:

- `MirageFallback.Content(modifier)` applies another modifier in place of the pipeline on a device that renders none of its stages.
- `MirageFallback.Solid(color)` fills the node with a color. With `Modifier.mirage(sky = …)` it also shows while the effect is not ready, for example until the first result on Android 10 to 12L. It does not lie under a drawn effect, so to hide the backdrop use [`Modifier.cloudy(sky, texture)`](#cloudy-shaders) instead:

```kotlin
Modifier.mirage(sky = sky, fallback = MirageFallback.Solid(Color.DarkGray)) {
  filter(CloudyTextures.Reeded)
}
```

> Want to write your own shader instead of using a ready-made one? See [Authoring your own Mirage shader](#authoring-your-own-mirage-shader) in Part II.

# Part II — Going further

The topics below extend an effect from Part I — an opt-in motion source for Liquid Glass, writing a custom Mirage shader, and using Cloudy with a network image loader. Read these once the basics above are working.

## Motion-driven light sources

*Extends: [Liquid Glass](#liquid-glass)*

By default the rim highlight uses a fixed light direction that reproduces the *direction* of the old fixed light. The specular itself is a new multi-term model (a moving focal pool, body sheen, a Blinn rim, and a back-rim, screen-blended), so the highlight looks different from pre-release versions — an intended upgrade, not a bit-for-bit match. Opt in to **gyro-driven specular** to make the highlight sweep across the glass as the device tilts (à la iOS 26 "lights move in space"):

```kotlin
@OptIn(ExperimentalLiquidGlassMotion::class)
@Composable
fun GlassCard() {
  // Hoist once and share across items in a list — one call registers one sensor.
  val light = rememberGyroLightSource(enabled = true)

  Box(
    modifier = Modifier.liquidGlass(
      lensCenter = lensCenter,
      light = light,
    ),
  ) { /* ... */ }
}
```

- **Opt-in & accessible:** the default is a fixed light *direction*; motion is opt-in. Enabling gyro only changes where the light *direction* comes from — the specular model itself is the same whether the light is fixed or motion-driven. When **Reduce Motion** is enabled (Android animator scale `0`, iOS `isReduceMotionEnabled`), the light is frozen and no sensors are registered — observed live.
- **Platform support:** Android **API 33+** (the fallback path has no shader → no-op), iOS, and any device with a motion sensor. Desktop/Web and sensorless devices keep a static light.
- **Lists:** call `rememberGyroLightSource()` **once** above the list and pass the result to each item, so a single sensor listener is shared.

> **iOS:** the consuming app's `Info.plist` **must** declare `NSMotionUsageDescription`, or recent iOS terminates the app on the first device-motion read. Tilting moves the light from `base` toward the side of the screen that points up, in portrait and landscape.

### Transform-driven light (no sensor)

`rememberTransformLightSource` is the sibling of `rememberGyroLightSource`. Instead of the device gyro, it drives the highlight from a composable's **own** `rotationX` / `rotationY` — the same values you apply through `Modifier.graphicsLayer`. It needs no sensor, no platform code, and works on every target including Desktop and Web:

```kotlin
@OptIn(ExperimentalLiquidGlassMotion::class)
@Composable
fun TiltCard() {
  var rx by remember { mutableFloatStateOf(0f) }
  var ry by remember { mutableFloatStateOf(0f) }
  val light = rememberTransformLightSource(rotationX = { rx }, rotationY = { ry })

  Box(
    modifier = Modifier
      .graphicsLayer { rotationX = rx; rotationY = ry; cameraDistance = 12f * density }
      .liquidGlass(lensCenter = lensCenter, light = light),
  ) { /* ... */ }
}
```

The rotations are read as lambdas (deferred reads) so per-frame updates invalidate the draw without recomposing the modifier, matching the gyro source's behavior.

### Specular tuning

The `specular` parameter tunes the highlight with two values: `intensity` (brightness) and `sharpness` (focus). Build one with the `LiquidGlassSpecular(intensity = …, sharpness = …)` factory, or use `LiquidGlassDefaults.NoSpecular` to switch the highlight off. The older `Modifier.liquidGlassTuned` is deprecated.

## Authoring your own Mirage shader

*Extends: [Mirage](#mirage)*

Write the shader in Kotlin. The body runs once, when the shader is built, and records the shader. [Some Android versions](#platform-support-mirage) run only a part of the shaders, or none. The parameters are the properties of a `ShaderUniforms` class, so a change of a value never recompiles the shader:

```kotlin
class VignetteUniforms : ShaderUniforms() {
  val strength by uniform(0.6f)
}

val Vignette = MirageShader.imageFilter("vignette", ::VignetteUniforms) { content, xy ->
  val src = content.eval(xy)
  val fromCenter = length(xy / mirageResolution - 0.5f)
  val shade = 1f - strength * smoothstep(0.3f, 0.75f, fromCenter)
  half4(src.rgb * shade, src.a)
}
```

Apply it like any other shader: `Modifier.mirage { filter(Vignette) { strength(0.8f) } }`.

| Factory | Body | Use |
| --- | --- | --- |
| `MirageShader.imageFilter` | `{ content, xy -> … }` | Reads any part of the content with `content.eval(position)` |
| `MirageShader.colorFilter` | `{ src -> … }` | Changes the color of each pixel by itself |
| `MirageShader.generate` | `{ xy -> … }` | An overlay, which does not read the content |

A color filter can also run where its shader cannot: on Android 6 to 9, and on the node's own content on Android 10 to 12L. Pass a `colorMatrix` that gives the same colors, as `CloudyTextures.Duotone` does. It reads the current uniform values with `value`:

```kotlin
val Gray = MirageShader.colorFilter(
  name = "gray",
  uniformsFactory = ::GrayUniforms,
  colorMatrix = { ColorMatrix().apply { setToSaturation(1f - amount.value) } },
) { src ->
  half4(mix(src.rgb, half3(luma(src.rgb)), amount), src.a)
}
```

The matrix works on colors that are not multiplied by alpha. To match it on translucent pixels, multiply what the body adds to a color by `src.a`.

`content` exists only in an `imageFilter` body, so a color filter or an overlay that reads the content does not compile. Positions are in pixels. A body can also read `mirageResolution` and `mirageTime`.

A body that reads a few points out of a large area, such as a mosaic, hits and misses the strokes of a text, and its colors jump while the content scrolls. Pass `contentBlur` to blur the content first, so that each point stands for the area around it. The block returns a radius in dp on the same scale as `cloudy(radius)`, up to 920 px. It does not know the density of the screen, so keep the size that it depends on in dp too:

```kotlin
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

The blur costs GPU time in every frame that draws the filter again.

Colors are premultiplied by alpha. To make a pixel more transparent, scale all of it: `src * 0.5f`. To change only a part, make a new color with `copy`: `src.copy(rgb = src.rgb * tint.rgb)`. It does not multiply `rgb` by a new `a`.

Use `val … by shaderFunction(…)` for a function that the shader calls in more than one place. List the parameter types, and then the result type:

```kotlin
val ring by shaderFunction(Float2, Float1, Float1) { p, radius -> abs(length(p) - radius) }
```

The body cannot use a Kotlin `if` on a shader value, because the value is known only when the shader runs. Use one of these:

| To | Write |
| --- | --- |
| Choose between two values | `select(xy.x lessThan 10f, a, b)`, or `branch(…) { a } Else { b }` when a value is expensive |
| Choose between more values | `When { … then { a }; otherwise { b } }` |
| Run statements only for some pixels | `If(…) { … } Else { … }`, which change variables declared with `var c by local(…)` |
| Repeat statements a fixed number of times | A Kotlin `for`. An ordinary `var` can add up its results, unless the `for` is in a block of `If`, `branch`, `When` or `loop` |
| Repeat statements as often as a shader value says | `loop(count, maxIterations) { i -> … }`. The index also reads an array uniform: `weights[i]` |

For the same reason, compare with `equalTo` instead of `==` (`equalTo(a, b)` and `lessThan(a, b)` work too), and use a uniform itself instead of its `value`. The library throws a `MirageShaderException` for both mistakes, except that `==` goes unnoticed after the body has put shader values in a set or a map.

An `If` or a `loop` has to change a `local` from outside of it, or have a `guard`, and throws otherwise. An assignment to an ordinary Kotlin variable runs once, while the shader is recorded, whatever the condition is. It goes unnoticed in a block that also changes a `local` or has a `guard`, and in a `branch` or a `When`.

### Shader source text

Each factory also takes the source as a string, for a shader that you already have. AGSL and SkSL are the same text for most shaders, so one string is enough:

```kotlin
val Vignette = MirageShader.imageFilter("vignette", ::VignetteUniforms, agsl = VIGNETTE_SRC)

private const val VIGNETTE_SRC = """
half4 main(float2 xy) {
    half4 src = content.eval(xy);
    float2 uv = xy / mirageResolution;          // standard uniform, auto-declared when referenced
    float d = distance(uv, float2(0.5));
    float v = 1.0 - strength * smoothstep(0.3, 0.75, d);
    return half4(src.rgb * half(v), src.a);
}
"""
```

`content.eval` reads transparent outside the content on every platform. The edge itself fades over half a pixel to each side, so a position just outside it can still have some color. The parts that a parent clips away can read transparent too, so do not rely on their color. To repeat the color of the edge instead, limit the coordinates to the centers of the outermost pixels:

```glsl
half4 color = content.eval(clamp(p, float2(0.5), mirageResolution - 0.5));
```

In a Kotlin shader body, write `content.eval(clamp(p, float2(0.5f), mirageResolution - 0.5f))`.

A `colorFilter` source defines `half4 kernel(float2 p, half4 src)` instead of `main`. `MirageShader.raw` uses your source without any change, so you also declare the uniforms in it. The compiler declares the standard uniforms (`mirageResolution`, `mirageTime`, `mirageDensity`) only when the source uses them. It rejects derivative functions, preprocessor directives and `sk_FragCoord`, because no runtime shader has them.

## Mirage naming migration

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
| `color.rgb = …`, `color.a = …` in a body | `color = color.copy(rgb = …)`, `color.copy(a = …)` |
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

A body that you pass in a variable now needs its name. `MirageShader.imageFilter("name", ::Uniforms, body)` does not compile anymore, because `contentBlur` comes before the body: write `body = body`. A body in braces after the call stays as it is.

These changes in a shader body are not caught by the compiler:

- **A value keeps the color it was read with.** After `val old = pixel`, a later `pixel = …` no longer changes `old`. A shader that relied on the change draws another picture.
- **`If` and `loop` need an effect.** A block that neither writes to a `local` from outside it nor has a `guard` throws a `MirageShaderException`. It usually assigned to an ordinary Kotlin variable, which ignored the condition: declare the variable with `var c by local(…)`.
- **A value stays in its block and function.** A `shaderFunction` that uses `xy` or a `local` of the shader now throws with an explanation. Before, the shader failed to compile on the device. Pass the value as a parameter.

If one assignment reads the result of the one before it, such as `color.rgb = …` and then `color.a = color.rgb.r`, use two `copy` calls. A helper that changed its `Half4` argument now has to return the new color.

A helper that reads the content takes it as an argument:

```kotlin
fun shifted(content: ContentScope, xy: Float2): Half4 = content.eval(xy + float2(4f, 0f))
```

A mistake that the library detects in a shader throws a `MirageShaderException`, which is still an `IllegalArgumentException`. Its `code` tells what is wrong, and its `hint` how to fix it. Such a mistake in a Kotlin body throws where you create the shader. A source that uses a forbidden token, or `content` where there is none, throws later, when the shader is compiled for drawing. A syntax error in a source is reported by the platform, with its own exception. Android 12L and older skip the shader instead.

These mistakes in a shader body now throw it too: `==` between two shader values, the `value` of a uniform, a number that is NaN or infinite, a `loop` with fewer than 1 or more than 99,999 iterations, and a `guard` in a shader function that does not return a `Half4`.

A shader body also throws for mistakes that used to draw a wrong picture, or that failed only when the shader was drawn:

- **Uniforms of another object.** A body reads only the uniforms of its receiver. Those of another `ShaderUniforms` object, even one of the same class, were read as whichever uniform has the same position.
- **A division by the number 0**, in any component, such as `xy / float2(1f, 0f)`. Arithmetic on numbers counts too. Another divisor that turns out to be zero, such as `max(0f, 0f)`, is not checked.
- **`==` between two int uniforms.** It compared the Kotlin objects. Use `equalTo` on their `toFloat1()`.
- **Names that the shader languages cannot read:** a uniform or a `shaderFunction` with letters other than A to Z, a name in backticks with a space, `sk_FragCoord`, or two uniforms with one name. A private property of a superclass counts as well.
- **The names `_mirageContentSize` and `_mirageReadContent`,** which Cloudy uses on Android 13 and 14.

An array uniform now needs at least one element. An index outside of an array still throws an `IllegalArgumentException`, which is now a `MirageShaderException`.

In a shader body, `clamp` of a `Half1` now returns a `Half1` instead of a `Float1`. Write `float1(clamp(v, 0f, 1f))` where a `Float1` is needed.

On Android 10 to 14, `content.eval` used to repeat the color of the edge outside the content. It now reads transparent, as on Android 15 and the other platforms. A shader that moves or spreads the content can look different along the edges there. To keep the old picture, limit the coordinates as [shown above](#shader-source-text).

`MirageScope` is now a sealed interface. An app that implements it no longer compiles; call `Modifier.mirage` and use the scope of its block instead.

`UniformInt1` retains the scalar suffix and represents a signed integer. Read it in a body with `toFloat1()`. `Bool` represents a shader expression; the `Uniform` prefix is reserved for uniform handles. `lensCenter` and `lensSize` retain their names.

### Moving from MirageShaders

`MirageShaders` is gone. Only `Duotone` moved to the [Cloudy Shaders](#cloudy-shaders) package, and the core library has no ready-made shaders any more. Shaders of your own that extend `ShaderUniforms` or `MirageLensUniforms` need no new dependency.

| Before | Now |
| --- | --- |
| `MirageShaders.Duotone`, `DuotoneUniforms` | `CloudyTextures.Duotone` and `DuotoneUniforms` in `com.skydoves.cloudy.shaders` |
| `MirageShaders.ThinFilm`, `Chromatic` | Removed: copy the [ThinFilm example](https://github.com/skydoves/Cloudy/blob/main/docs/src/wasmJsMain/kotlin/docs/example/ThinFilm.kt) into your app |
| `MirageShaders.OilSlick`, `SoapBubble`, `MetallicFoil`, `Pearl` | Removed: the same example, with the values below |
| `MirageShaders.Specular` | Removed: use `Modifier.liquidGlass` with a `LiquidGlassSpecular`. The picture is not the same |
| `MirageShaders.Foil` | Removed, with no replacement |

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

## Migrating to 1.0

> **Not released yet:** the 1.0 names arrive in the next version. `1.0.0-alpha01` still uses the 0.7.x names.

Lengths are now in `Dp`, so an effect looks the same on every screen density, and `Modifier.liquidGlass` uses the usual graphics terms. `Modifier.sky`, `Modifier.cloudy` and `Modifier.liquidGlass` are no longer `@Composable`, except for the deprecated pixel versions.

### Lengths in Dp

| 0.7.x | 1.0 | Old form |
| --- | --- | --- |
| `cloudy(radius = 20)`, `cloudy(sky, radius = 20)` | `radius = 8.dp` | Deprecated |
| `CloudyDefaults.BACKGROUND_RADIUS` | `CloudyDefaults.BackgroundBlurRadius` | Deprecated |
| `liquidGlass(lensSize = Size(350f, 350f), cornerRadius = 50f)` | `lensSize = DpSize(130.dp, 130.dp)`, `cornerRadius = 20.dp` | Deprecated |
| `LiquidGlassDefaults.LENS_SIZE`, `CORNER_RADIUS` | `LensSize`, `CornerRadius` | Deprecated |

Calls with pixel values still compile, with a deprecation warning. One exception is a call that passes a current argument, such as `rimWidth` or `specular`, together with a pixel `cornerRadius` or `rimWidth` but without `lensSize`. Convert its lengths to `Dp`.

To keep the exact size, convert the pixel value with the density: `with(LocalDensity.current) { 350f.toDp() }`. `lensCenter` is still in pixels, like pointer positions.

A call that passes no length now takes the `Dp` default. The defaults match the old pixel values at a density of about 2.6, so the effect is smaller in pixels on a lower density, such as a desktop at 1x, and larger on a higher one.

### Blur on Android 11 and lower

| 0.7.x | 1.0 | Old form |
| --- | --- | --- |
| `cloudy(sky, cpuBlurEnabled = true)` | `cloudy(sky, fallback = BlurFallback.CpuBlur)` | Deprecated together with the pixel `radius`; without a `radius`, replace it |
| `cloudy(sky, cpuBlurEnabled = false)` | `cloudy(sky, fallback = BlurFallback.ColorOverlay())`, the default | Same as above |
| `CloudyDefaults.CPP_BLUR_ENABLED` | `BlurFallback.ColorOverlay()` | Deprecated |

To choose the color on those devices, pass it: `BlurFallback.ColorOverlay(color)` draws `color` instead of `tint`.

### Liquid glass names

The refraction and specular renames do not change the rendering of a call that also passes its lengths. A call without `lensSize` or `cornerRadius` moves from the pixel defaults of the old names to the `Dp` defaults of the new ones, so its lens changes size. To keep the size, convert 350 and 50 pixels to `Dp` and pass them.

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

- The default is about as wide as before on Android 23–32. On the other platforms the rim is narrower than before (1.5.dp instead of a fixed 12 pixels), which is a slight difference. Pass 12 pixels converted to `Dp` for the previous look.
- `edge = 0f` also removed the whole highlight. Use `rimWidth = 0.dp` with `specular = LiquidGlassDefaults.NoSpecular` for that.
- On Android 23–32 the stroke opacity is now fixed at 10%. It used to grow with `edge`.

Calls that use the 0.7.x argument names still compile, with a deprecation warning. `edge` is multiplied by 20 for you, and `edge = 0f` still removes the whole highlight. Two kinds of call need a manual change:

- **`edge` passed by position**, when `glow` is not passed: the value is now read as `rimWidth`, in pixels. This is the tenth argument, after `tint`. The deprecation warning is about the change to `Dp`; it does not find these calls for you. Multiply it by 20, and for 0 also pass `specular = LiquidGlassDefaults.NoSpecular`.
- **Old and new names in one call**, such as `refraction` with `specular`: this does not compile. Rename all the arguments of the call.

### Compiled libraries

A library compiled against 0.7.x that calls `liquidGlass` keeps working without a rebuild. One that calls `sky` or `cloudy` must be rebuilt, because these functions are no longer `@Composable`.

`LiquidGlassShaderSource` is deprecated, because it is the source that the library runs and not an API. Its text can change, but it keeps its uniform names (`refraction`, `curve`, `specStrength`, `specPower`). To change the glass, copy the source into your own project.

## Blur effect with network images

*Extends: [Self blur](#self-blur)*

You can easily implement blur effect with [Landscapist](https://github.com/skydoves/landscapist), which is a Jetpack Compose image loading library that fetches and displays network images with Glide, Coil, and Fresco. For more information, see the [Transformation](https://github.com/skydoves/landscapist#transformation) section.

---

## Find this repository useful? :heart:
Support it by joining __[stargazers](https://github.com/skydoves/cloudy/stargazers)__ for this repository. :star: <br>
Also, __[follow me](https://github.com/skydoves)__ on GitHub for my next creations! 🤩

## Acknowledgements

The liquid glass shader implementation was inspired by [FletchMcKee/liquid](https://github.com/FletchMcKee/liquid).

## License
```xml
Designed and developed by 2022 skydoves (Jaewoong Eum)

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

   http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
