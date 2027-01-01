# Animation

> Make the gradient pulse and freeze it at a known time.

Status: experimental  
Page: https://skydoves.github.io/Cloudy/shaders/animation/

Replace the [uniform from the app](https://skydoves.github.io/Cloudy/shaders/uniforms.md) with `mirageTime`, the number of seconds on the effect clock. Use the same imports as [Swatch](https://skydoves.github.io/Cloudy/shaders/getting-started.md#paint-one-color).

```kotlin
@OptIn(ExperimentalMirage::class)
@Composable
fun PulsingGradient() {
  Box(
    Modifier.size(240.dp, 160.dp).mirage {
      overlay {
        val uv = xy / resolution
        val blue = 0.5f + 0.5f * sin(mirageTime * 2f)
        half4(uv.x, uv.y, blue, 1f)
      }
    },
  )
}
```

Call `PulsingGradient()` in a Compose layout. The sine ranges from −1 to 1. Scaling and shifting it keeps blue between 0 and 1. Change `2f` to `4f` to double the pulse rate.

## Inspect one frame

The default clock runs when a shader reads time. Change `.mirage {` to `.mirage(clock = MirageClock.Fixed(seconds = 0f)) {` and import `com.skydoves.cloudy.MirageClock`. Blue stays at 0.5. Use [Paused](https://skydoves.github.io/Cloudy/shaders/mirage.md#clock) to hold the last frame instead.

The Android guides show how to [animate a shader](https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl) and [draw with a brush](https://developer.android.com/develop/ui/compose/graphics/draw/brush). Here the modifier supplies the drawing size and clock, so you can keep the calculation in common Kotlin.

Next, apply a texture behind a Compose panel in [Texture recipes](https://skydoves.github.io/Cloudy/shaders/texture-recipes.md).
