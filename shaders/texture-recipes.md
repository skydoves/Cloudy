# Texture recipes

> Place a pane of reeded glass over a gradient and change the width of its ribs.

Status: experimental  
Page: https://skydoves.github.io/Cloudy/shaders/texture-recipes/

The [Reeded glass gallery example](https://skydoves.github.io/Cloudy/effects/texture-gallery.md#reeded-glass) bends a moving row of covers. This version uses a Compose gradient so you can run it without images.

## Add the ready-made textures

Use the same version of both libraries in your [Compose project](https://skydoves.github.io/Cloudy/start/quick-start.md#add-the-dependency).

```kotlin gradle
implementation("com.github.skydoves:cloudy:1.0.0")
implementation("com.github.skydoves:cloudy-shaders:1.0.0")
```

## Build the panel

1. Create a `Sky` with `rememberSky()`. Both layers need the same instance.
2. Place `sky(sky)` before `background(paint)` so the capture includes the gradient.
3. Draw a smaller sibling above it. Pass the capture and `CloudyTextures.Reeded` to `cloudy`. The panel leaves a border of untouched color for comparison.

```kotlin
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky

@OptIn(ExperimentalMirage::class)
@Composable
fun GlassPanel() {
  val sky = rememberSky()
  val paint = Brush.linearGradient(
    listOf(
      Color(0xFF252052),
      Color(0xFFFF805C),
      Color(0xFFFFEB96),
    ),
  )
  Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Box(Modifier.matchParentSize().sky(sky).background(paint))
    Box(
      Modifier
        .size(240.dp, 160.dp)
        .cloudy(
          sky = sky,
          texture = CloudyTextures.Reeded {
            ribWidth(24.dp)
          },
          shape = RoundedCornerShape(24.dp),
        ),
    )
  }
}
```

Call `GlassPanel()` inside a sized `Box`. The example fills that box. Change **Rib width** from `24.dp` to `48.dp`. Across the 240 dp panel you should see about five ribs instead of ten.

## Take it back to the gallery

Replace the gradient layer with your image and put `Modifier.sky(sky)` on it. Try [angle and refraction](https://skydoves.github.io/Cloudy/effects/texture-gallery.md#reeded-glass) on the moving covers.

On Android 10 to 12L, a [fallback color](https://skydoves.github.io/Cloudy/effects/texture.md#when-a-texture-cannot-be-drawn) can appear while the first result loads. On Android 6 to 9 it remains visible. [Duotone](https://skydoves.github.io/Cloudy/effects/texture-gallery.md#duotone) works there through a color matrix.

Next, draw light directly in [Shader recipes](https://skydoves.github.io/Cloudy/shaders/shader-recipes.md).
