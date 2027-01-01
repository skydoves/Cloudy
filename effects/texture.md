# Texture

> Draw what is behind a composable with a shader instead of a blur, for a surface such as ribbed glass.

API: `Modifier.cloudy(sky, texture)`  
Status: experimental  
Page: https://skydoves.github.io/Cloudy/effects/texture/

![Upright colored bars, twice. On the left they are straight. On the right a dark panel with round corners and the words Rippled glass lies over them, and the bars behind it bend into waves.](https://skydoves.github.io/Cloudy/pictures/texture.png)

A texture is the look of a surface. It takes the place of the blur in a [backdrop blur](https://skydoves.github.io/Cloudy/effects/backdrop-blur.md), and needs the same `sky`:

```kotlin
class RippleUniforms : ShaderUniforms() {
  val strength by uniform(6f)
}

val Ripple = MirageShader.imageFilter("ripple", ::RippleUniforms) { content, xy ->
  val from = xy + float2(sin(xy.y * 0.05f) * strength, 0f)
  // Stay inside the panel: outside it, the content is transparent
  content.eval(clamp(from, float2(0.5f, 0.5f), mirageResolution - 0.5f))
}

@OptIn(ExperimentalMirage::class)
@Composable
fun RipplePanel(sky: Sky) {
  Box(
    modifier = Modifier.cloudy(
      sky = sky,
      texture = Ripple { strength(10f) },
      tint = Color.Black.copy(alpha = 0.4f),
      shape = RoundedCornerShape(24.dp),
    ),
    contentAlignment = Alignment.Center,
  ) {
    Text("Rippled glass", color = Color.White)
  }
}
```

The [Cloudy Textures](https://skydoves.github.io/Cloudy/effects/texture-gallery.md) package has ready-made ones, such as ribbed glass and a mosaic. Every shader from `MirageShader.imageFilter`, `colorFilter` or `raw` is a texture. So is a [`MirageFilter`](https://skydoves.github.io/Cloudy/shaders/first-shader.md#a-shader-as-a-value), which brings its own values and takes no block. [Your first shader](https://skydoves.github.io/Cloudy/shaders/first-shader.md) shows how to write one.

## Set the values

`Ripple` alone has the default values. The block after it sets others, and the result is a value like any other, so you can choose between textures or keep one in a theme:

```kotlin
val texture = if (selected) Ripple { strength(12f) } else Ripple

Modifier.cloudy(sky, texture = texture)
```

The block belongs to the texture, not to `cloudy`. It runs again for each draw. State that you read there redraws the texture without a recomposition.

## A texture is not an image

In graphics, a texture is often a bitmap. Cloudy has both, under similar names:

| | `CloudyTexture` | `UniformTexture` and `ShaderTexture`, from `texture` in a shader |
| --- | --- | --- |
| What it is | The look of a surface | An image that a shader reads, such as noise or a mask |
| Where it goes | `Modifier.cloudy(sky, texture = …)` | A property of `ShaderUniforms`, or `texture { … }` in the lambda of a shader |
| What you pass | A shader | An `ImageBitmap` |

This texture reads an image. `grain` is the image, and `Grain` is the look:

```kotlin
class GrainUniforms : ShaderUniforms() {
  // An image that the shader reads
  val grain by texture(tileMode = TileMode.Repeated)
}

val Grain = MirageShader.imageFilter("grain", ::GrainUniforms) { content, xy ->
  content.eval(xy) * grain.eval(xy).r
}

@OptIn(ExperimentalMirage::class)
fun Modifier.grain(sky: Sky, noise: ImageBitmap): Modifier =
  cloudy(sky, texture = Grain { grain(noise) })
```

An image in the place of the look does not compile. For `cloudy(sky, texture = noise)`, the compiler says:

```text
Argument type mismatch: actual type is 'ImageBitmap',
but 'CloudyTexture' was expected.
```

## Round corners

Pass the shape of the panel as `shape`, not as a `Modifier.clip` around it:

```kotlin
Modifier.cloudy(sky, texture = Ripple, shape = RoundedCornerShape(24.dp))
```

A `clip` smooths the edge of the texture and the edge of the `fallback` under it one after the other, so a thin line of the `fallback` can show around the panel. It can also show if the panel is rotated or scaled. `shape` smooths both at once.

## Together with a blur

Two `cloudy(sky)` on one composable do not mix. Each draws the background anew, so the last one covers the other:

```kotlin
// Shows only the texture
Modifier.cloudy(sky, radius = 8.dp).cloudy(sky, texture = Ripple)
```

To blur the result of a texture, put a [content blur](https://skydoves.github.io/Cloudy/effects/content-blur.md) before it. That also blurs the content of the composable, so use an empty `Box` and lay the content over it. The blur spreads over the edge, so clip it:

```kotlin
Modifier
  .clip(RoundedCornerShape(24.dp))
  .cloudy(radius = 6.dp)
  .cloudy(sky, texture = Ripple)
```

> **Android 11 (API 30) and older:** do this only on a composable outside the one with `Modifier.sky(sky)`, as a sibling over it. Inside it, the blur would blur its own last result again and again.

## When a texture cannot be drawn

`fallback` is the color in place of the texture, under the `tint`. It shows where the device cannot run the shader, and in every frame without a result yet. It also lies under a texture that is transparent in places, such as one that reads [outside the content](https://skydoves.github.io/Cloudy/shaders/first-shader.md#outside-the-content), and where the `sky` itself is transparent. That happens when a parent of the `Modifier.sky` paints the background: set `fallback` to the color of that background. The default is an opaque `tint`, or black without a `tint`.

Keep it opaque for a texture that has to hide the background. A translucent color lets the background show through.

The color also shows for a moment when a texture appears:

- **Android 10 to 12L**, until the first result is ready, also for an item that scrolls into a list.
- **iOS, macOS, desktop and the web**, for two frames, if a layer lies between the texture and its `sky`, such as `Modifier.clip` or an item of a `LazyColumn`.

A black panel that flashes is easy to notice. If the texture does not have to hide the background, let the background show instead:

```kotlin
Modifier.cloudy(
  sky = sky,
  texture = Ripple,
  tint = Color.Black.copy(alpha = 0.55f),
  fallback = Color.Transparent,
)
```

The background then also shows, for good, where the device cannot run the shader. The `tint` keeps text readable there: with 55% black, white text has a contrast of at least 4.5:1 over any background. Do not use a transparent `fallback` for a texture that has to hide something, such as a mosaic.

## Texture or mirage

Use `cloudy(sky, texture = …)` for one look over the background. Use [`Modifier.mirage`](https://skydoves.github.io/Cloudy/shaders/mirage.md) for several shaders, overlays, a clock of your own, or an effect on the composable's own content. The same shader works in both, but the block goes to another place:

```kotlin
Modifier.cloudy(sky, texture = Ripple { strength(12f) })

Modifier.mirage(sky) { filter(Ripple) { strength(12f) } }
```

> **Do not leave out `filter`:** `mirage(sky) { Ripple { strength(12f) } }` compiles, but it only makes a texture and draws nothing.

## Parameters

```kotlin signature
@ExperimentalMirage
fun Modifier.cloudy(
  sky: Sky,
  texture: CloudyTexture,
  tint: Color = Color.Transparent,
  enabled: Boolean = true,
  fallback: Color = tint.copy(alpha = 1f),
  shape: Shape = RectangleShape,
): Modifier
```

| Parameter | Default | Description |
| --- | --- | --- |
| `sky` | required | The `Sky` that holds the captured background |
| `texture` | required | The look to draw the background with. Not an image |
| `tint` | `Color.Transparent` | Color drawn over the texture |
| `enabled` | `true` | `false` draws only the composable's own content, without the background |
| `fallback` | an opaque `tint`, or black | Color in place of the texture where it cannot be drawn |
| `shape` | `RectangleShape` | Clips the background. The composable's own content is not clipped: add `Modifier.clip` for that |

There is no `radius` and no `progressive`, because the texture takes the place of the blur.

## Platform support

| Platform | Textures |
| --- | --- |
| Android 13 (API 33) and newer | All |
| Android 10 to 12L (API 29–32) | All except raw shaders and shaders that read `mirageTime` or an image. A color filter with a `colorMatrix` draws even then. The first result arrives a few frames late |
| Android 6 to 9 (API 23–28) | Only color filters with a [`colorMatrix`](https://skydoves.github.io/Cloudy/shaders/first-shader.md#color-filters-on-older-android) |
| iOS, macOS, desktop, web | All |
