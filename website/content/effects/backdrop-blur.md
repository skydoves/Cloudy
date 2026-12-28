---
title: Backdrop blur
symbol: Modifier.cloudy(sky)
summary: Blur what is behind a composable. Use it for app bars, sheets and cards that look like frosted glass.
section: Effects
order: 2
status: stable
---

::example[BackdropBlur]

A backdrop blur has three parts:

| API | Role |
| --- | --- |
| `rememberSky()` | Creates a `Sky`, which holds the captured background |
| `Modifier.sky(sky)` | Marks the background to capture |
| `Modifier.cloudy(sky = sky, …)` | Draws the captured background behind its own content, blurred and clipped to its bounds |

Put `Modifier.sky(sky)` on the background, and `Modifier.cloudy(sky = sky)` on the surface over it:

```kotlin
val sky = rememberSky()

Box(modifier = Modifier.fillMaxSize()) {
  // The background to blur
  LazyVerticalGrid(
    columns = GridCells.Fixed(2),
    modifier = Modifier.sky(sky),
  ) {
    items(posters) { poster -> GridPosterItem(poster) }
  }

  // The glass over it
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(56.dp)
      .cloudy(
        sky = sky,
        radius = 8.dp,
        tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.3f),
      ),
  ) {
    Text("Frosted app bar")
  }
}
```

To blur the composable's *own* content instead, use [Content blur](content-blur.md).

## Shape

The blur fills a rectangle by default. Pass the `shape` of the surface, so that no square corner shows around a round one:

```kotlin
val barShape = RoundedCornerShape(36.dp)

Row(
  modifier = Modifier
    .clip(barShape)
    .cloudy(sky = sky, radius = 10.dp, shape = barShape)
    .background(Color.White.copy(alpha = 0.15f)),
) {
  // tabs
}
```

## Fade the blur out

`progressive` makes the blur weaker across the surface. Use it for the edge of a scrolling list, or for a vignette:

```kotlin
// Strongest at the top, clear toward the bottom
Modifier.cloudy(
  sky = sky,
  radius = 10.dp,
  progressive = CloudyProgressive.TopToBottom(),
)
```

| Mode | Effect |
| --- | --- |
| `CloudyProgressive.None` | The same blur everywhere. The default |
| `CloudyProgressive.TopToBottom(start, end, easing)` | Fades from the top to the bottom |
| `CloudyProgressive.BottomToTop(start, end, easing)` | Fades from the bottom to the top |
| `CloudyProgressive.Edges(fadeDistance, easing)` | Blurs all four edges and leaves the center clear |

Positions go from `0f` at the top to `1f` at the bottom. The blur is full at `start` and gone at `end`:

| Parameter | Default | Allowed |
| --- | --- | --- |
| `TopToBottom.start` | `0f` | 0 to 1, less than `end` |
| `TopToBottom.end` | `0.5f` | 0 to 1 |
| `BottomToTop.start` | `1f` | 0 to 1, greater than `end` |
| `BottomToTop.end` | `0.5f` | 0 to 1 |
| `Edges.fadeDistance` | `0.2f` | 0 to 0.5, as a fraction of the width or height. `0f` blurs nothing |
| `easing`, in all three | `FastOutSlowInEasing` | Any `Easing` |

```kotlin
// Full blur down to 20%, clear from 80% down
CloudyProgressive.TopToBottom(start = 0.2f, end = 0.8f, easing = FastOutSlowInEasing)

// Full blur up to 80%, clear from 20% up
CloudyProgressive.BottomToTop(start = 0.8f, end = 0.2f, easing = FastOutSlowInEasing)

// Fade over 30% from each edge
CloudyProgressive.Edges(fadeDistance = 0.3f, easing = LinearEasing)
```

On Android 11 (API 30) and older, this needs `fallback = BlurFallback.CpuBlur`. A color overlay ignores it.

## Refresh the blur

The blur follows the background by itself, whether it scrolls, animates or changes its content. Once nothing on the screen moves, it draws no more frames.

Call `invalidate()` for the changes it cannot see:

- Content that redraws without a Compose state, such as a video in an `AndroidView`.
- On Android, content where only a render effect or a shadow changes, such as an animated `Modifier.blur` or `liquidGlass`.
- On Android, a dash effect or a color matrix that a draw block makes from a value it does not read from a state itself, such as a parameter of the composable.
- On Android, a background with a draw block that draws something else each time it runs, such as random particles, unless a state that a draw block reads changes too.
- On iOS, macOS, desktop and web, a glass inside the sky with a layer in between, such as a `cloudy(sky)` item of a `LazyColumn` in the sky. Only scroll gestures refresh it.
- On Android 12L and older, a late result where two glasses are part of the background of each other, or where blurred content holds a glass that samples the background around it.

`invalidate()` refreshes only for a short time. For a longer change, pass its duration. Otherwise the blur stops partway:

```kotlin
sky.invalidate(durationMillis = 240)
```

> **Cost on Android:** some glasses draw a capture of the background. These are `cloudy(sky)` on Android 11 (API 30) and older, `mirage(sky)` on every version, and `cloudy(sky)` on Android 12 (API 31) and newer with a layer between it and its sky. They capture once or more for each frame in which the background changes, which can drop frames on a slow device. When the background comes to rest, they capture once more. While the background stands still nothing is captured, even if something on the glass moves. Exceptions are the first seconds after a scroll of the background, the frame after an animation, and a background with an AGSL `RuntimeShader`: there, every frame in which any state of the app changed counts. To tell, Cloudy runs the drawing of the background once or twice more after a frame in which any state of the app changed. Keep side effects and large allocations out of its draw blocks.

If the background moves all the time but does not need to move behind the glass, turn this off. Those glasses then refresh only for scroll gestures and `invalidate()`, and Cloudy no longer runs the drawing of the background again. Call `invalidate()` after a change that the glass has to show, such as an image that finished loading:

```kotlin
val sky = rememberSky(followsContent = false)
```

It makes no difference for `cloudy(sky)` on Android 12 (API 31) and newer without such a layer, which draws the background live, nor on iOS, macOS, desktop and web.

## Older Android devices

Android 11 (API 30) and older cannot blur while drawing. By default they show a color over the sharp background, which costs almost nothing, and report `CloudyState.Success.ColorOverlay`. Choose what they show with `fallback`:

```kotlin
// The tint, or CloudyDefaults.DefaultScrimColor without one. The default
Modifier.cloudy(sky = sky, tint = tint)

// This color instead of the tint, for example a more opaque one that keeps text readable
Modifier.cloudy(sky = sky, tint = tint, fallback = BlurFallback.ColorOverlay(Color.White.copy(alpha = 0.8f)))

// A real blur on the CPU, with the tint over it
Modifier.cloudy(sky = sky, tint = tint, fallback = BlurFallback.CpuBlur)
```

`CpuBlur` costs more, above all for a large area or radius, and can be a few frames behind a moving background.

## Add a highlight

`light` draws a highlight over the blur, from the same light sources as liquid glass. It is experimental. See [Moving light](liquid-glass.md#moving-light).

```kotlin
@OptIn(ExperimentalLiquidGlassMotion::class)
@Composable
fun GlassBar(sky: Sky) {
  val light = rememberGyroLightSource()

  Box(
    modifier = Modifier.cloudy(
      sky = sky,
      radius = 8.dp,
      light = light,
    ),
  ) { /* ... */ }
}
```

## Parameters

```kotlin signature
@Composable
fun rememberSky(followsContent: Boolean = true): Sky

fun Modifier.sky(sky: Sky): Modifier

fun Modifier.cloudy(
  sky: Sky,
  radius: Dp = CloudyDefaults.BackgroundBlurRadius,
  progressive: CloudyProgressive = CloudyProgressive.None,
  tint: Color = Color.Transparent,
  light: LiquidGlassLight? = null,
  enabled: Boolean = true,
  fallback: BlurFallback = BlurFallback.ColorOverlay(),
  shape: Shape = RectangleShape,
  onStateChanged: (CloudyState) -> Unit = {},
): Modifier
```

| Parameter | Default | Description |
| --- | --- | --- |
| `sky` | required | The `Sky` that holds the captured background |
| `radius` | `8.dp` (`CloudyDefaults.BackgroundBlurRadius`) | Blur radius. Must not be negative. `0.dp` draws the background sharp, without a color overlay. The CPU blur gets no stronger above about 290 pixels |
| `progressive` | `CloudyProgressive.None` | Where the blur fades. A color overlay ignores it |
| `tint` | `Color.Transparent` | Color drawn over the blur, and the color of the default `fallback` |
| `light` | `null` | Experimental highlight over the blur. A color overlay ignores it. Motion from the gyroscope needs Android 13 (API 33) |
| `enabled` | `true` | `false` draws only the composable's own content, without the background |
| `fallback` | `BlurFallback.ColorOverlay()` | What Android 11 (API 30) and older show: a color, or `BlurFallback.CpuBlur` |
| `shape` | `RectangleShape` | Clips the blurred background |
| `onStateChanged` | `{}` | Called when the [state](content-blur.md#follow-the-state) changes |

## Platform support

| Platform | Drawn with | Progressive blur |
| --- | --- | --- |
| Android 12 (API 31) and newer | `RenderEffect` on the GPU | Yes |
| Android 6 to 11 (API 23–30) | A color overlay, or the CPU with `BlurFallback.CpuBlur` | With `BlurFallback.CpuBlur` |
| iOS, macOS, desktop, web | Skia `BlurEffect` on the GPU | Yes |
