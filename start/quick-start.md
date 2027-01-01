# Quick start

> Add Cloudy to a project and put a frosted card over a picture.

Page: https://skydoves.github.io/Cloudy/start/quick-start/

## Add the dependency

Enable Maven Central in your project to resolve `com.github.skydoves:cloudy`.

In a Kotlin Multiplatform module, add it to `commonMain` in `build.gradle.kts`:

```kotlin gradle
kotlin {
  sourceSets {
    commonMain.dependencies {
      implementation("com.github.skydoves:cloudy:1.0.0")
    }
  }
}
```

In an Android module, add it to `dependencies`:

```kotlin gradle
dependencies {
  implementation("com.github.skydoves:cloudy:1.0.0")
}
```

With a version catalog, add these lines to `libs.versions.toml`, then use `implementation(libs.cloudy)` in either place:

```toml
[versions]
cloudy = "1.0.0"

[libraries]
cloudy = { module = "com.github.skydoves:cloudy", version.ref = "cloudy" }
```

## Requirements

| Target | Needs |
| --- | --- |
| All | Kotlin 2.4.0 or newer, Compose Multiplatform 1.11.1 or newer |
| Android | `minSdk` 23, `compileSdk` 35 or newer |
| iOS | iOS 15 or newer, arm64 |
| macOS | macOS 12 or newer, Apple silicon |
| Desktop | JVM 11 or newer |
| Web | A browser with WebAssembly garbage collection |

For Android, we recommend Android Gradle Plugin (AGP) 9.1.0. If you use AGP 8.6.0, replace its bundled D8 and R8 with version 9.1.31 of both tools.

Upgrading to 1.0.0? Follow the guide for [0.7.1](https://skydoves.github.io/Cloudy/reference/migrate.md) or [1.0.0-alpha01](https://skydoves.github.io/Cloudy/reference/migrate-alpha01.md) before rebuilding your app.

## Blur a composable

`Modifier.cloudy()` blurs the content of the composable it is on:

```kotlin
Box(
  modifier = Modifier
    .size(200.dp)
    .cloudy(radius = 6.dp),
) {
  Image(
    painter = painterResource(Res.drawable.image),
    contentDescription = null,
  )
}
```

## Blur what is behind it

For a frosted card, mark the background with `Modifier.sky(sky)`, and give the same `sky` to `Modifier.cloudy` on the card:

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

Next, read [Which effect?](https://skydoves.github.io/Cloudy/start/choose.md) to see all four effects side by side.
