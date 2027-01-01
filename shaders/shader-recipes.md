# Shader recipes

> Isolate the sky and the glow of the sun from Wheat at sunset.

Status: experimental  
Page: https://skydoves.github.io/Cloudy/shaders/shader-recipes/

Open [Wheat at sunset](https://skydoves.github.io/Cloudy/shaders/landscapes/?landscape=WheatAtSunset) at full size and watch the sun drift automatically. The scene stays still if you prefer reduced motion. This smaller shader keeps the sky gradient and distance calculation. It leaves out the wheat, clouds and wind.

## Draw the sky

Use the [Cloudy dependency](https://skydoves.github.io/Cloudy/shaders/getting-started.md#set-up-compose) alone. This overlay runs on Android 13 and newer, iOS, macOS, desktop and web.

1. Divide both coordinates by the height. The panel now runs from 0 to `wide` horizontally and from 0 to 1 vertically.
2. Position the sun at `sunX * wide` and 35% of the height. Measure each pixel’s distance from that point with `length`.
3. Use `smoothstep` to blend the dark sky into orange. Mix in pale yellow with `glow`. Its weight starts at 1 at the sun and falls with distance.

```kotlin
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.mirage

@OptIn(ExperimentalMirage::class)
@Composable
fun SunsetSky() {
  Box(
    Modifier
      .fillMaxSize()
      .mirage {
        overlay {
          val p = xy / resolution.y
          val wide = resolution.x / resolution.y
          val sunX = uniform { 0.75f }
          val at = float2(sunX * wide, 0.35f)
          val glow = exp(-length(p - at) * 2.6f)
          val sky = mix(
            float3(0.10f, 0.15f, 0.28f),
            float3(0.85f, 0.40f, 0.19f),
            smoothstep(-0.15f, 0.45f, p.y),
          )
          val light = mix(sky, float3(1f, 0.95f, 0.65f), glow)
          half4(half3(light), 1f)
        }
      },
  )
}
```

Call `SunsetSky()` inside a sized `Box`. The example fills that box. Move the **Sun x** slider from `0.75f` to `0.25f`. The brightest point moves from three quarters of the width to one quarter at the same height.

## Read the full shader

In [WheatAtSunset.kt](https://github.com/skydoves/Cloudy/blob/c8e8aebf64cedf8fad0dc288f3c9cc8d47e4e94e/docs-examples/src/wasmJsMain/kotlin/landscapes/WheatAtSunset.kt), find `val at` and `val glow`. The [gallery](https://skydoves.github.io/Cloudy/shaders/landscapes.md) calculates both coordinates of `scene.finger` from elapsed time. The shader uses that position to light the clouds.

Continue to the [Language reference](https://skydoves.github.io/Cloudy/shaders/language.md) for functions, branches and loops.
