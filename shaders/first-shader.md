# Your first shader

> Write a shader in Kotlin, next to the code that uses it, and bring your values in.

API: `MirageShader`  
Status: experimental  
Page: https://skydoves.github.io/Cloudy/shaders/first-shader/

New to shaders? [Start with a single color](https://skydoves.github.io/Cloudy/shaders/getting-started.md) before reading pixels from an image.

This shader darkens the content toward its edges:

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.mirage

@OptIn(ExperimentalMirage::class)
fun Modifier.vignette(strength: () -> Float) = mirage {
  imageFilter {
    val fromCenter = length(xy / resolution - 0.5f)
    val shade = 1f - uniform(strength) * smoothstep(0.3f, 0.75f, fromCenter)
    val src = content(xy)
    src.copy(rgb = src.rgb * shade)
  }
}

Covers(Modifier.vignette { 0.8f })
```

1. `xy` is the position of the pixel to draw, and the last line of the body is its color.
2. `content(xy)` reads the content at a position. `resolution` is the size of the content. Both are in pixels.
3. `uniform` brings a value of the app into the shader. The lambda is read for each draw, so a state in it redraws the shader without a recomposition.

The body is ordinary Kotlin that records a calculation, and the GPU runs that recording for each pixel. The functions in it, such as `smoothstep`, need no import. Android 12L and older run only a part of the shaders, or none: see [Platform support](https://skydoves.github.io/Cloudy/shaders/mirage.md#platform-support).

## A shader that reads around a pixel

The line at the top of this page is drawn with this shader. It splits the content into cells, reads the middle of each cell, and draws a dot there:

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageScope
import com.skydoves.cloudy.mirage

// One dot for each cell.
// It is large where the content is opaque
@OptIn(ExperimentalMirage::class)
fun MirageScope.dots(cell: Dp) = imageFilter {
  val side = uniform(cell)
  val middle = (floor(xy / side) + 0.5f) * side
  val ink = content(middle)
  val reach = length(xy - middle) / side
  ink * (1f - smoothstep(-0.06f, 0.06f, reach - float1(ink.a) * 0.6f))
}

Lines(Modifier.mirage { dots(11.dp) })
```

A `Dp` in a `uniform` arrives in the shader in pixels.

## Pick a kind

Each kind is a function of the `mirage` block:

| Function | The body gets | Use |
| --- | --- | --- |
| `imageFilter { … }` | `content` and `xy` | Reads any part of the content with `content(position)` |
| `colorFilter { … }` | `src`, the color of the pixel | Changes the color of each pixel by itself |
| `overlay { … }` | `xy` | Draws over the content without reading it |

`content` exists only in an `imageFilter`. A color filter or an overlay that reads the content does not compile.

## Bring in values

| Write | For |
| --- | --- |
| `uniform { … }` or `uniform(lambda)` | A value that changes often, such as an animation. Read for each draw |
| `uniform(value)` | A value of the composition. A new one needs a recomposition, but does not compile the shader again |
| `uniformArray(size) { … }` | `size` numbers as a `FloatArray` |
| `texture { … }` | An `ImageBitmap`, such as noise or a mask. `mask(position)` reads it |

A value is a `Float`, `Int`, `Dp`, `Offset`, `Size` or `Color`. It belongs to the body that calls `uniform`: another body that uses it throws.

A number that the body uses without `uniform` works too. When it changes, Cloudy compiles one more shader and then treats the number like `uniform(value)`.

An Android device may draw nothing when a shader has too many values. OpenGL ES guarantees room for 224, and Cloudy can use a few of them itself, so stay at 221 or less. Each `uniform` counts as one, and so does each element of a `uniformArray`. Above that, Cloudy logs a warning for a shader written as a lambda. Use a smaller array, or bring in the few values that the numbers come from with `uniform`, and calculate with those in the body. A shader with a `ShaderUniforms` class has the same limit, but no warning.

The body runs whenever the modifier is made. That does not compile the shader again, because Cloudy recognizes a body that records the same. So a `remember` is not needed, and it would keep the values of the first composition.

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

A color filter can also run where its shader cannot: on Android 6 to 9, and on the content of the composable itself on Android 10 to 12L. Pass a `colorMatrix` that gives the same colors:

```kotlin
fun Modifier.gray(amount: () -> Float) = mirage {
  colorFilter(
    colorMatrix = { ColorMatrix().apply { setToSaturation(1f - amount()) } },
  ) {
    src.copy(rgb = mix(src.rgb, half3(luma(src.rgb)), uniform(amount)))
  }
}
```

The matrix works on colors that are not multiplied by alpha. To match it on translucent pixels, multiply what the body adds to a color by `src.a`.

## Outside the content

`content` reads transparent outside the content, on every platform. The edge fades over half a pixel to each side, so a position just outside can still have some color. Parts that a parent clips away can read transparent too, so do not rely on their color.

To repeat the color of the edge instead, limit the position to the centers of the outermost pixels:

```kotlin
content(clamp(p, float2(0.5f), resolution - 0.5f))
```

## A shader as a value

`MirageShader.imageFilter` and `colorFilter` take the same body and return a `MirageFilter`. Pass it to `filter`, or use it as the [texture](https://skydoves.github.io/Cloudy/effects/texture.md) of a surface:

```kotlin
fun dim(amount: () -> Float): MirageFilter =
  MirageShader.imageFilter { content(xy) * uniform(amount) }

fun Modifier.dimmed(sky: Sky): Modifier = cloudy(sky, texture = dim { 0.5f })
```

> **Do not leave out `filter`:** `mirage { dim { 0.5f } }` compiles, but it only makes a filter and draws nothing. Write `mirage { filter(dim { 0.5f }) }`.

## A shader for others

For a shader that you publish, or one with many values, list the values in a `ShaderUniforms` class. Whoever uses the shader sets only some of them by name, and a new value does not break apps that are already compiled:

```kotlin
class TintUniforms : ShaderUniforms() {
  val tint by uniformColor(Color(0xFF5C6BC0))
  val amount by uniform(0.4f)
}

val Tint = MirageShader.imageFilter("tint", ::TintUniforms) { content, xy ->
  val src = content.eval(xy)
  src.copy(rgb = mix(src.rgb, tint.rgb * src.a, amount))
}

fun Modifier.tinted(amount: () -> Float) = mirage {
  filter(Tint) { amount(amount()) }
}
```

- Each value needs a default. `amount(0.8f)` sets it, in a block that runs again for each draw.
- The body runs once, when the shader is created, so the shader is a `val`. The name is for error messages.
- The factories are `imageFilter` with `{ content, xy -> … }`, `colorFilter` with `{ src -> … }`, and `generate` with `{ xy -> … }` for an overlay. The functions need an import from `com.skydoves.cloudy.edsl`. There, `resolution` is called `mirageResolution`, and `content(xy)` can also be written `content.eval(xy)`.

## Reading a large area

A shader that reads a few points out of a large area, such as a mosaic, hits and misses the strokes of a text. Its colors jump while the content scrolls. Write such a shader with a class, as above, and pass `contentBlur` to blur the content before the shader reads it. Each point then stands for the area around it:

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

A shader that is only a lambda has no `contentBlur`.

The block gives a radius in `dp` on the same scale as `cloudy(radius)`, and runs for each draw. It does not know the density of the screen, so keep the size that it depends on in `dp`, and let the body turn it into pixels. About half the distance between two points is a good start. A radius that is not above `0` does not blur, and the largest is 920 px. The blur costs GPU time in every frame that draws the filter again.

When you reuse a modifier, its nodes can share the same `ShaderUniforms` instance. For independent instances initialized from an array, pass `snapshotUniforms(weights, ::Kernel)` directly as `uniformsFactory`. Here `weights` is a nonempty `FloatArray` and `Kernel` is your `ShaderUniforms` class with a constructor that takes that array. The factory copies the defaults when created and gives each instance a fresh copy. Wrapping the factory in a lambda restores sharing. To change the array length, create a new factory and shader.

Next, read [Language reference](https://skydoves.github.io/Cloudy/shaders/language.md) for conditions, loops, functions and errors.
