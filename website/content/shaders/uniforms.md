---
title: Uniforms
summary: Let the app control the blue channel without changing the shader calculation.
section: Shaders
order: 3
status: experimental
---

A uniform has the same value for every pixel in a draw. In the [gradient](coordinates-and-colors.md), red and green depend on position. Supply blue from Compose.

```kotlin
@OptIn(ExperimentalMirage::class)
fun Modifier.gradient(blue: () -> Float) = mirage {
  overlay {
    val uv = xy / resolution
    half4(uv.x, uv.y, uniform(blue), 1f)
  }
}
```

Use the extension in place of the modifier in [Swatch](getting-started.md#paint-one-color).

```kotlin
Box(Modifier.size(240.dp, 160.dp).gradient { 0.5f })
```

Change `0.5f` to `1f`. The top left becomes blue and the yellow corner becomes white.

## Read state at draw time

If a slider updates a Compose `State<Float>`, read it inside the lambda, as in `gradient { slider.value }`. Cloudy reads the value on each draw. A change redraws the gradient without recomposing the box for that read.

Use `uniform(value)` when composition already supplies the value. A new value needs recomposition. Both forms reuse the shader. See [Bring in values](first-shader.md#bring-in-values) for colors, lengths, arrays and images.

Next, let the clock supply blue in [Animation](animation.md).
