# Content blur

> Blur a composable's own content, on every platform.

API: `Modifier.cloudy(radius)`  
Status: stable  
Page: https://skydoves.github.io/Cloudy/effects/content-blur/

```kotlin
Text(
  text = "This text is blurred",
  modifier = Modifier.cloudy(),
)
```

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.cloudy

Covers(
  Modifier.cloudy(
    radius = 8.dp,
    enabled = true,
  ),
)
```

To blur what is *behind* a composable instead, use [Backdrop blur](https://skydoves.github.io/Cloudy/effects/backdrop-blur.md).

## Change the strength

`radius` sets the strength. The modifier blurs everything inside the composable:

```kotlin
Column(
  modifier = Modifier.cloudy(radius = 6.dp),
) {
  Image(painter = painterResource(posterModel.image), contentDescription = null)

  Text(
    modifier = Modifier
      .fillMaxWidth()
      .padding(8.dp),
    text = posterModel.name,
    fontSize = 40.sp,
    color = MaterialTheme.colorScheme.onBackground,
    textAlign = TextAlign.Center,
  )

  Text(
    modifier = Modifier
      .fillMaxWidth()
      .padding(8.dp),
    text = posterModel.description,
    color = MaterialTheme.colorScheme.onBackground,
    textAlign = TextAlign.Center,
  )
}
```

## Parameters

```kotlin signature
fun Modifier.cloudy(
  radius: Dp = CloudyDefaults.ContentBlurRadius,
  enabled: Boolean = true,
  onStateChanged: (CloudyState) -> Unit = {},
): Modifier
```

| Parameter | Type | Default | Description |
| --- | --- | --- | --- |
| `radius` | `Dp` | `4.dp` (`CloudyDefaults.ContentBlurRadius`) | Blur radius. Must not be negative |
| `enabled` | `Boolean` | `true` | `false` turns the blur off |
| `onStateChanged` | `(CloudyState) -> Unit` | `{}` | Called when the state of the blur changes |

On the GPU, the radius becomes a Gaussian sigma of `0.57735 * radius + 0.5`, in pixels.

## Follow the state

`onStateChanged` tells how the blur was drawn. [Backdrop blur](https://skydoves.github.io/Cloudy/effects/backdrop-blur.md) reports the same states.

```kotlin
var blurState by remember { mutableStateOf<CloudyState>(CloudyState.Idle) }

Box(
  modifier = Modifier.cloudy(
    radius = 6.dp,
    onStateChanged = { blurState = it },
  ),
) {
  Image(painter = painter, contentDescription = null)
}

when (val state = blurState) {
  CloudyState.Idle -> {
    // Not started
  }
  CloudyState.Loading -> CircularProgressIndicator()
  CloudyState.Success.Applied -> {
    // Drawn on the GPU. There is no bitmap
  }
  is CloudyState.Success.Captured -> {
    // Drawn on the CPU
    val blurredBitmap = state.bitmap
  }
  CloudyState.Success.ColorOverlay -> {
    // Only a backdrop blur reports this
  }
  is CloudyState.Error -> Text("Blur failed: ${state.throwable.message}")
  else -> {
    // A state added in a later version
  }
}
```

| State | Meaning | When | Bitmap |
| --- | --- | --- | --- |
| `Idle` | No blur has started | The first state | No |
| `Loading` | The blur is being made | Mostly with a CPU blur | No |
| `Success.Applied` | The GPU blurred while drawing. No bitmap is read back, because that is slow | Android 12 (API 31) and newer, iOS, macOS, desktop, web | No |
| `Success.Captured` | The CPU made a blurred bitmap | Android 11 (API 30) and older | `state.bitmap` |
| `Success.ColorOverlay` | A color was drawn over the sharp background instead of a blur | Backdrop blur only, on Android 11 (API 30) and older with `BlurFallback.ColorOverlay` | No |
| `Error` | The blur failed. The reason is in `state.throwable` | An unexpected error | No |

You can keep `state.bitmap` and draw it later, even after a newer state. Do not change or recycle it, because the blur may still draw it.

Only Cloudy defines states, and a later version can add more. Give a `when` an `else` branch:

```kotlin signature
abstract class CloudyState internal constructor() {
  data object Idle : CloudyState()
  data object Loading : CloudyState()

  abstract class Success internal constructor() : CloudyState() {
    data object Applied : Success()
    data class Captured(val bitmap: PlatformBitmap) : Success()
    data object ColorOverlay : Success()
  }

  data class Error(val throwable: Throwable) : CloudyState()
}
```

## Lists and changing layouts

On Android 11 (API 30) and older, `Modifier.cloudy` captures a bitmap of the composable and blurs that. It also works on items of a lazy layout:

```kotlin
@Composable
fun Posters(posters: List<Poster>) {
  LazyVerticalGrid(columns = GridCells.Fixed(2)) {
    items(posters, key = { it.id }) { poster ->
      AsyncImage(
        model = poster.imageUrl,
        contentDescription = poster.name,
        modifier = Modifier
          .cloudy(radius = 6.dp)
          .aspectRatio(0.8f),
      )
    }
  }
}
```

## Images from the network

[Landscapist](https://github.com/skydoves/landscapist) loads images with Glide, Coil or Fresco, and can blur them as they load. See its [Transformation](https://github.com/skydoves/landscapist#transformation) section.

## Defaults

`CloudyDefaults` holds the defaults of both blurs:

| Constant | Value | Used for |
| --- | --- | --- |
| `ContentBlurRadius` | `4.dp` | `radius` of a content blur |
| `BackgroundBlurRadius` | `8.dp` | `radius` of a backdrop blur |
| `PROGRESSIVE_FADE_END` | `0.5f` | Where a progressive blur ends |
| `EDGES_FADE_DISTANCE` | `0.2f` | How far `CloudyProgressive.Edges` reaches in |
| `DefaultScrimColor` | `Color.Black.copy(alpha = 0.3f)` | Color of `BlurFallback.ColorOverlay()` without a `tint` |

## Platform support

| Platform | Drawn with | State |
| --- | --- | --- |
| Android 12 (API 31) and newer | `RenderEffect` on the GPU | `Success.Applied` |
| Android 6 to 11 (API 23–30) | C++ on the CPU, with NEON or SIMD | `Success.Captured` |
| iOS | Skia `BlurEffect` on the GPU (Metal) | `Success.Applied` |
| macOS | Skia `BlurEffect` on the GPU (Metal) | `Success.Applied` |
| Desktop (JVM) | Skia `BlurEffect` on the GPU | `Success.Applied` |
| Web (Wasm) | Skia `BlurEffect` on the GPU (WebGL) | `Success.Applied` |

The CPU blurs a capture that is scaled down to as little as a quarter of its size. It can be slow on a weak device. A content blur never falls back to a color.
