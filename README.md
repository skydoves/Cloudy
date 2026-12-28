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
Blur, liquid glass and shader effects for Compose Multiplatform.<br>
Android, iOS, macOS, desktop and web.
</p>

<p align="center">
  <a href="https://skydoves.github.io/Cloudy/"><b>Documentation and live examples</b></a>
</p><br>

<p align="center">
<img src="preview/gif0.gif" width="200" alt="Blur changing over a grid of posters"/>
<img src="preview/img1.png" width="200" alt="A grid of blurred posters"/>
<img src="preview/img2.png" width="200" alt="A blurred poster with its description"/>
</p>

<p align="center">
<img src="screenshots/liquidglass.gif" width="608" alt="The liquid glass demo on iOS and Android"/>
</p>

## Download

[![Maven Central](https://img.shields.io/maven-central/v/com.github.skydoves/cloudy.svg?label=Maven%20Central)](https://search.maven.org/search?q=g:%22com.github.skydoves%22%20AND%20a:%22cloudy%22)

Add Cloudy to `commonMain` of a Kotlin Multiplatform module, or to `dependencies` of an Android module:

```kotlin
implementation("com.github.skydoves:cloudy:1.0.0-alpha02")
```

The ready-made [textures](https://skydoves.github.io/Cloudy/effects/texture-gallery/) are in a package of their own, `com.github.skydoves:cloudy-shaders`. Use the same version of both.

<a name="requirements"></a>Cloudy needs Kotlin 2.4.0 and Compose Multiplatform 1.11.1 or newer. See [Requirements](https://skydoves.github.io/Cloudy/start/quick-start/#requirements) for each platform.

## First example

A frosted card over a picture. Mark the background with `Modifier.sky(sky)`, and give the same `sky` to the card:

```kotlin
val sky = rememberSky()

Box {
  Image(
    painter = painterResource(Res.drawable.background),
    contentDescription = null,
    modifier = Modifier
      .fillMaxSize()
      .sky(sky),
  )

  Card(
    modifier = Modifier
      .align(Alignment.Center)
      .cloudy(sky = sky, radius = 10.dp),
    // An opaque card would hide the blur, which is behind its content
    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
  ) {
    Text("Frosted card")
  }
}
```

## Documentation

| Effect | What it does |
| --- | --- |
| <a name="self-blur"></a><a name="observing-blurring-status"></a><a name="platform-support-self-blur"></a><a name="blur-effect-with-network-images"></a>[Content blur](https://skydoves.github.io/Cloudy/effects/content-blur/) | Blur what a composable draws, with `Modifier.cloudy(radius = …)` |
| <a name="backdrop-blur"></a><a name="progressive-gradient-blur"></a><a name="refreshing-the-blur"></a><a name="platform-behavior-background-blur"></a>[Backdrop blur](https://skydoves.github.io/Cloudy/effects/backdrop-blur/) | Blur what is behind a composable, with `Modifier.cloudy(sky = …)` |
| <a name="liquid-glass"></a><a name="platform-support-liquid-glass"></a><a name="motion-driven-light-sources"></a>[Liquid glass](https://skydoves.github.io/Cloudy/effects/liquid-glass/) | Bend what a composable draws through a glass lens, with `Modifier.liquidGlass(…)` |
| <a name="textures"></a><a name="cloudy-shaders"></a>[Textures](https://skydoves.github.io/Cloudy/effects/texture/) | Draw what is behind a composable as reeded glass, a mosaic or a look of your own, with `Modifier.cloudy(sky, texture = …)`. The [texture gallery](https://skydoves.github.io/Cloudy/effects/texture-gallery/) shows the ready-made ones |
| <a name="mirage"></a><a name="platform-support-mirage"></a><a name="authoring-your-own-mirage-shader"></a><a name="shader-source-text"></a>[Shaders](https://skydoves.github.io/Cloudy/shaders/mirage/) | Draw a composable, or what is behind it, with shaders that you write in Kotlin, with `Modifier.mirage { }` |

- [Quick start](https://skydoves.github.io/Cloudy/start/quick-start/) and [Which effect?](https://skydoves.github.io/Cloudy/start/choose/)
- [Platform support](https://skydoves.github.io/Cloudy/reference/platforms/): what older Android versions draw
- <a name="migrating-to-10"></a><a name="mirage-naming-migration"></a><a name="moving-from-mirageshaders"></a>Migrate from [0.7.x](https://skydoves.github.io/Cloudy/reference/migrate/) or from [1.0.0-alpha01](https://skydoves.github.io/Cloudy/reference/migrate-alpha01/)

For an earlier version, read the README of its [tag](https://github.com/skydoves/Cloudy/tags). The one of `1.0.0-alpha01` still says `MirageOptics` and `Optic` for `MirageShaders` and `MirageShader`.

## Acknowledgements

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
