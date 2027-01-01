# Shader effects

> Run shaders over a composable or over its background, ready-made ones or your own.

API: `Modifier.mirage`  
Status: experimental  
Page: https://skydoves.github.io/Cloudy/shaders/mirage/

`Modifier.mirage { }` takes a list of shaders and runs them in order. A shader is a piece of GPU code together with the values it reads, which are called uniforms.

To write an overlay from scratch, start with [Getting started](https://skydoves.github.io/Cloudy/shaders/getting-started.md). For a ready-made filter, see [Texture recipes](https://skydoves.github.io/Cloudy/shaders/texture-recipes.md).

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.luma
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mix
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.mirage

class TwoInksUniforms : ShaderUniforms() {
  val ink by uniformColor(Color(0xFF1A0A3C))
  val paper by uniformColor(Color(0xFFF3EFE4))
  val amount by uniform(1f)
}

val TwoInks = MirageShader.colorFilter("two-inks", ::TwoInksUniforms) { src ->
  val printed = ink.rgb * src.a + (paper.rgb - ink.rgb) * luma(src.rgb)
  half4(mix(src.rgb, printed, amount), src.a)
}

Covers(
  Modifier.mirage {
    filter(TwoInks) {
      ink(Color(0xFF1A0A3C))
      paper(Color(0xFFF3EFE4))
      amount(1f)
    }
    dots(11.dp)
  },
)
```

`TwoInks` turns the picture into two colors, and then `dots` draws the result as dots. Both are shaders of this site. `TwoInks` is a value with uniforms, and `dots` is written in place. [Your first shader](https://skydoves.github.io/Cloudy/shaders/first-shader.md) shows how `dots` is written.

## Opt in

`mirage` is experimental. It can change between versions and is not part of the stable binary interface. Every use needs an opt-in:

```kotlin
@OptIn(ExperimentalMirage::class)
@Composable
fun Poster() {
  Box(
    modifier = Modifier.mirage {
      filter(CloudyTextures.Duotone)
    },
  ) {
    Image(painter = painterResource(Res.drawable.photo), contentDescription = null)
  }
}
```

## Set the values

A block after the shader sets its uniforms:

```kotlin
Modifier.mirage {
  filter(CloudyTextures.Duotone) {
    shadow(Color(0xFF1B1B3A))
    highlight(Color(0xFFFFE8C7))
  }
}
```

The outer block runs when the modifier is made, and its list of shaders is then fixed. The block of a shader runs again for each draw. State that you read there redraws the effect without a recomposition, and never compiles the shader again.

The uniforms of a shader in the shape of a lens extend `MirageLensUniforms`, which has a `lensCenter` and a `lensSize` in pixels of the content. By default the lens is in the center and covers the whole composable.

## Ready-made shaders

`CloudyTextures` has reeded glass, frosted glass, a mosaic and a duotone. They are in a package of their own, see the [texture gallery](https://skydoves.github.io/Cloudy/effects/texture-gallery.md).

For a lit glass edge, use [Liquid glass](https://skydoves.github.io/Cloudy/effects/liquid-glass.md). To write a shader, read [Your first shader](https://skydoves.github.io/Cloudy/shaders/first-shader.md).

## Filters and overlays

A `filter` changes the content. An `overlay` draws something new on top. Filters run in the order you declare them. The overlays are then drawn over the result, also in order, wherever they stand in the block. Here the light is an overlay:

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageScope
import com.skydoves.cloudy.mirage

// A band of light across the content
fun MirageScope.glint(at: () -> Float, spread: () -> Float) = overlay {
  val along = (xy.x + xy.y) / (resolution.x + resolution.y)
  val light = 1f - smoothstep(0f, uniform(spread), abs(along - uniform(at)))
  half4(light * 0.8f) // White, premultiplied
}

Covers(
  Modifier.mirage {
    filter(TwoInks)
    glint(
      at = { 0.5f },
      spread = { 0.2f },
    )
  },
)
```

Shaders can share values, such as the lens that both of these draw in:

```kotlin
class VignetteUniforms : ShaderUniforms() {
  val amount by uniform(0.6f)
}

val Vignette = MirageShader.generate("vignette", ::VignetteUniforms) { xy ->
  val d = distance(xy / mirageResolution, float2(0.5f, 0.5f))
  half4(half3(0f), half(smoothstep(0.4f, 0.75f, d) * amount))
}
```

```kotlin
Modifier.mirage {
  filter(CloudyTextures.Duotone)
  overlay(Vignette)
}
```

## Over the background

Pass a `sky` to run the shaders on what is *behind* the composable, as in a [backdrop blur](https://skydoves.github.io/Cloudy/effects/backdrop-blur.md). The composable's own content is drawn on top, unchanged:

```kotlin
Modifier.mirage(sky = sky) {
  filter(CloudyTextures.Duotone)
}
```

## Clock

`clock` drives `mirageTime`, the seconds since the effect appeared. Shaders that move read it. All shaders of one `mirage` share one clock.

| Clock | Time |
| --- | --- |
| `MirageClock.Auto` | Runs, but only if a shader reads `mirageTime`. Starts again from 0 after an hour. The default |
| `MirageClock.Paused` | Stays at its last value |
| `MirageClock.Fixed(seconds)` | Is always this value, for screenshot tests |

```kotlin
Modifier.mirage(clock = MirageClock.Fixed(seconds = 1.5f)) { /* ... */ }
```

## When a shader cannot run

A shader that the device cannot run is skipped, and the content stays as it is. On Android, Cloudy logs a warning with the tag `Mirage` once for each shader that a drawn effect skips. When a `fallback` replaces the whole effect, a skipped shader may not be logged.

To draw something else when *no* shader can run, pass a modifier as `fallback`:

```kotlin
Modifier.mirage(
  fallback = MirageFallback.Content(Modifier.background(Color.White.copy(alpha = 0.2f))),
) {
  filter(MyLens)
}
```

For one shader over the background, [`Modifier.cloudy(sky, texture = …)`](https://skydoves.github.io/Cloudy/effects/texture.md) is shorter and always covers the background with a color.

With a `sky`, the background shows sharp whenever the effect cannot be drawn. Pass an opaque color to show that instead:

```kotlin
Modifier.mirage(sky = sky, fallback = MirageFallback.Solid(Color.DarkGray)) {
  filter(CloudyTextures.Reeded)
}
```

The color also shows on a device that can run the shader, while there is no result yet: on Android 10 to 12L before the first result and after a change of size, and anywhere without a capture of the background. It does not lie under a drawn effect, so for a mosaic that has to hide the background use `Modifier.cloudy(sky, texture = …)`.

## Signatures

```kotlin signature
@ExperimentalMirage
fun Modifier.mirage(
  clock: MirageClock = MirageClock.Auto,
  enabled: Boolean = true,
  fallback: MirageFallback = MirageFallback.None,
  pipeline: MirageScope.() -> Unit,
): Modifier

@ExperimentalMirage
fun Modifier.mirage(
  sky: Sky,
  clock: MirageClock = MirageClock.Auto,
  enabled: Boolean = true,
  fallback: MirageFallback = MirageFallback.None,
  pipeline: MirageScope.() -> Unit,
): Modifier

sealed interface MirageScope {
  fun imageFilter(body: ImageFilterScope.() -> Half4)

  fun colorFilter(
    colorMatrix: (() -> ColorMatrix)? = null,
    body: ColorFilterScope.() -> Half4,
  )

  fun overlay(blendMode: BlendMode = BlendMode.SrcOver, body: OverlayScope.() -> Half4)

  fun filter(filter: MirageFilter)

  fun <P : ShaderUniforms> filter(shader: FilterShader<P>, uniforms: (P.() -> Unit)? = null)

  fun <P : ShaderUniforms> overlay(
    shader: GeneratorShader<P>,
    blendMode: BlendMode = BlendMode.SrcOver,
    uniforms: (P.() -> Unit)? = null,
  )
}
```

`enabled = false` turns every shader off and draws the content unchanged. Compiled shaders are kept for the whole process, so turning them on again does not compile them again.

## Platform support

| Platform | Drawn with | Result |
| --- | --- | --- |
| Android 13 (API 33) and newer | `RuntimeShader` (AGSL) | Full effect |
| Android 10 to 12L (API 29–32) | OpenGL ES 3.0, `ColorMatrix` | For `Modifier.mirage(sky = …)`, one filter. No overlays, no raw shaders, and no shaders that read `mirageTime` or a texture other than the content. Without a `sky`, only color filters with a `colorMatrix`, such as `Duotone` |
| Android 6 to 9 (API 23–28) | `ColorMatrix` | Only color filters with a [`colorMatrix`](https://skydoves.github.io/Cloudy/shaders/first-shader.md#color-filters-on-older-android), such as `Duotone` |
| iOS, macOS, desktop, web | Skia `RuntimeEffect` (SkSL) | Full effect |
