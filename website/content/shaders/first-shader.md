---
title: Your first shader
symbol: MirageShader
summary: Write a shader in Kotlin, give it values, and use it like a ready-made one.
section: Shaders
order: 3
status: experimental
---

This shader darkens the content toward its edges:

```kotlin
@OptIn(ExperimentalMirage::class)
class VignetteUniforms : ShaderUniforms() {
  val strength by uniform(0.6f)
}

@OptIn(ExperimentalMirage::class)
val Vignette = MirageShader.imageFilter("vignette", ::VignetteUniforms) { content, xy ->
  val src = content.eval(xy)
  val fromCenter = length(xy / mirageResolution - float2(0.5f, 0.5f))
  val shade = 1f - strength * smoothstep(0.3f, 0.75f, fromCenter)
  half4(src.rgb * half(shade), src.a)
}
```

Use it like a ready-made shader:

```kotlin
Modifier.mirage {
  filter(Vignette) { strength(0.8f) }
}
```

1. `VignetteUniforms` lists the values that can change. Each property needs a default. A new value never compiles the shader again.
2. The body gets `xy`, the position of the pixel to draw, and returns its color.
3. `content.eval(xy)` reads the content at a position. `mirageResolution` is the size of the content. Both are in pixels.

The body is ordinary Kotlin, but it runs only once, when the shader is created. It records the calculation, and every platform runs that recording.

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
src * half(0.5f)
```

To change only one part, use `copy`. It does not multiply `rgb` by a new `a`:

```kotlin
src.copy(rgb = src.rgb * tint.rgb)
```

## Outside the content

`content.eval` reads transparent outside the content, on every platform. The edge fades over half a pixel to each side, so a position just outside can still have some color. Parts that a parent clips away can read transparent too, so do not rely on their color.

To repeat the color of the edge instead, limit the position to the centers of the outermost pixels:

```kotlin
content.eval(clamp(p, float2(0.5f, 0.5f), mirageResolution - 0.5f))
```

Next, read [Shader language](language.md) for conditions, loops, functions and errors.
