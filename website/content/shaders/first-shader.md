---
title: Your first shader
symbol: MirageShader
summary: Write a shader in Kotlin, give it values, and use it like a ready-made one.
section: Shaders
order: 3
status: experimental
---

This shader darkens the content toward its edges. `Modifier.mirage` then uses it like a bundled one:

::example[Vignette]

1. `VignetteUniforms` lists the values that can change. Each property needs a default. A new value never compiles the shader again.
2. The body gets `xy`, the position of the pixel to draw, and returns its color.
3. `content.eval(xy)` reads the content at a position. `mirageResolution` is the size of the content. Both are in pixels.

The body is ordinary Kotlin, but it runs only once, when the shader is created. It records the calculation, and the GPU runs that recording for each pixel. Android 12L and older run only a part of the shaders, or none: see [Platform support](mirage.md#platform-support).

## A shader that reads around a pixel

The line at the top of this page is drawn with this shader. It splits the content into cells, reads the middle of each cell, and draws a dot there:

::example[Dots]

`mirageDensity` turns the size of a cell from `dp` into pixels.

## Pick a kind

| Factory | Body | Use |
| --- | --- | --- |
| `MirageShader.imageFilter` | `{ content, xy -> … }` | Reads any part of the content with `content.eval(position)` |
| `MirageShader.colorFilter` | `{ src -> … }` | Changes the color of each pixel by itself |
| `MirageShader.generate` | `{ xy -> … }` | An overlay, which does not read the content |

`content` exists only in an `imageFilter`. A color filter or an overlay that reads the content does not compile.

## Colors

Colors are premultiplied: red, green and blue are already multiplied by alpha. To make a pixel more transparent, scale all of it:

```kotlin
src * 0.5f
```

To change only one part, use `copy`. It does not multiply `rgb` by a new `a`:

```kotlin
src.copy(rgb = src.rgb * tint.rgb)
```

## Color filters on older Android

A color filter can also run where its shader cannot: on Android 6 to 9, and on the content of the composable itself on Android 10 to 12L. Pass a `colorMatrix` that gives the same colors. It reads the current values with `value`:

```kotlin
class GrayUniforms : ShaderUniforms() {
  val amount by uniform(1f)
}

val Gray = MirageShader.colorFilter(
  name = "gray",
  uniformsFactory = ::GrayUniforms,
  colorMatrix = { ColorMatrix().apply { setToSaturation(1f - amount.value) } },
) { src ->
  half4(mix(src.rgb, half3(luma(src.rgb)), amount), src.a)
}
```

The matrix works on colors that are not multiplied by alpha. To match it on translucent pixels, multiply what the body adds to a color by `src.a`.

## Outside the content

`content.eval` reads transparent outside the content, on every platform. The edge fades over half a pixel to each side, so a position just outside can still have some color. Parts that a parent clips away can read transparent too, so do not rely on their color.

To repeat the color of the edge instead, limit the position to the centers of the outermost pixels:

```kotlin
content.eval(clamp(p, float2(0.5f), mirageResolution - 0.5f))
```

## Reading a large area

A shader that reads a few points out of a large area, such as a mosaic, hits and misses the strokes of a text. Its colors jump while the content scrolls. Pass `contentBlur` to blur the content before the shader reads it, so that each point stands for the area around it:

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

The block gives a radius in `dp` on the same scale as `cloudy(radius)`, and runs for each draw. It does not know the density of the screen, so keep the size that it depends on in `dp`, and let the body turn it into pixels. About half the distance between two points is a good start. A radius that is not above `0` does not blur, and the largest is 920 px. The blur costs GPU time in every frame that draws the filter again.

Next, read [Shader language](language.md) for conditions, loops, functions and errors.
