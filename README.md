<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="screenshots/logo_dark.svg">
    <img src="screenshots/logo_light.svg" width="360" alt="Cloudy">
  </picture>
</h1>

<p align="center">
  <a href="https://opensource.org/licenses/Apache-2.0"><img alt="License" src="https://img.shields.io/badge/License-Apache%202.0-blue.svg"></a>
  <a href="https://central.sonatype.com/artifact/com.github.skydoves/cloudy"><img alt="Maven Central" src="https://img.shields.io/maven-central/v/com.github.skydoves/cloudy.svg?label=Maven%20Central"></a>
  <a href="https://android-arsenal.com/api?level=23"><img alt="API" src="https://img.shields.io/badge/API-23%2B-brightgreen.svg?style=flat"></a>
  <a href="https://github.com/skydoves/cloudy/actions/workflows/android.yml"><img alt="Build Status" src="https://github.com/skydoves/cloudy/actions/workflows/android.yml/badge.svg"></a>
  <a href="https://androidweekly.net/issues/issue-545"><img alt="Android Weekly" src="https://skydoves.github.io/badges/android-weekly.svg"></a>
  <a href="https://github.com/skydoves"><img alt="Profile" src="https://skydoves.github.io/badges/skydoves.svg"></a>
</p>

<p align="center">
  Blur, liquid glass and shaders for Jetpack Compose and Compose Multiplatform.<br>
  Cloudy runs on Android, iOS, macOS, desktop JVM and the web (Wasm). See the <a href="https://skydoves.github.io/Cloudy/">documentation</a> for more.
</p>

<p align="center">
  <picture>
    <source media="(prefers-reduced-motion: reduce)" srcset="preview/cloudy.jpg">
    <img width="80%" src="preview/cloudy.webp" alt="A swipe clears frost to reveal a palace. Focus shifts between lanterns and the harbor. A glass bubble bends the temple arches as it moves.">
  </picture>
</p>

Choose Cloudy when you need both content and backdrop blur, or want to combine a frosted surface with liquid glass, textures or custom shaders. A card can blur the photo behind it while its text stays sharp.

## Index

- [Install Cloudy with Gradle](#install-cloudy-with-gradle)
- [Which blur should I use?](#which-blur-should-i-use)
- [Blur the background behind a card](#blur-the-background-behind-a-card)
- [Platform support](#platform-support-in-100)
- [Liquid glass](#add-a-liquid-glass-lens) and [textures](#add-a-reeded-glass-texture)
- [Guides](#blur-glass-and-shader-api-guides) and [migration](#migrate-from-07x-or-100-alpha01)

<a name="download"></a>

## Install Cloudy with Gradle

> **Release preview.** These examples target 1.0.0. The upgrade path goes directly from 1.0.0-alpha01 to 1.0.0. The 1.0.0 artifacts are not on Maven Central yet. Until the 1.0.0 documentation goes live, the guide links below may be unavailable or show an older version. To build an app today, use the [stable 0.7.1 instructions](https://github.com/skydoves/Cloudy/blob/0.7.1/README.md).

After release, enable Maven Central in your Compose project and add this line to `commonMain.dependencies` for multiplatform or `dependencies` for Android in `build.gradle.kts`:

```kotlin
implementation("com.github.skydoves:cloudy:1.0.0")
```

The examples use Compose Foundation, Kotlin 2.4.0 and Compose Multiplatform 1.11.1. Check the [Kotlin, Compose and platform requirements](https://skydoves.github.io/Cloudy/start/quick-start/#requirements) before upgrading. [Check published versions on Maven Central](https://repo.maven.apache.org/maven2/com/github/skydoves/cloudy/).

For Android, we recommend Android Gradle Plugin (AGP) 9.1.0. If you use AGP 8.6.0, replace its bundled D8 and R8 with version 9.1.31 of both tools.

### AI coding agents

An [agent skill](skills/cloudy) teaches Claude Code, Codex, Cursor and other agents the current API, the limits of each Android version, and the migration from older versions. Add it to your project:

```bash
npx skills add skydoves/cloudy
```

<a name="self-blur"></a>
<a name="observing-blurring-status"></a>
<a name="blur-effect-with-network-images"></a>

## Which blur should I use?

- **Content blur** softens the composable itself. Put `Modifier.cloudy(radius = 10.dp)` on an image to obscure it. On a container it also blurs the children.
- **Backdrop blur** softens what shows through a card or toolbar. Mark the background with `Modifier.sky(sky)` and pass the same `sky` to the overlay. Keep its fill translucent so the blur shows through.

<a name="backdrop-blur"></a>

<a name="first-example"></a>

## Blur the background behind a card

Paste this into a Kotlin file and call `FrostedCard()` from a composable. The boundary between orange and blue should soften only under the label. The text stays sharp.

```kotlin
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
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
fun FrostedCard() {
    val sky = rememberSky()
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(260.dp, 140.dp)
                .sky(sky)
                .background(Color(0xFF83CBFF))
        ) {
            Box(
                Modifier.size(130.dp, 140.dp)
                    .background(Color(0xFFFF977A))
            )
        }
        BasicText(
            text = "Frosted card",
            modifier = Modifier.cloudy(
                sky = sky,
                radius = 10.dp,
                shape = RoundedCornerShape(16.dp),
                tint = Color.White.copy(alpha = 0.45f),
                fallback = BlurFallback.CpuBlur,
            ).padding(20.dp),
        )
    }
}
```

<a name="requirements"></a>
<a name="platform-support-self-blur"></a>
<a name="platform-behavior-background-blur"></a>
<a name="platform-support-liquid-glass"></a>
<a name="platform-support-mirage"></a>

## Platform support in 1.0.0

- **Android 6–11 (API 23–30)** uses CPU blur for content. Backdrop blur draws a color overlay by default. The example opts into CPU blur with `fallback = BlurFallback.CpuBlur`, which costs more processing time.
- **Android 12 and later (API 31+)** uses GPU blur. Progressive backdrop blur works on the GPU and on the optional CPU blur path. A color overlay ignores the gradient.
- **Liquid glass on Android** refracts content from API 33. On API 23–32 the lens keeps its zoom, tint and rim without refraction.
- **iOS 15+ and macOS 12+ (arm64), desktop JVM 11+ and web (Wasm GC)** use Skia for blur and glass effects.

<a name="liquid-glass"></a>
<a name="motion-driven-light-sources"></a>

## Add a liquid glass lens

<p align="center">
  <picture>
    <source media="(prefers-reduced-motion: reduce)" srcset="screenshots/liquidglass.jpg">
    <img width="60%" src="screenshots/liquidglass.gif" alt="A liquid glass lens moves over the background on iOS and Android.">
  </picture>
</p>

Pass `glassLens()` as the modifier of an image. The lens center is 120 pixels from the left and 80 pixels from the top of the image.

```kotlin
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.skydoves.cloudy.liquidGlass

fun glassLens(): Modifier =
    Modifier.liquidGlass(lensCenter = Offset(120f, 80f))
```

<a name="textures"></a>
<a name="cloudy-shaders"></a>

## Add a reeded glass texture

For the experimental [texture gallery](https://skydoves.github.io/Cloudy/effects/texture-gallery/), add the matching package alongside Cloudy. The blur and lens examples only need the core library.

```kotlin
implementation("com.github.skydoves:cloudy-shaders:1.0.0")
```

In `FrostedCard`, replace the `Modifier.cloudy(...)` call with `reededGlass(sky)` and keep the padding. Put this helper in a separate file. On Android 6–9 it draws a white panel. On Android 10–12L the panel can appear white for a few frames before the texture loads.

```kotlin
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.shaders.CloudyTextures

@OptIn(ExperimentalMirage::class)
fun reededGlass(sky: Sky): Modifier = Modifier.cloudy(
    sky = sky,
    texture = CloudyTextures.Reeded { ribWidth(24.dp) },
    shape = RoundedCornerShape(16.dp),
    fallback = Color.White,
)
```

<a name="mirage"></a>
<a name="authoring-your-own-mirage-shader"></a>
<a name="shader-source-text"></a>
<a name="progressive-gradient-blur"></a>
<a name="refreshing-the-blur"></a>

<a name="documentation"></a>

## Blur, glass and shader API guides

- [View six shader landscapes](https://skydoves.github.io/Cloudy/shaders/landscapes/) · [Source code](docs-examples/src/wasmJsMain/kotlin/landscapes)
- [Content blur](https://skydoves.github.io/Cloudy/effects/content-blur/) and [state callbacks](https://skydoves.github.io/Cloudy/effects/content-blur/#follow-the-state)
- Backdrop blur with [shapes](https://skydoves.github.io/Cloudy/effects/backdrop-blur/#shape), [gradients](https://skydoves.github.io/Cloudy/effects/backdrop-blur/#fade-the-blur-out) and [manual refresh](https://skydoves.github.io/Cloudy/effects/backdrop-blur/#refresh-the-blur)
- [Liquid glass parameters](https://skydoves.github.io/Cloudy/effects/liquid-glass/#parameters) · [Shader effects with Mirage](https://skydoves.github.io/Cloudy/shaders/mirage/) · [Write a custom shader](https://skydoves.github.io/Cloudy/shaders/first-shader/)
- [Platform limits](https://skydoves.github.io/Cloudy/reference/platforms/)

<a name="migrating-to-10"></a>
<a name="mirage-naming-migration"></a>
<a name="moving-from-mirageshaders"></a>

## Migrate from 0.7.x or 1.0.0-alpha01

- Use `Dp` for blur radii and lens dimensions. The old integer blur radius was in pixels. To preserve a pixel radius, use `with(LocalDensity.current) { 24f.toDp() }` in a composable. The lens center still uses pixels.
- For backdrop blur on Android 11 and earlier, replace `cpuBlurEnabled = true` with `fallback = BlurFallback.CpuBlur`. The default is `BlurFallback.ColorOverlay()`.
- The preset object was `MirageOptics` in 0.7.x and `MirageShaders` in alpha01. It is gone in 1.0.0. Only `Duotone` moved to `CloudyTextures`.
- Update and rebuild libraries that call `sky`, `cloudy` or `mirage`, or use `CloudyState.Nothing` or `CloudyState.Success.Scrim`. Then rebuild the app against those libraries. Follow the guide for [0.7.1](https://skydoves.github.io/Cloudy/reference/migrate/) or [1.0.0-alpha01](https://skydoves.github.io/Cloudy/reference/migrate-alpha01/).

## Acknowledgements

[Cloudy contributors](https://github.com/skydoves/Cloudy/graphs/contributors) · [Jaewoong Eum (skydoves)](https://github.com/skydoves)

The liquid glass shader was inspired by [FletchMcKee/liquid](https://github.com/FletchMcKee/liquid).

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
