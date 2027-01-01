# Liquid glass

> A glass lens that bends the content under it, with a lit edge and optional color fringes.

API: `Modifier.liquidGlass`  
Status: stable  
Page: https://skydoves.github.io/Cloudy/effects/liquid-glass/

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.liquidGlass

var size by remember { mutableStateOf(IntSize.Zero) }

Covers(
  Modifier
    .onSizeChanged { size = it }
    .liquidGlass(
      lensCenter = Offset(
        x = size.width * 0.4f,
        y = size.height * 0.5f,
      ),
      lensSize = DpSize(220.dp, 140.dp),
      cornerRadius = 48.dp,
      refractionHeight = 0.5f,
      refractionAmount = 0.5f,
      dispersion = 0.3f,
    ),
)
```

`Modifier.liquidGlass` draws a lens over the composable's own content. Move `lensCenter` with the pointer to make it interactive:

```kotlin
var lensCenter by remember { mutableStateOf(Offset(100f, 100f)) }

Box(
  modifier = Modifier
    .fillMaxSize()
    .pointerInput(Unit) {
      detectDragGestures { change, _ ->
        lensCenter = change.position
      }
    }
    .cloudy(radius = 6.dp) // Optional blur
    .liquidGlass(lensCenter = lensCenter),
) {
  Image(
    painter = painterResource(Res.drawable.photo),
    contentDescription = null,
    modifier = Modifier.fillMaxSize(),
  )
}
```

The lens does not blur. Add `Modifier.cloudy()` for that, as above. The two work on their own or [together](https://skydoves.github.io/Cloudy/start/choose.md#combine-effects).

The lens changes everything inside the composable. Keep labels and buttons that should stay as they are in a separate layer.

## Shape the lens

```kotlin
Modifier.liquidGlass(
  lensCenter = lensCenter,
  lensSize = DpSize(130.dp, 130.dp), // Size of the lens
  cornerRadius = 20.dp,         // Rounded corners
  refractionHeight = 0.25f,     // Width of the refracting band along the edge
  refractionAmount = 0.25f,     // Displacement at the edge
  dispersion = 0.0f,            // Color fringes
  saturation = 1.0f,
  contrast = 1.0f,
  tint = Color.Transparent,
  rimWidth = 1.5.dp,            // Width of the lit rim
)
```

For a round lens, set `cornerRadius` to half of `lensSize`.

## Parameters

```kotlin signature
fun Modifier.liquidGlass(
  lensCenter: Offset,
  lensSize: DpSize = LiquidGlassDefaults.LensSize,
  cornerRadius: Dp = LiquidGlassDefaults.CornerRadius,
  refractionHeight: Float = LiquidGlassDefaults.REFRACTION_HEIGHT,
  refractionAmount: Float = LiquidGlassDefaults.REFRACTION_AMOUNT,
  dispersion: Float = LiquidGlassDefaults.DISPERSION,
  saturation: Float = LiquidGlassDefaults.SATURATION,
  contrast: Float = LiquidGlassDefaults.CONTRAST,
  tint: Color = LiquidGlassDefaults.TINT,
  rimWidth: Dp = LiquidGlassDefaults.RimWidth,
  light: LiquidGlassLight = LiquidGlassDefaults.Light,
  specular: LiquidGlassSpecular = LiquidGlassDefaults.Specular,
  enabled: Boolean = true,
  zoom: Float = LiquidGlassDefaults.ZOOM,
): Modifier
```

The last column tells whether the parameter works on Android 6 to 12L (API 23–32), which have no runtime shaders.

| Parameter | Default | Description | Android 12L and older |
| --- | --- | --- | --- |
| `lensCenter` | required | Center of the lens, in pixels, like a pointer position | Yes |
| `lensSize` | `DpSize(130.dp, 130.dp)` | Width and height of the lens | Yes |
| `cornerRadius` | `20.dp` | Corner radius of the lens | Yes |
| `refractionHeight` | `0.25f` | Width of the band along the edge that bends the content, as a fraction of half the shorter side. `0` turns refraction off, and `1` reaches the center | No |
| `refractionAmount` | `0.25f` | How far the content moves at the edge, as a fraction of half the shorter side. It falls to 0 across `refractionHeight` | No |
| `dispersion` | `0.0f` | How far red, green and blue separate, as in a prism | No |
| `saturation` | `1.0f` | Color saturation. `1` changes nothing | Approximate |
| `contrast` | `1.0f` | Contrast. `1` changes nothing | Approximate |
| `tint` | `Color.Transparent` | Color over the lens | Yes |
| `rimWidth` | `1.5.dp` | Width of the lit rim, which fades out inward. `specular` sets its brightness. `0.dp` draws no rim | As a translucent white stroke of this width |
| `light` | `LiquidGlassDefaults.Light`, a fixed light | Where the light comes from. See [Moving light](https://skydoves.github.io/Cloudy/effects/liquid-glass.md#moving-light) | No |
| `specular` | `LiquidGlassDefaults.Specular` | Brightness and focus of the highlight. See [Highlight](https://skydoves.github.io/Cloudy/effects/liquid-glass.md#highlight) | No |
| `enabled` | `true` | `false` turns the lens off | Yes |
| `zoom` | `0f`, automatic | Magnification around `lensCenter`. See [Zoom](https://skydoves.github.io/Cloudy/effects/liquid-glass.md#zoom) | Yes |

`LiquidGlassDefaults` holds the defaults: `LensSize`, `CornerRadius`, `REFRACTION_HEIGHT`, `REFRACTION_AMOUNT`, `DISPERSION`, `SATURATION`, `CONTRAST`, `TINT`, `RimWidth`, `ZOOM`, `SPECULAR_INTENSITY` (`0.7f`) and `SPECULAR_SHARPNESS` (`10.0f`).

## Zoom

`zoom` scales the content seen through the lens. It does not scale the outline or the light.

- `0f` is automatic: 1.03x on Android 12L (API 32) and older, and 1x elsewhere.
- `1f` does not scale. Pass it to keep the content at its size on older Android versions too.
- A value below 1 zooms out, and can show transparent pixels from outside the content.

> **Performance on Android 12 and 12L (API 31–32):** this applies when a `liquidGlass` inside a `Modifier.sky` container has a `Modifier.cloudy(sky = …)` in its own content. Any zoom other than 1, also the automatic one, then moves every overlay of that `sky` from the live GPU blur to a bitmap capture. Pass `zoom = 1f` to avoid it. Another overlay of that `sky` inside a clip or a `graphicsLayer` has the same effect.

## Highlight

`specular` takes two values: `intensity` is the brightness, and `sharpness` is the focus.

```kotlin
Modifier.liquidGlass(
  lensCenter = lensCenter,
  specular = LiquidGlassSpecular(intensity = 0.5f, sharpness = 10f),
)
```

`LiquidGlassDefaults.NoSpecular` removes the highlight. `rimWidth = 0.dp` alone removes only the rim.

## Moving light

The light has a fixed direction by default. Two light sources move it, so that the highlight sweeps over the glass. Both are experimental and need `@OptIn(ExperimentalLiquidGlassMotion::class)`. They change only the direction of the light, not how the highlight is drawn.

### With the device

`rememberGyroLightSource` follows the tilt of the device:

```kotlin
@OptIn(ExperimentalLiquidGlassMotion::class)
@Composable
fun GlassCard() {
  // One call registers one sensor. In a list, call it once above the list
  val light = rememberGyroLightSource(enabled = true)

  Box(
    modifier = Modifier.liquidGlass(
      lensCenter = lensCenter,
      light = light,
    ),
  ) { /* ... */ }
}
```

> **iOS:** the `Info.plist` of the app must declare `NSMotionUsageDescription`. Without it, recent iOS versions end the app the first time it reads the motion of the device.

| Parameter | Default | Description |
| --- | --- | --- |
| `enabled` | `true` | `false` keeps the light at `base` and registers no sensor |
| `hz` | `30` | Updates per second, at most |
| `base` | `LiquidGlassDefaults.LIGHT_DIR` | Direction of the light when the device lies flat, or when there is no motion to read |
| `tiltGain` | `1.2f` | How far a tilt moves the light. Higher moves it more |

- Tilting moves the light from `base` toward the side of the screen that points up, in portrait and in landscape.
- On desktop, on the web and on devices without a motion sensor, the light stays at `base`.
- With reduced motion on (an animator scale of 0 on Android, Reduce Motion on iOS), the light stays at `base` and no sensor is registered. A change of the setting works at once.
- Liquid glass needs Android 13 (API 33) for the light. Older versions ignore it.
- Over a [backdrop blur](https://skydoves.github.io/Cloudy/effects/backdrop-blur.md#add-a-highlight), Android 12L (API 32) and older still draw a highlight, but it stays at `base`. On Android 11 (API 30) and older, that needs `fallback = BlurFallback.CpuBlur`, because a color overlay draws no highlight.

### With the composable's own rotation

`rememberTransformLightSource` reads the `rotationX` and `rotationY` that you give to `Modifier.graphicsLayer`. It uses no sensor and works on every platform. Turn the glass to move its highlight:

```kotlin
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import com.skydoves.cloudy.ExperimentalLiquidGlassMotion
import com.skydoves.cloudy.LiquidGlassSpecular
import com.skydoves.cloudy.liquidGlass
import com.skydoves.cloudy.rememberTransformLightSource

var size by remember { mutableStateOf(IntSize.Zero) }
val turnX by rememberUpdatedState(12f)
val turnY by rememberUpdatedState(-18f)
val light = rememberTransformLightSource(
  rotationX = { turnX },
  rotationY = { turnY },
)

Box(contentAlignment = Alignment.Center) {
  Covers(
    Modifier
      .onSizeChanged { size = it }
      .graphicsLayer {
        rotationX = turnX
        rotationY = turnY
        cameraDistance = 12f * density
      }
      .liquidGlass(
        lensCenter = size.center.toOffset(),
        lensSize = DpSize(220.dp, 140.dp),
        cornerRadius = 48.dp,
        rimWidth = 3.dp,
        light = light,
        specular = LiquidGlassSpecular(intensity = 1f),
      ),
  )
}
```

In your own code, the rotations usually come from state:

```kotlin
@OptIn(ExperimentalLiquidGlassMotion::class)
@Composable
fun TiltCard() {
  var rx by remember { mutableFloatStateOf(0f) }
  var ry by remember { mutableFloatStateOf(0f) }
  val light = rememberTransformLightSource(rotationX = { rx }, rotationY = { ry })

  Box(
    modifier = Modifier
      .graphicsLayer { rotationX = rx; rotationY = ry; cameraDistance = 12f * density }
      .liquidGlass(lensCenter = lensCenter, light = light),
  ) { /* ... */ }
}
```

The rotations are lambdas, so a new value redraws the glass without a recomposition.

### Light your own drawing

`direction` is where a light stands now. Read it while drawing, and your own shapes and shaders follow the same light as the glass.

```kotlin
@OptIn(ExperimentalLiquidGlassMotion::class)
@Composable
fun LightMarker() {
  val light = rememberGyroLightSource()

  Canvas(Modifier.size(200.dp)) {
    val length = light.direction.getDistance()
    if (length > 0f) {
      val toLight = light.direction / length
      drawCircle(Color.White, radius = 8.dp.toPx(), center = center + toLight * 80.dp.toPx())
    }
  }
}
```

The value points toward the light in screen space, with y pointing down. Its length has no meaning, so normalize it first, unless it is zero. A light from `rememberGyroLightSource` stays at `base` when it reads no sensor: below Android 13, on desktop and web, with reduced motion, when it is disabled, or without the sensor.

### Signatures

```kotlin signature
class LiquidGlassLight {
  // From the surface toward the light, in screen space, with y pointing down
  val direction: Offset
}

// A fixed light. The direction is in screen space, with y pointing down
fun LiquidGlassLight(direction: Offset): LiquidGlassLight

@ExperimentalLiquidGlassMotion
@Composable
fun rememberGyroLightSource(
  enabled: Boolean = true,
  hz: Int = 30,
  base: Offset = LiquidGlassDefaults.LIGHT_DIR,
  tiltGain: Float = 1.2f,
): LiquidGlassLight

@ExperimentalLiquidGlassMotion
@Composable
fun rememberTransformLightSource(
  rotationX: () -> Float,
  rotationY: () -> Float,
  base: Offset = LiquidGlassDefaults.LIGHT_DIR,
  gain: Float = 1.2f,
): LiquidGlassLight
```

## Platform support

| Platform | Drawn with | Result |
| --- | --- | --- |
| Android 13 (API 33) and newer | `RuntimeShader` (AGSL) | Full effect |
| Android 6 to 12L (API 23–32) | Fallback without a shader | Zoom, tint, rim and shape. No refraction |
| iOS, macOS, desktop, web | Skia `RuntimeEffect` (SkSL) | Full effect |
