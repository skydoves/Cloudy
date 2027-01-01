# Texture gallery

> Ready-made textures for a panel over a moving background, from reeded glass to a duotone.

API: `CloudyTextures`  
Status: experimental  
Page: https://skydoves.github.io/Cloudy/effects/texture-gallery/

`CloudyTextures` has four looks for a panel that lies over a photo, a video or any other moving background. Each one is a [texture](https://skydoves.github.io/Cloudy/effects/texture.md), so it goes into `Modifier.cloudy(sky, texture)`. That page explains the `tint`, the `shape` and the `fallback`.

They are in a package of their own. Always use the same version of both:

```kotlin gradle
implementation("com.github.skydoves:cloudy:1.0.0")
implementation("com.github.skydoves:cloudy-shaders:1.0.0")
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

```kotlin
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky

val sky = rememberSky()

Box(contentAlignment = Alignment.Center) {
  Covers(Modifier.sky(sky))
  Box(
    Modifier
      .size(260.dp, 200.dp)
      .cloudy(
        sky = sky,
        texture = CloudyTextures.Reeded {
          ribWidth(24.dp)
          angle(0f)
          refraction(1.6f)
        },
        shape = RoundedCornerShape(24.dp),
      ),
  )
}
```

[Build a reeded panel](https://skydoves.github.io/Cloudy/shaders/texture-recipes.md) with a gradient and no image assets.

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

```kotlin
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky

val sky = rememberSky()

Box(contentAlignment = Alignment.Center) {
  Covers(Modifier.sky(sky))
  Box(
    Modifier
      .size(260.dp, 200.dp)
      .cloudy(
        sky = sky,
        texture = CloudyTextures.Frosted {
          softness(24.dp)
        },
        shape = RoundedCornerShape(24.dp),
      ),
  )
}
```

| Parameter | Default | Description |
| --- | --- | --- |
| `softness` | `24.dp` | How far the background is spread |
| `amount` | `1f` | Strength of the whole texture |

## Mosaic

Flat cells tell that something is there without showing it.

```kotlin
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky

val sky = rememberSky()

Box(contentAlignment = Alignment.Center) {
  Covers(Modifier.sky(sky))
  Box(
    Modifier
      .size(260.dp, 200.dp)
      .cloudy(
        sky = sky,
        texture = CloudyTextures.Mosaic {
          cellSize(24.dp)
        },
        shape = RoundedCornerShape(24.dp),
      ),
  )
}
```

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

```kotlin
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky

val sky = rememberSky()

Box(contentAlignment = Alignment.Center) {
  Covers(Modifier.sky(sky))
  Box(
    Modifier
      .size(260.dp, 200.dp)
      .cloudy(
        sky = sky,
        texture = CloudyTextures.Duotone {
          shadow(Color(0xFF1B1B3A))
          highlight(Color(0xFFFFE8C7))
          amount(1f)
        },
        shape = RoundedCornerShape(24.dp),
      ),
  )
}
```

| Parameter | Default | Description |
| --- | --- | --- |
| `shadow` | `Color(0xFF1B1B3A)` | The color that black turns into |
| `highlight` | `Color(0xFFFFE8C7)` | The color that white turns into |
| `amount` | `1f` | Strength of the whole texture |

## Combine effects

The effects of a modifier also change what is inside its composable. So the glass is a layer of its own here, behind the text. In your app, put your own content in the place of `Covers` and `PlayerBar`.

### Liquid glass over reeded glass

The lens bends the ribs along the edge of the panel.

```kotlin
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.liquidGlass
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky

val sky = rememberSky()
// The glass rejects an empty size
var size by remember { mutableStateOf(Size(1f, 1f)) }
val lensSize = with(LocalDensity.current) { size.toDpSize() }

Box(contentAlignment = Alignment.BottomCenter) {
  Covers(Modifier.sky(sky))
  Box(Modifier.padding(16.dp)) {
    Box(
      Modifier
        .matchParentSize()
        .onSizeChanged { size = it.toSize() }
        .clip(RoundedCornerShape(24.dp))
        .liquidGlass(
          lensCenter = size.center,
          lensSize = lensSize,
          cornerRadius = 24.dp,
          refractionHeight = 0.45f,
          refractionAmount = 0.5f,
        )
        .cloudy(
          sky = sky,
          texture = CloudyTextures.Reeded,
          tint = Color.White.copy(alpha = 0.5f),
        ),
    )
    PlayerBar()
  }
}
```

### Reeded glass over a blur

The blur makes the background smooth before the ribs split it, so the ribs need no `softness` of their own.

```kotlin
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.mirage
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky

val sky = rememberSky()

Box(contentAlignment = Alignment.BottomCenter) {
  Covers(Modifier.sky(sky))
  Box(Modifier.padding(16.dp)) {
    Box(
      Modifier
        .matchParentSize()
        .clip(RoundedCornerShape(24.dp))
        .mirage { filter(CloudyTextures.Reeded) { softness(0.dp) } }
        .cloudy(sky = sky, radius = 8.dp)
        .background(Color.White.copy(alpha = 0.5f)),
    )
    PlayerBar()
  }
}
```

## Platform support

iOS, macOS, desktop and the web draw everything on this page in full. Android depends on the version:

| Android | Reeded, Frosted, Mosaic | Duotone | Liquid glass over reeded glass | Reeded glass over a blur |
| --- | --- | --- | --- | --- |
| 13 (API 33) and newer | Full effect | Full effect | Full effect | Full effect |
| 10 to 12L (API 29–32) | Full effect. `fallback` for a few frames when the panel appears or changes its size | Full effect | Reeded glass. The lens does not refract | Only the [backdrop blur](https://skydoves.github.io/Cloudy/effects/backdrop-blur.md#older-android-devices) |
| 6 to 9 (API 23–28) | `fallback`, a plain color | Full effect | `fallback`, a plain color | Only the [backdrop blur](https://skydoves.github.io/Cloudy/effects/backdrop-blur.md#older-android-devices) |
