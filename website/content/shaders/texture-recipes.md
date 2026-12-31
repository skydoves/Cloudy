---
title: Texture recipes
summary: Place a pane of reeded glass over a gradient and change the width of its ribs.
section: Shaders
order: 5
status: experimental
---

The [Reeded glass gallery example](../effects/texture-gallery.md#reeded-glass) bends a moving row of covers. This version uses a Compose gradient so you can run it without images.

## Add the ready-made textures

Use the same version of both libraries in your [Compose project](../start/quick-start.md#add-the-dependency).

```kotlin gradle
implementation("com.github.skydoves:cloudy:{{version}}")
implementation("com.github.skydoves:cloudy-shaders:{{version}}")
```

## Build the panel

1. Create a `Sky` with `rememberSky()`. Both layers need the same instance.
2. Place `sky(sky)` before `background(paint)` so the capture includes the gradient.
3. Draw a smaller sibling above it. Pass the capture and `CloudyTextures.Reeded` to `cloudy`. The panel leaves a border of untouched color for comparison.

::example[ReededPanel]

Call `GlassPanel()` inside a sized `Box`. The example fills that box. Change **Rib width** from `24.dp` to `48.dp`. Across the 240 dp panel you should see about five ribs instead of ten.

## Take it back to the gallery

Replace the gradient layer with your image and put `Modifier.sky(sky)` on it. Try [angle and refraction](../effects/texture-gallery.md#reeded-glass) on the moving covers.

On Android 10 to 12L, a [fallback color](../effects/texture.md#when-a-texture-cannot-be-drawn) can appear while the first result loads. On Android 6 to 9 it remains visible. [Duotone](../effects/texture-gallery.md#duotone) works there through a color matrix.

Next, draw light directly in [Shader recipes](shader-recipes.md).
