---
title: Texture gallery
symbol: CloudyTextures
summary: Ready-made textures for a panel over a moving background, from reeded glass to a duotone.
section: Effects
order: 5
status: experimental
---

`CloudyTextures` has four looks for a panel that lies over a photo, a video or any other moving background. Each one is a [texture](texture.md), so it goes into `Modifier.cloudy(sky, texture)`. That page explains the `tint`, the `shape` and the `fallback`.

They are in a package of their own. Always use the same version of both:

```kotlin gradle
implementation("com.github.skydoves:cloudy:{{version}}")
implementation("com.github.skydoves:cloudy-shaders:{{version}}")
```

```kotlin
Modifier.cloudy(
  sky = sky,
  texture = CloudyTextures.Reeded { ribWidth(24.dp) },
  tint = Color.Black.copy(alpha = 0.4f),
  shape = RoundedCornerShape(24.dp),
)
```

Lengths are in `dp`. Every texture has an `amount` from `0`, the plain background, to `1`, so an animation can fade it in.

## Reeded glass

A row of glass ribs splits the background into stripes. It is also called fluted or ribbed glass.

::example[Reeded]

[Build a reeded panel](../shaders/texture-recipes.md) with a gradient and no image assets.

| Parameter | Default | Description |
| --- | --- | --- |
| `ribWidth` | `24.dp` | Width of one rib |
| `angle` | `0f` | How far the ribs are turned clockwise, in degrees. At `0` they are vertical |
| `refraction` | `1.6f` | How far a rib shifts the background at its edges, in rib widths |
| `softness` | `12.dp` | How far the background is spread within a rib |
| `shading` | `0.35f` | Strength of the dark groove and the bright line of each rib |
| `amount` | `1f` | Strength of the whole texture |

## Frosted glass

Sand-blasted glass: a blur that keeps a fine grain.

::example[Frosted]

| Parameter | Default | Description |
| --- | --- | --- |
| `softness` | `24.dp` | How far the background is spread |
| `amount` | `1f` | Strength of the whole texture |

## Mosaic

Flat cells tell that something is there without showing it.

::example[Mosaic]

| Parameter | Default | Description |
| --- | --- | --- |
| `cellSize` | `24.dp` | Width and height of a cell. Text stays readable when the cells are smaller than its letters |
| `amount` | `1f` | Strength of the whole texture. Below `1` the background shows through |

> **This is not a security feature.** Text under a mosaic can be recovered. Do not put anything on the screen that its viewer may not see: show a placeholder instead.

- **Keep the `fallback` opaque**, as it is by default. It covers the background in every frame that cannot draw the mosaic.
- **Keep `amount` at `1`** where the background has to stay covered. On Android 10 to 12L the background still shows for a moment after `amount` rises to `1`.
- **Use it in `cloudy(sky, texture)`.** A `mirage(sky)` of your own does not cover the background by itself.
- **Make the cells larger than a line of the text behind them.** Smaller cells still change their color a lot while the text scrolls fast.
- **It costs more than the others while the background moves**, because it blurs the background first to keep the cells steady. On an Android 14 emulator that takes about half as much GPU time again. No real device has been measured. It costs nothing while the background stands still.

## Duotone

Two colors replace all others: dark parts take one, and bright parts the other. Any photo fits the colors of a brand that way.

::example[Duotone]

| Parameter | Default | Description |
| --- | --- | --- |
| `shadow` | `Color(0xFF1B1B3A)` | The color that black turns into |
| `highlight` | `Color(0xFFFFE8C7)` | The color that white turns into |
| `amount` | `1f` | Strength of the whole texture |

## Combine effects

The effects of a modifier also change what is inside its composable. So the glass is a layer of its own here, behind the text. In your app, put your own content in the place of `Covers` and `PlayerBar`.

### Liquid glass over reeded glass

The lens bends the ribs along the edge of the panel.

::example[ReededGlass]

### Reeded glass over a blur

The blur makes the background smooth before the ribs split it, so the ribs need no `softness` of their own.

::example[ReededBlur]

## Platform support

iOS, macOS, desktop and the web draw everything on this page in full. Android depends on the version:

| Android | Reeded, Frosted, Mosaic | Duotone | Liquid glass over reeded glass | Reeded glass over a blur |
| --- | --- | --- | --- | --- |
| 13 (API 33) and newer | Full effect | Full effect | Full effect | Full effect |
| 10 to 12L (API 29–32) | Full effect. `fallback` for a few frames when the panel appears or changes its size | Full effect | Reeded glass. The lens does not refract | Only the [backdrop blur](backdrop-blur.md#older-android-devices) |
| 6 to 9 (API 23–28) | `fallback`, a plain color | Full effect | `fallback`, a plain color | Only the [backdrop blur](backdrop-blur.md#older-android-devices) |
