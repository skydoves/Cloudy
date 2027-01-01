# Getting started

> Paint a Compose Box red with a Kotlin shader.

Status: experimental  
Page: https://skydoves.github.io/Cloudy/shaders/getting-started/

A shader chooses a color for each pixel. Start with the same color everywhere. Then use the pixel position, a value from your app and finally a clock.

## Set up Compose

Follow [Quick start](https://skydoves.github.io/Cloudy/start/quick-start.md#requirements) for the project requirements. Add Cloudy to your Android dependencies or to `commonMain.dependencies`.

```kotlin gradle
implementation("com.github.skydoves:cloudy:1.0.0")
```

This covers the Kotlin shader DSL and `Modifier.mirage`. The [ready-made textures](https://skydoves.github.io/Cloudy/effects/texture-gallery.md) also need `cloudy-shaders` at the same version. Both paths require `@OptIn(ExperimentalMirage::class)`.

Run the overlay lessons on Android 13 (API 33) or newer, iOS, macOS, desktop or web. Older Android versions skip overlays, so an empty box stays empty. See [platform support](https://skydoves.github.io/Cloudy/shaders/mirage.md#platform-support) for filters.

## Paint one color

Import `Box` and `size` from `androidx.compose.foundation.layout`, `Composable` from `androidx.compose.runtime`, `Modifier` from `androidx.compose.ui` and `dp` from `androidx.compose.ui.unit`. Import `ExperimentalMirage` and `mirage` from `com.skydoves.cloudy`.

```kotlin
@OptIn(ExperimentalMirage::class)
@Composable
fun Swatch() {
  Box(
    Modifier.size(240.dp, 160.dp).mirage {
      overlay { half4(1f, 0f, 0f, 1f) }
    },
  )
}
```

Call `Swatch()` from a composable. The size gives the shader a rectangle to paint. Kotlin records the calculation in `overlay`. The GPU evaluates it for each pixel.

The four channels are red, green, blue and alpha. Change the third value to `1f`. Red and blue together make magenta.

## Choose what to draw

An overlay draws over your composable. An opaque overlay covers its contents. To change existing pixels, try the [vignette and dots](https://skydoves.github.io/Cloudy/shaders/first-shader.md). To work on the background behind a panel, use a [captured background](https://skydoves.github.io/Cloudy/shaders/mirage.md#over-the-background).

Next, turn the swatch into a gradient in [Coordinates & Colors](https://skydoves.github.io/Cloudy/shaders/coordinates-and-colors.md).
