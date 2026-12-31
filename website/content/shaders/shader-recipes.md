---
title: Shader recipes
summary: Isolate the sky and the glow of the sun from Wheat at sunset.
section: Shaders
order: 6
status: experimental
---

Open [Wheat at sunset](landscapes.md#WheatAtSunset) at full size and watch the sun drift automatically. The scene stays still if you prefer reduced motion. This smaller shader keeps the sky gradient and distance calculation. It leaves out the wheat, clouds and wind.

## Draw the sky

Use the [Cloudy dependency](getting-started.md#set-up-compose) alone. This overlay runs on Android 13 and newer, iOS, macOS, desktop and web.

1. Divide both coordinates by the height. The panel now runs from 0 to `wide` horizontally and from 0 to 1 vertically.
2. Position the sun at `sunX * wide` and 35% of the height. Measure each pixel’s distance from that point with `length`.
3. Use `smoothstep` to blend the dark sky into orange. Mix in pale yellow with `glow`. Its weight starts at 1 at the sun and falls with distance.

::example[SunsetGlow]

Call `SunsetSky()` inside a sized `Box`. The example fills that box. Move the **Sun x** slider from `0.75f` to `0.25f`. The brightest point moves from three quarters of the width to one quarter at the same height.

## Read the full shader

In [WheatAtSunset.kt](https://github.com/skydoves/Cloudy/blob/5db42ad2d3b283475f1c62f05eb92a8c8cc755b3/docs-examples/src/wasmJsMain/kotlin/landscapes/WheatAtSunset.kt), find `val at` and `val glow`. The [gallery](landscapes.md) calculates both coordinates of `scene.finger` from elapsed time. The shader uses that position to light the clouds.

Continue to the [Language reference](language.md) for functions, branches and loops.
