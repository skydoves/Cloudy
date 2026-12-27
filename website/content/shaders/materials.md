---
title: Ready-made shaders
symbol: CloudyShaders
summary: Reeded glass, frosted glass, a mosaic and a duotone for panels over a moving background.
section: Shaders
order: 2
status: experimental
---

`cloudy-shaders` is a separate package of materials for panels that lie over a photo, a video or any other moving backdrop. Always use the same version of both packages:

```kotlin gradle
implementation("com.github.skydoves:cloudy:{{version}}")
implementation("com.github.skydoves:cloudy-shaders:{{version}}")
```

`Modifier.skyMaterial` makes a panel out of one of the materials in `CloudyShaders`:

```kotlin
Box(
  Modifier.skyMaterial(
    sky = sky,
    material = CloudyShaders.Reeded,
    shape = RoundedCornerShape(24.dp),
    scrim = Color.Black.copy(alpha = 0.4f),
  ) {
    ribWidth(24.dp)
  },
) {
  Text("Now playing", color = Color.White)
}
```

| Material | Look | Parameters |
|----------|------|------------|
| `Reeded` | Reeded glass, also called fluted glass: ribs that split the backdrop into stripes | `ribWidth`, `angle`, `refraction`, `softness`, `shading`, `amount` |
| `Frosted` | Sand-blasted glass: a blur that keeps a fine grain | `softness`, `amount` |
| `Mosaic` | Flat cells that tell that something is there without showing it | `cellSize`, `amount` |
| `Duotone` | Two colors in place of all others, so any photo fits the colors of a brand | `shadow`, `highlight`, `amount` |

Lengths are in dp. `amount` goes from `0`, the plain backdrop, to `1`, and suits an animation that fades the material in.

> **`Mosaic` is not a security feature.** Text under a mosaic can be recovered. Do not put anything on the screen that its viewer may not see: show a placeholder instead.

A material draws on Android 10 and above, iOS, macOS, desktop and the web. Where it cannot draw, the panel shows the `fallback` color, which is an opaque `scrim` unless you set another one. That is the case on Android 6 to 9, except for `Duotone`, which also draws there. On Android 10 to 12L it lasts a few frames, when the panel appears or changes its size.

Each material is a single filter, so you can also use it in a pipeline of your own with `mirage(sky) { filter(CloudyShaders.Reeded) }`. That shows the plain backdrop where the material cannot draw, unless you pass a `fallback`. It also shows the backdrop through the transparent parts of the sky, for example when a parent of the `Modifier.sky` paints the background. For `Mosaic`, use `skyMaterial`, which covers both, or paint an opaque background inside the `Modifier.sky`. Stacking it with other effects needs Android 13 or above, iOS, macOS, desktop or the web.
