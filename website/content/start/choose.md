---
title: Which effect?
summary: Cloudy has five effects. Pick one by what it should change.
section: Start
order: 2
---

Cloudy is a library of surface effects for Compose Multiplatform. It draws them on the GPU, with a fallback for older Android devices. It started as a backport of Compose blur, and now also has liquid glass and shaders.

| You want to | Use | Page |
| --- | --- | --- |
| Blur a composable's own content | `Modifier.cloudy(radius = …)` | [Content blur](../effects/content-blur.md) |
| Blur what is behind a composable, for frosted glass | `Modifier.cloudy(sky = …)` | [Backdrop blur](../effects/backdrop-blur.md) |
| Draw what is behind a composable with a shader, for ribbed glass and similar surfaces | `Modifier.cloudy(sky, texture = …)` | [Texture](../effects/texture.md) |
| Bend the content like a glass lens | `Modifier.liquidGlass(…)` | [Liquid glass](../effects/liquid-glass.md) |
| Run a shader, a ready-made one or your own | `Modifier.mirage { }` | [Shader effects](../shaders/mirage.md) |

## Combine effects

The effects do not depend on each other, so you can put several on one composable. Only effects over the same `sky` do not mix: each draws the background anew, and the last one covers the others. `liquidGlass` does not blur. For a blurred picture under glass, use both:

```kotlin
// Blur only
Modifier.cloudy(radius = 8.dp)

// Lens only
Modifier.liquidGlass(lensCenter = lensCenter)

// Both
Modifier
  .cloudy(radius = 6.dp)
  .liquidGlass(lensCenter = lensCenter)
```

## Experimental parts

`Modifier.mirage`, textures and the light sources that follow motion are experimental. They need an opt-in, and they can change between versions. See [Shader effects](../shaders/mirage.md#opt-in) and [Moving light](../effects/liquid-glass.md#moving-light).

## Older Android devices

Every effect has a different limit on old Android versions. See [Platform support](../reference/platforms.md).
